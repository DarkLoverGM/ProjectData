const http = require("http");
const fs = require("fs");
const path = require("path");
const { spawn } = require("child_process");
const { MiniRedis, fieldsToMap } = require("./redis-stream");

const PORT = Number(process.env.PORT || 8086);
const INTERNAL_SECRET = process.env.INTERNAL_SECRET || "yt-microservices-internal-secret-2026";
const VIDEO_SERVICE_URL = (process.env.VIDEO_SERVICE_URL || "http://video-service:8082").replace(/\/$/, "");
const UPLOADS_DIR = path.resolve(process.env.UPLOADS_DIR || "/app/server/uploads");

const REDIS_ENABLED = String(process.env.REDIS_ENABLED || "true").toLowerCase() !== "false";
const REDIS_HOST = process.env.REDIS_HOST || "redis";
const REDIS_PORT = Number(process.env.REDIS_PORT || 6379);
const REDIS_PASSWORD = process.env.REDIS_PASSWORD || "";
const STREAM_KEY = "stream:media:transcode";
const DLQ_KEY = "stream:media:dlq";
const GROUP_NAME = "cg-media";
const CONSUMER_NAME = `media-worker-${process.pid}`;
let redisConnected = false;

// Presets tuned strictly for <=200MB container RAM:
// threads=1 + lookahead-threads=1 + rc-lookahead=10 keeps libx264 memory around 55-115MB!
const PRESETS = {
  compact: { maxW: 854, maxH: 854, crf: 30, audioBitrate: "96k", preset: "veryfast" },
  balanced: { maxW: 1280, maxH: 1280, crf: 27, audioBitrate: "128k", preset: "veryfast" },
  high: { maxW: 1920, maxH: 1920, crf: 23, audioBitrate: "160k", preset: "veryfast" },
};

// HLS Adaptive Bitrate ladder — encoded SEQUENTIALLY (1 FFmpeg at a time) to stay well under 200MB RAM!
const HLS_LADDER = [
  { label: "360p", maxH: 360, vBitrate: "750k", maxrate: "850k", bufsize: "1500k", aBitrate: "96k", bandwidth: 850000, crf: 28 },
  { label: "720p", maxH: 720, vBitrate: "2200k", maxrate: "2500k", bufsize: "4400k", aBitrate: "128k", bandwidth: 2400000, crf: 25 },
  { label: "1080p", maxH: 1080, vBitrate: "4200k", maxrate: "4800k", bufsize: "8400k", aBitrate: "160k", bandwidth: 4500000, crf: 23 },
];

const queue = [];
let activeJob = null;
let completedCount = 0;

function runProcess(cmd, args, timeoutMs = 15 * 60 * 1000) {
  return new Promise((resolve, reject) => {
    const child = spawn(cmd, args, { stdio: ["ignore", "pipe", "pipe"] });
    let stdout = "";
    let stderr = "";
    const timer = setTimeout(() => {
      child.kill("SIGKILL");
      reject(new Error(`${cmd} timed out`));
    }, timeoutMs);

    child.stdout.on("data", (d) => {
      if (stdout.length < 32768) stdout += d.toString();
    });
    child.stderr.on("data", (d) => {
      if (stderr.length < 32768) stderr += d.toString();
    });
    child.on("error", (err) => {
      clearTimeout(timer);
      reject(err);
    });
    child.on("close", (code) => {
      clearTimeout(timer);
      if (code === 0) resolve({ stdout, stderr });
      else reject(new Error(`${cmd} exited ${code}: ${stderr.slice(-400)}`));
    });
  });
}

async function probeVideo(filePath) {
  try {
    const { stdout } = await runProcess(
      "ffprobe",
      [
        "-v", "error",
        "-select_streams", "v:0",
        "-show_entries", "stream=width,height,codec_name:format=duration,size",
        "-of", "json",
        filePath,
      ],
      30_000
    );
    const data = JSON.parse(stdout);
    const stream = data.streams?.[0] || {};
    const fmt = data.format || {};
    return {
      width: Number(stream.width) || 0,
      height: Number(stream.height) || 0,
      codec: stream.codec_name || "",
      duration: Math.round((Number(fmt.duration) || 0) * 10) / 10,
      size: Number(fmt.size) || fs.statSync(filePath).size,
    };
  } catch {
    return { width: 0, height: 0, codec: "", duration: 0, size: fs.statSync(filePath).size };
  }
}

