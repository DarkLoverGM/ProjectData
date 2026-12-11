/**
 * Web-OBS Compositor Engine:
 * - Renders Scenes & Sources onto an HTML5 Canvas (logical 1280x720 coordinate space scaled to 720p/1080p)
 * - Uses an inline Web Worker timer so FPS does NOT throttle when the streamer switches browser tabs/games
 * - Supports smooth crossfade scene transitions, PiP webcam borders/circle masks, images, scrolling tickers,
 *   Live HUD widget, and real-time Super Chat Alert banners rendered directly into the stream!
 * - Web Audio API Mixer merges Mic + Screen/System Audio + BGM with individual Gain + live VU Meter levels
 * - MediaRecorder captures the composed output stream to downloadable .webm video
 */

const LOGICAL_W = 1280;
const LOGICAL_H = 720;

function createWorkerTicker(fps, onTick) {
  const intervalMs = Math.max(15, Math.round(1000 / Math.max(15, fps || 30)));
  let worker = null;
  let fallbackTimer = null;

  try {
    const code = `let t = setInterval(() => postMessage(0), ${intervalMs}); self.onmessage = () => clearInterval(t);`;
    const blob = new Blob([code], { type: "application/javascript" });
    const url = URL.createObjectURL(blob);
    worker = new Worker(url);
    worker.onmessage = onTick;
    return () => {
      try {
        worker.postMessage("stop");
        worker.terminate();
        URL.revokeObjectURL(url);
      } catch {
        // ignore
      }
    };
  } catch {
    fallbackTimer = setInterval(onTick, intervalMs);
    return () => clearInterval(fallbackTimer);
  }
}

function drawRoundedRectPath(ctx, x, y, w, h, r) {
  const radius = Math.max(0, Math.min(r || 0, Math.min(w, h) / 2));
  ctx.beginPath();
  ctx.moveTo(x + radius, y);
  ctx.lineTo(x + w - radius, y);
  ctx.quadraticCurveTo(x + w, y, x + w, y + radius);
  ctx.lineTo(x + w, y + h - radius);
  ctx.quadraticCurveTo(x + w, y + h, x + w - radius, y + h);
  ctx.lineTo(x + radius, y + h);
  ctx.quadraticCurveTo(x, y + h, x, y + h - radius);
  ctx.lineTo(x, y + radius);
  ctx.quadraticCurveTo(x, y, x + radius, y);
  ctx.closePath();
}

function drawMediaFitted(ctx, media, mw, mh, x, y, w, h, fit = "cover") {
  if (!mw || !mh) return;
  const mediaRatio = mw / mh;
  const boxRatio = w / h;
  let dx = x;
  let dy = y;
  let dw = w;
  let dh = h;

  if (fit === "contain") {
    if (mediaRatio > boxRatio) {
      dh = w / mediaRatio;
      dy = y + (h - dh) / 2;
    } else {
      dw = h * mediaRatio;
      dx = x + (w - dw) / 2;
    }
    ctx.drawImage(media, dx, dy, dw, dh);
  } else {
    // cover crop
    let sx = 0;
    let sy = 0;
    let sw = mw;
    let sh = mh;
    if (mediaRatio > boxRatio) {
      sw = mh * boxRatio;
      sx = (mw - sw) / 2;
    } else {
      sh = mw / boxRatio;
      sy = (mh - sh) / 2;
    }
    ctx.drawImage(media, sx, sy, sw, sh, x, y, w, h);
  }
}

function makeHiddenVideo(stream) {
  const v = document.createElement("video");
  v.srcObject = stream;
  v.muted = true;
  v.playsInline = true;
  v.play().catch(() => {});
  return v;
}