async function hasAudioStream(filePath) {
  try {
    const { stdout } = await runProcess(
      "ffprobe",
      ["-v", "error", "-select_streams", "a:0", "-show_entries", "stream=codec_name", "-of", "csv=p=0", filePath],
      15_000
    );
    return stdout.trim().length > 0;
  } catch {
    return false;
  }
}

async function notifyVideoService(videoId, payload) {
  try {
    const res = await fetch(`${VIDEO_SERVICE_URL}/internal/videos/${encodeURIComponent(videoId)}/compression`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Internal-Secret": INTERNAL_SECRET,
      },
      body: JSON.stringify(payload),
    });
    if (!res.ok) {
      console.error(`[media] callback ${res.status} for ${videoId}:`, await res.text());
    }
  } catch (err) {
    console.error(`[media] callback failed for ${videoId}:`, err.message);
  }
}

function resolveLocalVideoPath(src) {
  if (!src || typeof src !== "string" || !src.startsWith("/video/")) return null;
  const filename = path.basename(src);
  const full = path.resolve(UPLOADS_DIR, "video", filename);
  if (!full.startsWith(path.resolve(UPLOADS_DIR, "video"))) return null;
  return full;
}

function safeDirId(videoId) {
  return String(videoId || "").replace(/[^a-zA-Z0-9_-]/g, "");
}

function chooseHlsLadder(meta, presetName, group) {
  const effectiveH =
    group === "short"
      ? Math.min(meta.width || 720, meta.height || 720)
      : Math.max(meta.height || 720, Math.round(((meta.width || 0) * 9) / 16));
  const selected = [];
  selected.push(HLS_LADDER[0]); // 360p baseline
  if (effectiveH >= 540 && presetName !== "compact") {
    selected.push(HLS_LADDER[1]); // 720p
  }
  if (effectiveH >= 900 && presetName === "high") {
    selected.push(HLS_LADDER[2]); // 1080p
  }
  return selected;
}

function computeScaledResolution(srcW, srcH, maxH) {
  if (!srcW || !srcH) return { w: 640, h: 360 };
  const targetH = Math.min(srcH, maxH);
  const scale = targetH / srcH;
  const w = Math.max(2, Math.floor((srcW * scale) / 2) * 2);
  const h = Math.max(2, Math.floor(targetH / 2) * 2);
  return { w, h };
}

/**
 * Generates multi-rendition HLS ABR playlist sequentially (1 FFmpeg at a time)
 * to respect the strict 200MB container memory limit.
 */
async function generateHlsAbr(videoId, sourceFile, meta, presetName, group) {
  const idClean = safeDirId(videoId);
  if (!idClean) return { hlsUrl: null, hlsQualities: [] };

  const hlsRoot = path.resolve(UPLOADS_DIR, "hls");
  const outDir = path.resolve(hlsRoot, idClean);
  if (!outDir.startsWith(hlsRoot)) return { hlsUrl: null, hlsQualities: [] };

  // Clean old HLS folder if re-encoding
  fs.rmSync(outDir, { recursive: true, force: true });
  fs.mkdirSync(outDir, { recursive: true });

  const ladder = chooseHlsLadder(meta, presetName, group);
  const withAudio = await hasAudioStream(sourceFile);
  const masterLines = ["#EXTM3U", "#EXT-X-VERSION:3"];
  const builtQualities = [];

  for (const rung of ladder) {
    const playlistFile = path.join(outDir, `${rung.label}.m3u8`);
    const segmentPattern = path.join(outDir, `${rung.label}_%03d.ts`);
    const dims = computeScaledResolution(meta.width, meta.height, rung.maxH);

    const scaleFilter =
      group === "short"
        ? `scale='if(gt(iw,ih),-2,min(${rung.maxH},iw))':'if(gt(iw,ih),min(${rung.maxH},ih),-2)',scale=trunc(iw/2)*2:trunc(ih/2)*2`
        : `scale=-2:'min(${rung.maxH},ih)',scale=trunc(iw/2)*2:trunc(ih/2)*2`;

    const args = [
      "-y",
      "-hide_banner",
      "-loglevel", "error",
      "-threads", "1",
      "-i", sourceFile,
      "-vf", scaleFilter,
      "-c:v", "libx264",
      "-preset", "veryfast",
      "-crf", String(rung.crf),
      "-maxrate", rung.maxrate,
      "-bufsize", rung.bufsize,
      "-pix_fmt", "yuv420p",
      "-g", "48",
      "-keyint_min", "48",
      "-sc_threshold", "0",
      "-x264-params", "threads=1:lookahead-threads=1:rc-lookahead=10",
    ];

    if (withAudio) {
      args.push("-c:a", "aac", "-b:a", rung.aBitrate, "-ac", "2", "-ar", "44100");
    } else {
      args.push("-an");
    }

    args.push(
      "-f", "hls",
      "-hls_time", "4",
      "-hls_playlist_type", "vod",
      "-hls_flags", "independent_segments",
      "-hls_segment_filename", segmentPattern,
      playlistFile
    );

    console.log(`[media][hls] Encoding ${videoId} -> ${rung.label} (${dims.w}x${dims.h})`);
    await runProcess("ffmpeg", args);

    if (fs.existsSync(playlistFile)) {
      masterLines.push(`#EXT-X-STREAM-INF:BANDWIDTH=${rung.bandwidth},RESOLUTION=${dims.w}x${dims.h},NAME="${rung.label}"`);
      masterLines.push(`${rung.label}.m3u8`);
      builtQualities.push(rung.label);
    }
  }

  if (builtQualities.length === 0) {
    fs.rmSync(outDir, { recursive: true, force: true });
    return { hlsUrl: null, hlsQualities: [] };
  }

  fs.writeFileSync(path.join(outDir, "master.m3u8"), masterLines.join("\n") + "\n", "utf8");
  return {
    hlsUrl: `/hls/${idClean}/master.m3u8`,
    hlsQualities: builtQualities,
  };
}

async function processJob(job) {
  const { videoId, src, group = "main", preset: presetName = "balanced" } = job;
  const cfg = PRESETS[presetName] || PRESETS.balanced;
  const inputPath = resolveLocalVideoPath(src);

  if (!inputPath || !fs.existsSync(inputPath)) {
    await notifyVideoService(videoId, {
      status: "failed",
      preset: presetName,
      error: "Không tìm thấy file video cục bộ để nén",
    });
    return;
  }

  const originalStat = fs.statSync(inputPath);
  const originalSize = originalStat.size;
  await notifyVideoService(videoId, {
    status: "processing",
    preset: presetName,
    originalSize,
  });

  const ext = path.extname(inputPath).toLowerCase();
  const baseName = path.basename(inputPath, ext).replace(/-cmp-[a-z0-9]+$/i, "").replace(/-cmp$/, "");
  const outFilename = `${baseName}-cmp-${Date.now().toString(36)}.mp4`;
  const outputPath = path.join(path.dirname(inputPath), outFilename);

  try {
    const meta = await probeVideo(inputPath);
    const maxDim = group === "short" ? Math.min(cfg.maxH, 1080) : cfg.maxW;
    const scaleFilter =
      group === "short"
        ? `scale='if(gt(iw,ih),min(${maxDim},iw),-2)':'if(gt(iw,ih),-2,min(${maxDim},ih))'`
        : `scale='min(${maxDim},iw)':-2`;

    const args = [
      "-y",
      "-hide_banner",
      "-loglevel", "error",
      "-threads", "1",
      "-i", inputPath,
      "-vf", `${scaleFilter},scale=trunc(iw/2)*2:trunc(ih/2)*2`,
      "-c:v", "libx264",
      "-preset", cfg.preset,
      "-crf", String(cfg.crf),
      "-pix_fmt", "yuv420p",
      "-x264-params", "threads=1:lookahead-threads=1:rc-lookahead=10",
      "-c:a", "aac",
      "-b:a", cfg.audioBitrate,
      "-ac", "2",
      "-movflags", "+faststart",
      "-max_muxing_queue_size", "256",
      outputPath,
    ];

    console.log(`[media] Compressing ${videoId} (${(originalSize / 1024 / 1024).toFixed(2)}MB, preset=${presetName})`);
    await runProcess("ffmpeg", args);

    if (!fs.existsSync(outputPath)) {
      throw new Error("FFmpeg did not produce output file");
    }

    const outMeta = await probeVideo(outputPath);
    const compressedSize = outMeta.size;
    const savedBytes = originalSize - compressedSize;
    const savedPercent = originalSize > 0 ? Math.round((savedBytes / originalSize) * 100) : 0;

    // Keep compressed version if it saved >= 5% OR converted a non-MP4 format (.mkv/.mov/.webm) to MP4
    const shouldReplace = savedPercent >= 5 || ext !== ".mp4";
    const finalFile = shouldReplace && compressedSize > 0 ? outputPath : inputPath;
    const finalMeta = shouldReplace && compressedSize > 0 ? outMeta : meta;

    // Step 2: Generate HLS Adaptive Bitrate renditions sequentially (low memory)
    let hls = { hlsUrl: null, hlsQualities: [] };
    try {
      hls = await generateHlsAbr(videoId, finalFile, finalMeta, presetName, group);
      if (hls.hlsUrl) {
        console.log(`[media][hls] Ready ${videoId}: ${hls.hlsUrl} [${hls.hlsQualities.join(", ")}]`);
      }
    } catch (hlsErr) {
      console.error(`[media][hls] Failed for ${videoId} (MP4 fallback still works):`, hlsErr.message);
    }

    if (shouldReplace && compressedSize > 0) {
      const newSrc = `/video/${outFilename}`;
      await notifyVideoService(videoId, {
        status: "done",
        preset: presetName,
        newSrc,
        originalSize,
        compressedSize,
        savedPercent: Math.max(0, savedPercent),
        width: outMeta.width || meta.width,
        height: outMeta.height || meta.height,
        duration: outMeta.duration || meta.duration,
        codec: "h264",
        hlsUrl: hls.hlsUrl,
        hlsQualities: hls.hlsQualities,
      });
      try {
        if (inputPath !== outputPath) fs.unlinkSync(inputPath);
      } catch {
        // ignore cleanup error
      }
      console.log(
        `[media] Done ${videoId}: ${(originalSize / 1024 / 1024).toFixed(2)}MB -> ${(compressedSize / 1024 / 1024).toFixed(2)}MB (-${savedPercent}%)`
      );
    } else {
      try {
        fs.unlinkSync(outputPath);
      } catch {
        // ignore
      }
      await notifyVideoService(videoId, {
        status: hls.hlsUrl ? "done" : "skipped",
        preset: presetName,
        originalSize,
        compressedSize: originalSize,
        savedPercent: 0,
        width: meta.width,
        height: meta.height,
        duration: meta.duration,
        codec: meta.codec || "h264",
        hlsUrl: hls.hlsUrl,
        hlsQualities: hls.hlsQualities,
      });
      console.log(`[media] Optimal MP4 kept for ${videoId} (${(originalSize / 1024 / 1024).toFixed(2)}MB)`);
    }
    completedCount++;
  } catch (err) {
    try {
      if (fs.existsSync(outputPath)) fs.unlinkSync(outputPath);
    } catch {
      // ignore
    }
    console.error(`[media] Compression failed for ${videoId}:`, err.message);
    await notifyVideoService(videoId, {
      status: "failed",
      preset: presetName,
      originalSize,
      error: err.message.slice(0, 240),
    });
  }
}