export class ObsEngine {
  constructor() {
    this.canvas = null;
    this.ctx = null;
    this.prevCanvas = document.createElement("canvas");
    this.prevCanvas.width = LOGICAL_W;
    this.prevCanvas.height = LOGICAL_H;

    this.stopTicker = null;
    this.imageCache = new Map();

    // Live capture streams & hidden <video> elements
    this.cameraStream = null;
    this.cameraVideo = null;
    this.screenStream = null;
    this.screenVideo = null;

    // Web Audio API Mixer
    this.audioCtx = null;
    this.audioDest = null;
    this.channels = {
      mic: { source: null, gain: null, analyser: null, data: null },
      screen: { source: null, gain: null, analyser: null, data: null },
      bgm: { source: null, gain: null, analyser: null, data: null, audioEl: null, url: null },
    };

    // Composed MediaStream for WebRTC + MediaRecorder
    this.outputStream = null;
    this.canvasStream = null;
    this.recorder = null;
    this.recordedChunks = [];

    // Dynamic runtime state injected by LiveStudio
    this.getState = () => ({});
    this.hudData = { isLive: false, viewerCount: 0, likeCount: 0, startedAt: null };
    this.activeAlert = null; // { username, amount, content, color, expiresAt }
    this.lastSceneId = null;
    this.transitionStart = 0;
    this.transitionDuration = 340;
    this.frameStart = performance.now();
  }

  attachCanvas(canvas, getState) {
    this.canvas = canvas;
    this.ctx = canvas.getContext("2d", { alpha: false });
    this.getState = getState;
    this.applyOutputConfig();
    this.startLoop();
  }

  applyOutputConfig() {
    if (!this.canvas) return;
    const state = this.getState();
    const is1080 = state.resolution === "1920x1080";
    const targetW = is1080 ? 1920 : 1280;
    const targetH = is1080 ? 1080 : 720;
    if (this.canvas.width !== targetW || this.canvas.height !== targetH) {
      this.canvas.width = targetW;
      this.canvas.height = targetH;
      this.prevCanvas.width = targetW;
      this.prevCanvas.height = targetH;
    }
  }

  startLoop() {
    if (this.stopTicker) this.stopTicker();
    const fps = this.getState()?.fps || 30;
    this.stopTicker = createWorkerTicker(fps, () => this.renderFrame());
  }

  updateFps() {
    this.startLoop();
  }

  setHudData(patch) {
    this.hudData = { ...this.hudData, ...patch };
  }

  triggerSuperChatAlert(msg) {
    if (!msg) return;
    this.activeAlert = {
      username: msg.username || "Khán giả",
      amount: Number(msg.amount) || 0,
      content: msg.content || "",
      color: msg.color || "#e11d48",
      startedAt: performance.now(),
      expiresAt: performance.now() + 6500,
    };
  }

  ensureAudioContext() {
    if (!this.audioCtx) {
      const AC = window.AudioContext || window.webkitAudioContext;
      this.audioCtx = new AC();
      this.audioDest = this.audioCtx.createMediaStreamDestination();
    }
    if (this.audioCtx.state === "suspended") {
      this.audioCtx.resume().catch(() => {});
    }
  }

  connectAudioTrack(channelName, mediaStream) {
    this.disconnectAudioChannel(channelName);
    if (!mediaStream || mediaStream.getAudioTracks().length === 0) return;
    this.ensureAudioContext();
    const ch = this.channels[channelName];
    const audioOnly = new MediaStream(mediaStream.getAudioTracks());
    ch.source = this.audioCtx.createMediaStreamSource(audioOnly);
    ch.gain = this.audioCtx.createGain();
    ch.analyser = this.audioCtx.createAnalyser();
    ch.analyser.fftSize = 256;
    ch.data = new Uint8Array(ch.analyser.frequencyBinCount);

    const mixerCfg = this.getState()?.mixer?.[channelName] || { volume: 1, muted: false };
    ch.gain.gain.value = mixerCfg.muted ? 0 : mixerCfg.volume;

    ch.source.connect(ch.gain);
    ch.gain.connect(ch.analyser);
    ch.analyser.connect(this.audioDest);
  }

  disconnectAudioChannel(channelName) {
    const ch = this.channels[channelName];
    if (!ch) return;
    try {
      ch.source?.disconnect();
      ch.gain?.disconnect();
      ch.analyser?.disconnect();
    } catch {
      // ignore
    }
    if (channelName === "bgm" && ch.audioEl) {
      ch.audioEl.pause();
      if (ch.url) URL.revokeObjectURL(ch.url);
      ch.audioEl = null;
      ch.url = null;
    }
    ch.source = null;
    ch.gain = null;
    ch.analyser = null;
    ch.data = null;
  }

  syncMixerGains(mixer) {
    if (!mixer) return;
    for (const key of ["mic", "screen", "bgm"]) {
      const ch = this.channels[key];
      const cfg = mixer[key];
      if (ch?.gain && cfg) {
        ch.gain.gain.value = cfg.muted ? 0 : Math.max(0, Math.min(1.5, Number(cfg.volume) || 0));
      }
    }
  }

  getAudioLevels() {
    const levels = { mic: 0, screen: 0, bgm: 0 };
    for (const key of ["mic", "screen", "bgm"]) {
      const ch = this.channels[key];
      if (!ch?.analyser || !ch.data) continue;
      ch.analyser.getByteTimeDomainData(ch.data);
      let sum = 0;
      for (let i = 0; i < ch.data.length; i++) {
        const v = (ch.data[i] - 128) / 128;
        sum += v * v;
      }
      const rms = Math.sqrt(sum / ch.data.length);
      levels[key] = Math.min(100, Math.round(rms * 260));
    }
    return levels;
  }

  async enableCamera({ withMic = true } = {}) {
    this.stopCamera();
    const stream = await navigator.mediaDevices.getUserMedia({
      video: { width: { ideal: 1280 }, height: { ideal: 720 } },
      audio: withMic
        ? { echoCancellation: true, noiseSuppression: true, autoGainControl: true }
        : false,
    });
    this.cameraStream = stream;
    this.cameraVideo = makeHiddenVideo(stream);
    if (withMic && stream.getAudioTracks().length > 0) {
      this.connectAudioTrack("mic", stream);
    }
    return stream;
  }

  stopCamera() {
    this.disconnectAudioChannel("mic");
    this.cameraStream?.getTracks().forEach((t) => t.stop());
    this.cameraStream = null;
    this.cameraVideo = null;
  }

  async enableScreen(onEnded) {
    this.stopScreen();
    const stream = await navigator.mediaDevices.getDisplayMedia({
      video: { frameRate: { ideal: 30, max: 60 } },
      audio: true,
    });
    this.screenStream = stream;
    this.screenVideo = makeHiddenVideo(stream);
    if (stream.getAudioTracks().length > 0) {
      this.connectAudioTrack("screen", stream);
    }
    const videoTrack = stream.getVideoTracks()[0];
    if (videoTrack) {
      videoTrack.addEventListener("ended", () => {
        this.stopScreen();
        onEnded?.();
      });
    }
    return stream;
  }

  stopScreen() {
    this.disconnectAudioChannel("screen");
    this.screenStream?.getTracks().forEach((t) => t.stop());
    this.screenStream = null;
    this.screenVideo = null;
  }

  setBgmFile(file) {
    this.disconnectAudioChannel("bgm");
    if (!file) return;
    this.ensureAudioContext();
    const url = URL.createObjectURL(file);
    const audioEl = new Audio(url);
    audioEl.loop = true;
    audioEl.crossOrigin = "anonymous";
    const ch = this.channels.bgm;
    ch.audioEl = audioEl;
    ch.url = url;
    ch.source = this.audioCtx.createMediaElementSource(audioEl);
    ch.gain = this.audioCtx.createGain();
    ch.analyser = this.audioCtx.createAnalyser();
    ch.analyser.fftSize = 256;
    ch.data = new Uint8Array(ch.analyser.frequencyBinCount);

    const cfg = this.getState()?.mixer?.bgm || { volume: 0.35, muted: false };
    ch.gain.gain.value = cfg.muted ? 0 : cfg.volume;

    ch.source.connect(ch.gain);
    ch.gain.connect(ch.analyser);
    ch.analyser.connect(this.audioDest);
    // Also play softly in local speakers so streamer hears BGM
    ch.gain.connect(this.audioCtx.destination);
    audioEl.play().catch(() => {});
  }

  getOutputStream() {
    if (!this.canvas) return null;
    this.ensureAudioContext();
    if (!this.outputStream) {
      const fps = this.getState()?.fps || 30;
      this.canvasStream = this.canvas.captureStream(fps);
      const tracks = [
        ...this.canvasStream.getVideoTracks(),
        ...this.audioDest.stream.getAudioTracks(),
      ];
      this.outputStream = new MediaStream(tracks);
    }
    return this.outputStream;
  }