async function pumpQueue() {
  if (activeJob || queue.length === 0) return;
  activeJob = queue.shift();
  try {
    await processJob(activeJob);
  } finally {
    activeJob = null;
    if (queue.length > 0) setImmediate(pumpQueue);
  }
}

async function startRedisConsumerLoop() {
  if (!REDIS_ENABLED) return;
  const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
  let checkPending = true;

  while (true) {
    const client = new MiniRedis({ host: REDIS_HOST, port: REDIS_PORT, password: REDIS_PASSWORD });
    try {
      await client.connect();
      redisConnected = true;
      try {
        await client.cmd("XGROUP", "CREATE", STREAM_KEY, GROUP_NAME, "0", "MKSTREAM");
      } catch (e) {
        if (!String(e.message || "").includes("BUSYGROUP")) {
          console.warn("[media][redis] XGROUP CREATE warning:", e.message);
        }
      }
      console.log(`[media][redis] Consumer ${CONSUMER_NAME} connected to ${STREAM_KEY} (group=${GROUP_NAME})`);

      while (true) {
        const readId = checkPending ? "0-0" : ">";
        const res = checkPending
          ? await client.cmd("XREADGROUP", "GROUP", GROUP_NAME, CONSUMER_NAME, "COUNT", "1", "STREAMS", STREAM_KEY, readId)
          : await client.cmd("XREADGROUP", "GROUP", GROUP_NAME, CONSUMER_NAME, "COUNT", "1", "BLOCK", "5000", "STREAMS", STREAM_KEY, readId);

        let entries = [];
        if (Array.isArray(res) && res.length > 0 && Array.isArray(res[0]) && Array.isArray(res[0][1])) {
          entries = res[0][1];
        }
        if (checkPending && entries.length === 0) {
          checkPending = false;
          continue;
        }

        for (const [entryId, rawFields] of entries) {
          const fields = fieldsToMap(rawFields);
          try {
            const job = fields.payload ? JSON.parse(fields.payload) : fields;
            if (job && job.videoId && job.src) {
              activeJob = {
                videoId: String(job.videoId),
                src: String(job.src),
                group: job.group || "main",
                preset: job.preset || "balanced",
              };
              try {
                await processJob(activeJob);
              } finally {
                activeJob = null;
              }
            }
            await client.cmd("XACK", STREAM_KEY, GROUP_NAME, entryId);
          } catch (err) {
            console.error(`[media][redis] Entry ${entryId} failed:`, err.message);
            try {
              await client.cmd(
                "XADD", DLQ_KEY, "MAXLEN", "~", "500", "*",
                "original_id", entryId,
                "payload", fields.payload || "",
                "error", String(err.message || err).slice(0, 240)
              );
              await client.cmd("XACK", STREAM_KEY, GROUP_NAME, entryId);
            } catch {
              // ignore DLQ write errors
            }
          }
        }
      }
    } catch (err) {
      redisConnected = false;
      checkPending = true;
      client.close();
      console.warn(`[media][redis] Disconnected (${err.message}), retrying in 3s...`);
      await sleep(3000);
    }
  }
}