  startRecording(onStopCallback) {
    const stream = this.getOutputStream();
    if (!stream) return false;
    this.recordedChunks = [];
    const mimeCandidates = [
      "video/webm;codecs=vp9,opus",
      "video/webm;codecs=vp8,opus",
      "video/webm",
    ];
    const mimeType = mimeCandidates.find((m) => MediaRecorder.isTypeSupported(m)) || "";
    this.recorder = new MediaRecorder(stream, mimeType ? { mimeType, videoBitsPerSecond: 3_500_000 } : undefined);
    this.recorder.ondataavailable = (e) => {
      if (e.data && e.data.size > 0) this.recordedChunks.push(e.data);
    };
    this.recorder.onstop = () => {
      const blob = new Blob(this.recordedChunks, { type: "video/webm" });
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = `myweb-live-${new Date().toISOString().replace(/[:.]/g, "-")}.webm`;
      a.click();
      setTimeout(() => URL.revokeObjectURL(url), 5000);
      onStopCallback?.();
    };
    this.recorder.start(1000);
    return true;
  }

  stopRecording() {
    if (this.recorder && this.recorder.state !== "inactive") {
      this.recorder.stop();
    }
  }

  getCachedImage(src) {
    if (!src) return null;
    let entry = this.imageCache.get(src);
    if (!entry) {
      const img = new Image();
      img.crossOrigin = "anonymous";
      entry = { img, loaded: false };
      img.onload = () => {
        entry.loaded = true;
      };
      img.src = src;
      this.imageCache.set(src, entry);
    }
    return entry.loaded ? entry.img : null;
  }

  renderFrame() {
    if (!this.canvas || !this.ctx) return;
    this.applyOutputConfig();

    const state = this.getState();
    const scenes = state.scenes || [];
    const activeScene = scenes.find((s) => s.id === state.activeSceneId) || scenes[0];
    if (!activeScene) return;

    const ctx = this.ctx;
    const cw = this.canvas.width;
    const ch = this.canvas.height;
    const sx = cw / LOGICAL_W;
    const sy = ch / LOGICAL_H;
    const now = performance.now();

    // Detect scene change for smooth crossfade
    if (this.lastSceneId && this.lastSceneId !== activeScene.id && state.transition === "fade") {
      const pctx = this.prevCanvas.getContext("2d");
      pctx.drawImage(this.canvas, 0, 0, cw, ch);
      this.transitionStart = now;
    }
    this.lastSceneId = activeScene.id;

    // Clear base frame
    ctx.save();
    ctx.fillStyle = "#090b10";
    ctx.fillRect(0, 0, cw, ch);

    // Scale logical 1280x720 coordinates cleanly to output canvas size
    ctx.scale(sx, sy);

    const sources = activeScene.sources || [];
    for (const src of sources) {
      if (!src.visible) continue;
      ctx.save();
      ctx.globalAlpha = src.opacity ?? 1;
      this.drawSource(ctx, src, now);
      ctx.restore();
    }

    // Draw Super Chat Alert popup if active
    if (this.activeAlert) {
      if (now > this.activeAlert.expiresAt) {
        this.activeAlert = null;
      } else {
        this.drawSuperChatAlert(ctx, this.activeAlert, now);
      }
    }

    ctx.restore();

    // Blend previous scene frame during crossfade transition
    if (this.transitionStart > 0) {
      const progress = (now - this.transitionStart) / this.transitionDuration;
      if (progress >= 1) {
        this.transitionStart = 0;
      } else {
        ctx.save();
        ctx.globalAlpha = 1 - progress;
        ctx.drawImage(this.prevCanvas, 0, 0, cw, ch);
        ctx.restore();
      }
    }
  }

  drawSource(ctx, src, now) {
    const { x, y, w, h } = src;

    if (src.type === "color") {
      if (src.gradient) {
        const g = ctx.createLinearGradient(x, y, x + w, y + h);
        g.addColorStop(0, src.color1 || "#0b0f19");
        g.addColorStop(1, src.color2 || "#1e1b4b");
        ctx.fillStyle = g;
      } else {
        ctx.fillStyle = src.color1 || "#0b0f19";
      }
      drawRoundedRectPath(ctx, x, y, w, h, src.borderRadius || 0);
      ctx.fill();
      return;
    }

    if (src.type === "screen") {
      const vid = this.screenVideo;
      if (vid && vid.readyState >= 2) {
        drawRoundedRectPath(ctx, x, y, w, h, src.borderRadius || 0);
        ctx.clip();
        drawMediaFitted(ctx, vid, vid.videoWidth, vid.videoHeight, x, y, w, h, src.fit || "contain");
      } else {
        // Subtle placeholder only when not actively streaming or screen not selected yet
        ctx.fillStyle = "rgba(15, 23, 42, 0.55)";
        drawRoundedRectPath(ctx, x, y, w, h, src.borderRadius || 0);
        ctx.fill();
        ctx.strokeStyle = "rgba(148, 163, 184, 0.25)";
        ctx.setLineDash([10, 8]);
        ctx.lineWidth = 2;
        ctx.stroke();
        ctx.setLineDash([]);
        ctx.fillStyle = "rgba(226, 232, 240, 0.65)";
        ctx.font = "600 22px Inter, sans-serif";
        ctx.textAlign = "center";
        ctx.textBaseline = "middle";
        ctx.fillText("🖥️ Nguồn Chia sẻ màn hình (Bấm 'Bật màn hình' bên dưới)", x + w / 2, y + h / 2);
      }
      return;
    }

    if (src.type === "camera") {
      const vid = this.cameraVideo;
      ctx.save();
      if (src.shape === "circle") {
        const cx = x + w / 2;
        const cy = y + h / 2;
        const r = Math.min(w, h) / 2;
        ctx.beginPath();
        ctx.arc(cx, cy, r, 0, Math.PI * 2);
        ctx.closePath();
      } else {
        drawRoundedRectPath(ctx, x, y, w, h, src.borderRadius ?? 16);
      }
      ctx.clip();

      if (vid && vid.readyState >= 2) {
        if (src.mirror) {
          ctx.translate(x + w, y);
          ctx.scale(-1, 1);
          drawMediaFitted(ctx, vid, vid.videoWidth, vid.videoHeight, 0, 0, w, h, "cover");
        } else {
          drawMediaFitted(ctx, vid, vid.videoWidth, vid.videoHeight, x, y, w, h, "cover");
        }
      } else {
        ctx.fillStyle = "#111827";
        ctx.fillRect(x, y, w, h);
        ctx.fillStyle = "#94a3b8";
        ctx.font = "600 16px Inter, sans-serif";
        ctx.textAlign = "center";
        ctx.textBaseline = "middle";
        ctx.fillText("📷 Webcam chưa bật", x + w / 2, y + h / 2);
      }
      ctx.restore();

      if (src.borderWidth > 0) {
        ctx.strokeStyle = src.borderColor || "#f43f5e";
        ctx.lineWidth = src.borderWidth;
        if (src.shape === "circle") {
          ctx.beginPath();
          ctx.arc(x + w / 2, y + h / 2, Math.min(w, h) / 2 - src.borderWidth / 2, 0, Math.PI * 2);
          ctx.stroke();
        } else {
          drawRoundedRectPath(ctx, x, y, w, h, src.borderRadius ?? 16);
          ctx.stroke();
        }
      }
      return;
    }

    if (src.type === "image") {
      const img = this.getCachedImage(src.src);
      if (img) {
        drawRoundedRectPath(ctx, x, y, w, h, src.borderRadius || 0);
        ctx.clip();
        drawMediaFitted(ctx, img, img.naturalWidth, img.naturalHeight, x, y, w, h, src.fit || "contain");
      }
      return;
    }

    if (src.type === "text") {
      const bgAlpha = src.bgOpacity ?? 0.75;
      drawRoundedRectPath(ctx, x, y, w, h, src.borderRadius ?? 12);
      ctx.clip();

      if (bgAlpha > 0) {
        ctx.save();
        ctx.globalAlpha = (src.opacity ?? 1) * bgAlpha;
        ctx.fillStyle = src.bgColor || "#0f172a";
        ctx.fillRect(x, y, w, h);
        ctx.restore();
      }

      const fontSize = src.fontSize || 24;
      ctx.font = `${src.bold ? "700" : "500"} ${fontSize}px Inter, -apple-system, sans-serif`;
      ctx.fillStyle = src.color || "#ffffff";
      ctx.textBaseline = "middle";
      const text = src.text || "";

      if (src.scrolling && text.length > 0) {
        const tw = ctx.measureText(text).width;
        const speed = 75; // px per second
        const travel = w + tw + 60;
        const offset = (((now - this.frameStart) / 1000) * speed) % travel;
        ctx.textAlign = "left";
        ctx.fillText(text, x + w - offset, y + h / 2);
      } else {
        const align = src.align || "left";
        ctx.textAlign = align;
        const tx = align === "center" ? x + w / 2 : align === "right" ? x + w - 18 : x + 18;
        ctx.fillText(text, tx, y + h / 2, w - 36);
      }
      return;
    }

    if (src.type === "widget") {
      drawRoundedRectPath(ctx, x, y, w, h, 26);
      ctx.fillStyle = "rgba(9, 11, 16, 0.76)";
      ctx.fill();
      ctx.strokeStyle = "rgba(244, 63, 94, 0.55)";
      ctx.lineWidth = 2;
      ctx.stroke();

      // Pulsing dot
      const pulse = 0.65 + 0.35 * Math.sin(now / 260);
      ctx.fillStyle = this.hudData.isLive ? `rgba(244, 63, 94, ${pulse})` : "#94a3b8";
      ctx.beginPath();
      ctx.arc(x + 24, y + h / 2, 7, 0, Math.PI * 2);
      ctx.fill();

      ctx.fillStyle = "#ffffff";
      ctx.font = "800 16px Inter, sans-serif";
      ctx.textAlign = "left";
      ctx.textBaseline = "middle";
      const label = this.hudData.isLive ? "LIVE" : "PREVIEW";
      ctx.fillText(label, x + 40, y + h / 2);

      // Divider
      ctx.fillStyle = "rgba(255,255,255,0.22)";
      ctx.fillRect(x + 114, y + 12, 1.5, h - 24);

      // Viewers & time
      ctx.fillStyle = "#f8fafc";
      ctx.font = "600 15px Inter, sans-serif";
      const clock = new Date().toLocaleTimeString("vi-VN", { hour: "2-digit", minute: "2-digit", second: "2-digit" });
      ctx.fillText(`👁 ${this.hudData.viewerCount || 0}   ❤️ ${this.hudData.likeCount || 0}   ${clock}`, x + 128, y + h / 2);
    }
  }