function readJson(req) {
  return new Promise((resolve, reject) => {
    let body = "";
    req.on("data", (chunk) => {
      body += chunk;
      if (body.length > 1024 * 64) reject(new Error("Payload too large"));
    });
    req.on("end", () => {
      try {
        resolve(body ? JSON.parse(body) : {});
      } catch {
        reject(new Error("Invalid JSON"));
      }
    });
    req.on("error", reject);
  });
}

function sendJson(res, status, data) {
  const payload = JSON.stringify(data);
  res.writeHead(status, { "Content-Type": "application/json; charset=utf-8" });
  res.end(payload);
}

const server = http.createServer(async (req, res) => {
  if (req.method === "GET" && req.url === "/health") {
    const mem = process.memoryUsage();
    return sendJson(res, 200, {
      status: "UP",
      service: "media-service",
      port: PORT,
      uptimeSeconds: Math.floor(process.uptime()),
      heapUsedMB: Math.round((mem.rss / 1024 / 1024) * 10) / 10,
      heapMaxMB: 200,
      queueLength: queue.length,
      queueMode: REDIS_ENABLED ? `Redis Streams (${STREAM_KEY})` : "in-memory",
      redisConnected,
      activeVideoId: activeJob?.videoId || null,
      completedJobs: completedCount,
      javaVersion: `Node ${process.version} + FFmpeg (MP4 + HLS ABR)`,
    });
  }

  if (req.method === "POST" && req.url === "/internal/compress") {
    if (req.headers["x-internal-secret"] !== INTERNAL_SECRET) {
      return sendJson(res, 403, { error: "Forbidden" });
    }
    try {
      const body = await readJson(req);
      if (!body.videoId || !body.src) {
        return sendJson(res, 400, { error: "videoId and src are required" });
      }
      if (activeJob?.videoId === body.videoId || queue.some((j) => j.videoId === body.videoId)) {
        return sendJson(res, 202, { ok: true, alreadyQueued: true, queueLength: queue.length });
      }
      queue.push({
        videoId: String(body.videoId),
        src: String(body.src),
        group: body.group || "main",
        preset: body.preset || "balanced",
      });
      setImmediate(pumpQueue);
      return sendJson(res, 202, { ok: true, queued: true, queueLength: queue.length });
    } catch (err) {
      return sendJson(res, 400, { error: err.message });
    }
  }

  sendJson(res, 404, { error: "Not found" });
});

server.listen(PORT, "0.0.0.0", () => {
  console.log(`[media-service] Listening on :${PORT}, uploads=${UPLOADS_DIR}`);
  startRedisConsumerLoop();
});