  drawSuperChatAlert(ctx, alert, now) {
    const elapsed = now - alert.startedAt;
    const remaining = alert.expiresAt - now;
    const enter = Math.min(1, elapsed / 300);
    const exit = Math.min(1, remaining / 400);
    const alpha = Math.min(enter, exit);
    const yOffset = (1 - enter) * -30;

    const w = 520;
    const h = 112;
    const x = (LOGICAL_W - w) / 2;
    const y = 34 + yOffset;

    ctx.save();
    ctx.globalAlpha = alpha;
    drawRoundedRectPath(ctx, x, y, w, h, 22);
    const grad = ctx.createLinearGradient(x, y, x + w, y + h);
    grad.addColorStop(0, alert.color || "#e11d48");
    grad.addColorStop(1, "#0f172a");
    ctx.fillStyle = grad;
    ctx.fill();
    ctx.strokeStyle = "rgba(255,255,255,0.4)";
    ctx.lineWidth = 2.5;
    ctx.stroke();

    ctx.fillStyle = "#fef08a";
    ctx.font = "800 15px Inter, sans-serif";
    ctx.textAlign = "left";
    ctx.textBaseline = "top";
    const amountText = `${Number(alert.amount).toLocaleString("vi-VN")}đ`;
    ctx.fillText(`💎 SUPER CHAT · ${amountText}`, x + 22, y + 16);

    ctx.fillStyle = "#ffffff";
    ctx.font = "700 20px Inter, sans-serif";
    ctx.fillText(alert.username, x + 22, y + 40);

    ctx.fillStyle = "rgba(255,255,255,0.92)";
    ctx.font = "500 16px Inter, sans-serif";
    ctx.fillText(alert.content.slice(0, 62), x + 22, y + 72, w - 44);
    ctx.restore();
  }

  destroy() {
    if (this.stopTicker) this.stopTicker();
    this.stopRecording();
    this.stopCamera();
    this.stopScreen();
    this.disconnectAudioChannel("bgm");
    this.canvasStream?.getTracks().forEach((t) => t.stop());
    this.audioCtx?.close().catch(() => {});
    this.audioCtx = null;
    this.outputStream = null;
  }
}
