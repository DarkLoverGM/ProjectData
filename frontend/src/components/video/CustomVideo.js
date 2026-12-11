import { useEffect, useRef, useState } from "react";
import { useNavigate, useParams, useSearchParams } from "react-router-dom";
import Hls from "hls.js";
import VideoControls from "./VideoController";
import { sendRealtime } from "../../utils/realtime";
import { activeCues } from "../../utils/subtitle";
import { useVideoStore } from "../../store/videoHistoryStore";
const API_URL = process.env.REACT_APP_API_URL || "";

// Ngôn ngữ phụ đề người xem chọn lần trước (null = tắt), dùng lại cho video sau
const CC_PREF_KEY = "cc-lang";
const readCcPref = () => {
  try { return localStorage.getItem(CC_PREF_KEY) || null; } catch { return null; }
};
const saveCcPref = (lang) => {
  try {
    if (lang) localStorage.setItem(CC_PREF_KEY, lang);
    else localStorage.removeItem(CC_PREF_KEY);
  } catch {}
};

export default function CustomVideoPlayer({
  id,
  src,
  hlsUrl,
  title,
  slug,
  poster,
  autoPlay = false,
  autoRotate = true,
  jumpToTime,
  floating,
  mobileMode,
  speciallist,
  // false: không gửi lượt xem (admin xem để duyệt, xem pages/admin/VideoReview.js)
  countView = true
}) {
  // Mốc OP (giây), không phải video nào cũng có -> undefined thì không hiện nút Skip OP
  const op = speciallist?.op;
  const { id: routeId, slug: routeSlug } = useParams();
  const [searchParams] = useSearchParams();
  const containerRef = useRef(null);
  const audioRef = useRef(null);
  const videoRef = useRef(null);
  const navigate = useNavigate();
  const [fs, setFs] = useState(false);
  const [isPlaying, setIsPlaying] = useState(autoPlay);
  const [progress, setProgress] = useState(0);
  const [isLoading, setIsLoading] = useState(false);
  const [showControls, setShowControls] = useState(true);
  const [showCursor, setShowCursor] = useState(false);
  const [currentTime, setCurrentTime] = useState(0);
  const [duration, setDuration] = useState(0);
  const [volume, setVolume] = useState(0.01);
  const [playbackRate, setPlaybackRate] = useState(1);
  const [prevVolume, setPrevVolume] = useState(1);
  const [isMuted, setIsMuted] = useState(false);
  const viewSentRef = useRef(false);
  const [pipSize, setPipSize] = useState(null);
  const [PiP, setPiP] = useState(false);
  const [bufferedTime, setBufferedTime] = useState(0);

  // HLS Adaptive Bitrate (ABR) state
  const hlsRef = useRef(null);
  const [hlsActive, setHlsActive] = useState(false);
  const [qualityLevels, setQualityLevels] = useState([]);
  const [selectedQuality, setSelectedQuality] = useState(-1); // -1 = Auto ABR
  const [activeHeight, setActiveHeight] = useState(0);
  const [nativeHeight, setNativeHeight] = useState(0);

  useEffect(() => {
    const video = videoRef.current;
    if (!video) return;

    const resumeTime = video.currentTime || 0;
    const wasPlaying = !video.paused && !video.ended;

    if (hlsRef.current) {
      hlsRef.current.destroy();
      hlsRef.current = null;
    }
    setHlsActive(false);
    setQualityLevels([]);
    setSelectedQuality(-1);
    setActiveHeight(0);

    const resolveUrl = (u) => {
      if (!u) return "";
      if (/^https?:\/\//i.test(u)) return u;
      return `${API_URL}${u}`;
    };

    const fallbackMp4 = () => {
      if (hlsRef.current) {
        hlsRef.current.destroy();
        hlsRef.current = null;
      }
      setHlsActive(false);
      setQualityLevels([]);
      if (video && src) {
        video.src = resolveUrl(src);
        video.load();
      }
    };

    if (hlsUrl && Hls.isSupported()) {
      const hls = new Hls({
        capLevelToPlayerSize: true,
        startLevel: -1,
        enableWorker: true,
        maxBufferLength: 24,
      });
      hlsRef.current = hls;
      hls.loadSource(resolveUrl(hlsUrl));
      hls.attachMedia(video);

      hls.on(Hls.Events.MANIFEST_PARSED, (_event, data) => {
        setHlsActive(true);
        const levels = (data.levels || [])
          .map((lvl, index) => ({
            index,
            height: lvl.height || 0,
            bitrate: lvl.bitrate || 0,
            label: lvl.height ? `${lvl.height}p` : `Mức ${index + 1}`,
          }))
          .sort((a, b) => b.height - a.height || b.bitrate - a.bitrate);
        setQualityLevels([{ index: -1, height: 0, label: "Auto" }, ...levels]);
        if (resumeTime > 0.5) {
          video.currentTime = resumeTime;
        }
        if (wasPlaying) {
          video.play().catch(() => {});
        }
      });

      hls.on(Hls.Events.LEVEL_SWITCHED, (_event, data) => {
        const lvl = hls.levels?.[data.level];
        if (lvl?.height) setActiveHeight(lvl.height);
      });

      hls.on(Hls.Events.ERROR, (_event, data) => {
        if (data?.fatal) {
          if (data.type === Hls.ErrorTypes.MEDIA_ERROR) {
            hls.recoverMediaError();
          } else {
            console.warn("[HLS] Fatal error, falling back to MP4:", data.details);
            fallbackMp4();
          }
        }
      });

      return () => {
        hls.destroy();
        hlsRef.current = null;
      };
    }

    if (hlsUrl && video.canPlayType("application/vnd.apple.mpegurl")) {
      video.src = resolveUrl(hlsUrl);
      setHlsActive(true);
      return;
    }

    if (src) {
      video.src = resolveUrl(src);
    }
  }, [src, hlsUrl]);

  const handleQualityChange = (levelIndex) => {
    setSelectedQuality(levelIndex);
    if (hlsRef.current) {
      // currentLevel = -1 bật Auto ABR; >= 0 chuyển ngay sang độ phân giải đã chọn
      hlsRef.current.currentLevel = levelIndex;
    }
  };

  // Phụ đề (CC): tự vẽ bằng <div> thay vì <track> để vẫn hiện khi fullscreen container
  // và không vướng CORS (API khác cổng với frontend)
  const [subtitleTracks, setSubtitleTracks] = useState([]);
  const [ccLang, setCcLang] = useState(readCcPref);
  const subtitleTracksRef = useRef([]);

  useEffect(() => {
    let cancelled = false;
    setSubtitleTracks([]);
    if (!id) return;
    fetch(`${API_URL}/api/videos/subtitles/${id}`)
      .then((res) => (res.ok ? res.json() : { subtitles: [] }))
      .then((data) => { if (!cancelled) setSubtitleTracks(data.subtitles || []); })
      .catch(() => {});
    return () => { cancelled = true; };
  }, [id]);

  useEffect(() => { subtitleTracksRef.current = subtitleTracks; }, [subtitleTracks]);
  useEffect(() => { saveCcPref(ccLang); }, [ccLang]);

  // Bấm nút CC / phím C: Tắt -> VI -> EN -> Tắt (chỉ các ngôn ngữ video này có)
  const cycleCC = () => {
    const langs = subtitleTracksRef.current.map((t) => t.lang);
    if (!langs.length) return;
    setCcLang((prev) => {
      const i = langs.indexOf(prev);
      return i === langs.length - 1 ? null : langs[i + 1]; // đang tắt (i = -1) -> ngôn ngữ đầu tiên
    });
  };
  const activeTrack = subtitleTracks.find((t) => t.lang === ccLang) || null;
  const currentCues = activeTrack ? activeCues(activeTrack.cues, currentTime) : [];
  const [SkipOP, setSkipOP] = useState(false);
  const isFloating = floating && !PiP;
  const [position, setPosition] = useState(null);
  const dragRef = useRef({
      dragging: false,
      offsetX: 0,
      offsetY: 0
  });

  useEffect(() => {
    const video = videoRef.current;
    const audio = audioRef.current;
    if (!video || !audio) return;

    const handleVisibilityChange = () => {
      if (document.visibilityState === "hidden") {
        if (!video.paused) {
          video.pause();
          audio.currentTime = video.currentTime;
          audio.play().catch(err => console.warn("Audio play err:", err));
        }
      } else {
        if (!audio.paused) {
          audio.pause();
          video.currentTime = audio.currentTime;
          video.play().catch(err => console.warn("Video resume err:", err));
        }
      }
    };

    document.addEventListener("visibilitychange", handleVisibilityChange);
    return () => {
      document.removeEventListener("visibilitychange", handleVisibilityChange);
    };
  }, []);

  useEffect(() => {
    const video = videoRef.current;
    const audio = audioRef.current;
    if (!video || !audio) return;

    const syncVolume = () => {
      audio.volume = video.volume;
      audio.muted = video.muted;
    };

    video.addEventListener("volumechange", syncVolume);

    return () => {
      video.removeEventListener("volumechange", syncVolume);
    };
  }, []);

  // <video> mặc định volume = 1, state `volume` chỉ là con số trên UI: phải tự gán xuống element,
  // nếu không lúc mới vào sẽ phát 100% dù thanh âm lượng hiện 1%.
  useEffect(() => {
    const video = videoRef.current;
    if (!video) return;
    video.volume = volume;
    video.muted = volume === 0;
    if (audioRef.current) {
      audioRef.current.volume = volume;
      audioRef.current.muted = volume === 0;
    }
  }, [volume]);

  useEffect(() => {
    const video = videoRef.current;
    const audio = audioRef.current;
    if (!video || !audio) return;

    // Khi tab hiện, <video onTimeUpdate={handleTimeUpdate}> đã cập nhật state rồi,
    // nên ở đây chỉ cần lo trường hợp phát bằng <audio> lúc tab bị ẩn.
    const updateFromAudio = () => {
      if (document.hidden) {
        setCurrentTime(audio.currentTime);
        setDuration(audio.duration || video.duration || 0);
        setProgress((audio.currentTime / (audio.duration || video.duration)) * 100 || 0);
      }
    };

    audio.addEventListener("timeupdate", updateFromAudio);

    return () => {
      audio.removeEventListener("timeupdate", updateFromAudio);
    };
  }, []);
  useEffect(() => {
    const handleKeyDown = (e) => {
      const video = videoRef.current;
      if (!video) return;
      // Đang gõ (comment, tìm kiếm...) thì để phím cho ô nhập, không điều khiển player
      // (thanh tua/âm lượng là <input type="range"> nên vẫn cho phím tắt chạy)
      const t = e.target;
      const isTextInput = t.tagName === "INPUT" && !["range", "checkbox", "radio", "button"].includes(t.type);
      if (isTextInput || t.tagName === "TEXTAREA" || t.tagName === "SELECT" || t.isContentEditable) return;
      // Chừa tổ hợp phím của trình duyệt (Ctrl+F, Ctrl+P, Alt+←...)
      if (e.ctrlKey || e.metaKey || e.altKey) return;

      switch (e.code) {
        case "Space":
          e.preventDefault();
          togglePlay();
          break;
        case "ArrowRight":
          e.preventDefault();
          handleSkipForward();
          break;
        case "ArrowLeft":
          e.preventDefault();
          handleSkipBackward();
          break;
        case "Digit0":
          video.currentTime = 0;
          setCurrentTime(0);
          setProgress(0);
          break;
        case "Digit1":
        case "Digit2":
        case "Digit3":
        case "Digit4":
        case "Digit5":
        case "Digit6":
        case "Digit7":
        case "Digit8":
        case "Digit9": {
          const num = parseInt(e.code.replace(/\D/g, ""), 10);
          const newTime = (video.duration * num) / 10;
          video.currentTime = newTime;
          setCurrentTime(newTime);
          setProgress((newTime / video.duration) * 100);
          break;
        }
        case "KeyF":
          e.preventDefault();
          toggleFullscreen();
          break;
        case "KeyM":
          e.preventDefault();
          toggleMute();
          break;
        case "KeyC":
          e.preventDefault();
          cycleCC();
          break;
        case "KeyP":
          e.preventDefault();
          togglePiP();
          break;
        case "ArrowUp": {
          e.preventDefault();
          handleVolumeChange(v => Math.min(v + 0.1, 1));
          break;
        }
        case "ArrowDown": {
          e.preventDefault();
          handleVolumeChange(v => Math.min(v - 0.1, 1));
          break;
        }
        default:
          break;
      }
    };

    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, []);


  const togglePlay = () => {
    const video = videoRef.current;
    if (!video) return;
    if (video.paused || video.ended) {
      if (video.ended) {
        video.currentTime = 0;
        handleNext();
      }
      video.play();
      setIsPlaying(true);
    } else {
      video.pause();
      setIsPlaying(false);
    }
  };
  const toggleFullscreen = () => {
    const container = containerRef.current;

    if (!document.fullscreenElement && container) {
      setFs(true);
      container.requestFullscreen().then(() => {
        if (autoRotate && window.screen.orientation?.lock) {
          window.screen.orientation
            .lock("landscape")
            .catch((err) => console.warn("Không thể xoay ngang:", err));
        }
      });
    } else {
      document.exitFullscreen();
      setFs(false);
      if (window.screen.orientation?.unlock) {
        window.screen.orientation.unlock();
      }
    }
  };
  useEffect(() => {
    const handleFullscreenChange = () => {
      const isFS = Boolean(document.fullscreenElement);
      setFs(isFS);

      if (!isFS && window.screen.orientation?.unlock) {
        window.screen.orientation.unlock();
      }
    };

    document.addEventListener("fullscreenchange", handleFullscreenChange);
    return () =>
      document.removeEventListener("fullscreenchange", handleFullscreenChange);
  }, []);

  const handleTimeUpdate = () => {
    const video = videoRef.current;
    const t = video.currentTime;
    if (video) {
      setCurrentTime(t);
      setDuration(video.duration);
      setProgress((t / video.duration) * 100 || 0);
    }
    if (op && t >= op.start && t < op.end) {
        setSkipOP(true);
    } else {
        setSkipOP(false);
    }
  };

  const watchTimeRef = useRef(0);
  const lastTimeRef = useRef(null);

  useEffect(() => {
    viewSentRef.current = false;
    watchTimeRef.current = 0;
    lastTimeRef.current = null;
  }, [id, slug]);

  useEffect(() => {
    const video = videoRef.current;
    if (!video || !slug || !id || !countView) return;

    const handleWatchProgress = () => {
      if (viewSentRef.current) return;

      const current = video.currentTime;
      if (lastTimeRef.current !== null && !video.paused) {
        const delta = current - lastTimeRef.current;
        if (delta > 0 && delta < 1.5) {
          watchTimeRef.current += delta;
          if (watchTimeRef.current >= 10) {
            // Dùng ref thay vì state để effect không chạy lại giữa chừng.
            // Gửi qua kết nối WS dùng chung, server phát video:stats cho người đang xem
            viewSentRef.current = true;
            sendRealtime({ type: "view", id: id, slug: slug });
          }
        }
      }
      lastTimeRef.current = current;
    };

    video.addEventListener("timeupdate", handleWatchProgress);
    return () => {
      video.removeEventListener("timeupdate", handleWatchProgress);
    };
  }, [id, slug, countView]);

  const handleVolumeChange = (vol) => {
    setVolume(prev => {
      const newVol =
        typeof vol === "function"
          ? vol(prev)
          : parseFloat(vol);

      if (isNaN(newVol) || newVol < 0 || newVol > 1) return prev;

      setIsMuted(newVol === 0);

      if (videoRef.current) {
        videoRef.current.volume = newVol;
        videoRef.current.muted = newVol === 0;
      }

      return newVol;
    });
  };


  const toggleMute = () => {
    const video = videoRef.current;
    if (!video) return;

    const newMuted = !isMuted;
    setIsMuted(newMuted);

    if (newMuted) {
      setPrevVolume(volume);
      setVolume(0);
      video.volume = 0;
      video.muted = true;
    } else {
      setVolume(prevVolume);
      video.volume = prevVolume;
      video.muted = false;
    }
  };

  const handleRateChange = (rate) => {
    setPlaybackRate(rate);
    if (videoRef.current) {
      videoRef.current.playbackRate = rate;
    }
  };

  const handleSeekChange = (time) => {
    if (videoRef.current) {
      videoRef.current.currentTime = time;
    }
    setCurrentTime(time);
    setProgress((time / duration) * 100);
  };

  useEffect(() => {
    let timeoutId;
    const handleMouseMove = () => {
      const video = videoRef.current;
      const shouldHide = video && !video.paused;

      setShowControls(true);
      setShowCursor(true);
      clearTimeout(timeoutId);
      if (shouldHide) {
        timeoutId = setTimeout(() => {
          setShowControls(false);
          setShowCursor(false);
        }, 2000);
      }
    };

    const container = containerRef.current;
    container?.addEventListener("mousemove", handleMouseMove);

    return () => {
      container?.removeEventListener("mousemove", handleMouseMove);
      clearTimeout(timeoutId);
    };
  }, []);

  const formatTime = (sec) => {
    if (isNaN(sec)) return "0:00";
    const minutes = Math.floor(sec / 60);
    const seconds = Math.floor(sec % 60).toString().padStart(2, "0");
    return `${minutes}:${seconds}`;
  };

  const handleSkipForward = () => {
    if (videoRef.current) {
      const newTime = Math.min(videoRef.current.currentTime + 10, videoRef.current.duration);
      videoRef.current.currentTime = newTime;
      setCurrentTime(newTime);
      setProgress((newTime / duration) * 100);
    }
  };

  const handleSkipBackward = () => {
    if (videoRef.current) {
      const newTime = Math.max(videoRef.current.currentTime - 10, 0);
      videoRef.current.currentTime = newTime;
      setCurrentTime(newTime);
      setProgress((newTime / duration) * 100);
    }
  };

  // Hàng đợi video đã xem (xem store/videoHistoryStore.js): prev/next đi lùi/tới trong hàng đợi,
  // chỉ khi ra khỏi hai đầu mới hỏi server video mới
  const visit = useVideoStore((state) => state.visit);
  const queueLength = useVideoStore((state) => state.queue.length);
  useEffect(() => {
    if (routeId) visit({ id: routeId, slug: routeSlug });
  }, [routeId, routeSlug, visit]);

  const listName = searchParams.get("list");
  // Hàng đợi chỉ có 1 video (vừa mở) -> chưa có gì để lùi lại. Playlist thư viện thì vẫn lùi theo list.
  const prevDisabled = listName !== "library" && queueLength <= 1;
  const watchPath = (v) =>
    `/watch/${v.slug || "video"}/${v.id}${listName ? `?list=${listName}` : ""}`;
  const toEntry = (v) => ({ id: v.id, slug: v.info?.slug || encodeURIComponent(v.info?.title || "") });

  // Mở từ thư viện (?list=library): next/prev đi theo thứ tự trong thư viện, hết list thì quay vòng
  const stepInList = async (step) => {
    if (listName !== "library") return false;
    const res = await fetch(`${API_URL}/api/videos/library`, { credentials: "include" });
    if (!res.ok) return false;
    const list = (await res.json())?.Main || [];
    const idx = list.findIndex((v) => String(v.id) === String(routeId));
    // Video không còn trong thư viện (đã xoá) -> dùng hàng đợi như bình thường
    if (idx === -1) return false;
    const target = list[(idx + step + list.length) % list.length];
    if (String(target.id) !== String(routeId)) navigate(watchPath(toEntry(target)));
    return true;
  };

  // step = 1 (next) | -1 (prev)
  const step = async (dir) => {
    if (!routeId) return;
    if (dir < 0 && prevDisabled) return;
    if (await stepInList(dir)) return;

    const { queue, cursor, moveTo, append, prepend } = useVideoStore.getState();
    const target = queue[cursor + dir];
    if (target) {
      moveTo(cursor + dir);
      navigate(watchPath(target));
      return;
    }

    // Hết hàng đợi theo hướng này -> lấy video mới, bỏ qua những video đã có trong hàng đợi
    const exclude = encodeURIComponent(queue.map((v) => v.id).join(","));
    const res = await fetch(`${API_URL}/api/videos/${dir > 0 ? "next" : "prev"}/${routeId}?exclude=${exclude}`);
    if (!res.ok) return;
    const video = await res.json();
    if (!video?.id) return;
    const entry = toEntry(video);
    (dir > 0 ? append : prepend)(entry);
    navigate(watchPath(entry));
  };

  const handleNext = () => step(1);
  const handlePrev = () => step(-1);

  useEffect(() => {
    const video = videoRef.current;

    const handleEnterPiP = (event) => {
      setPiP(true);
      const pipWindow = event.pictureInPictureWindow;
      setPipSize({ width: pipWindow.width, height: pipWindow.height });
      pipWindow.addEventListener("resize", () => {
        setPipSize({ width: pipWindow.width, height: pipWindow.height });
      });
    };

    const handleLeavePiP = () => {
      setPiP(false);
      setPipSize(null);
    };

    video.addEventListener("enterpictureinpicture", handleEnterPiP);
    video.addEventListener("leavepictureinpicture", handleLeavePiP);

    return () => {
      video.removeEventListener("enterpictureinpicture", handleEnterPiP);
      video.removeEventListener("leavepictureinpicture", handleLeavePiP);
    };
  }, []);

  const togglePiP = async () => {
    const video = videoRef.current;
    if (document.pictureInPictureElement) {
      await document.exitPictureInPicture();
    } else {
      try {
        await video.requestPictureInPicture();
      } catch (err) {
        console.error(err);
      }
    }
  };
  useEffect(() => {
    const video = videoRef.current;
    if (jumpToTime != null && video) {
      video.currentTime = jumpToTime;
      setCurrentTime(jumpToTime);
      setProgress((jumpToTime / video.duration) * 100);
    }
  }, [jumpToTime]);
  useEffect(() => {
    const video = videoRef.current;
    if (!video) return;

    const updateBuffered = () => {
      const bufferedEnd =
        video.buffered.length > 0
          ? video.buffered.end(video.buffered.length - 1)
          : 0;

      setBufferedTime(bufferedEnd);
    };

    video.addEventListener("progress", updateBuffered);
    video.addEventListener("loadedmetadata", updateBuffered);

    return () => {
      video.removeEventListener("progress", updateBuffered);
      video.removeEventListener("loadedmetadata", updateBuffered);
    };
  }, []);

const saveProgress = (videoid, time) => {
  let data = [];
  try {
    const raw = localStorage.getItem("video-progress");
    const parsed = raw ? JSON.parse(raw) : [];
    if (Array.isArray(parsed)) {
      data = parsed;
    }
  } catch (err) {
    console.warn("Lỗi đọc video-progress từ localStorage:", err);
  }

  const index = data.findIndex(
    item => item.videoid == videoid
  );

  if (index !== -1) {
    data[index].time = time;
  } else {
    data.push({
      videoid,
      time
    });
  }

  try {
    localStorage.setItem(
      "video-progress",
      JSON.stringify(data)
    );
  } catch (err) {
    console.warn("Lỗi lưu video-progress vào localStorage:", err);
  }
};

useEffect(() => {
  // Giữ element lúc effect chạy: khi rời trang bằng Link, lúc cleanup chạy thì ref đã về null
  const videoEl = videoRef.current;
  const saveTime = () => {
    const video = videoRef.current || videoEl;

    if (!video || !id) return;

    saveProgress(id, video.currentTime);
  };

  // localStorage là API đồng bộ: mỗi lần lưu là JSON.parse + JSON.stringify
  // toàn bộ danh sách rồi ghi đĩa, chặn main thread. 100ms/lần gây giật hình.
  const interval = setInterval(() => {
    const video = videoRef.current;
    if (!video || video.paused) return;
    saveTime();
  }, 5000);

  window.addEventListener("beforeunload", saveTime);
  document.addEventListener("visibilitychange", saveTime);

  return () => {
    clearInterval(interval);
    window.removeEventListener("beforeunload", saveTime);
    document.removeEventListener("visibilitychange", saveTime);
    saveTime();
  };
}, [id]);

  useEffect(() => {
    const video = videoRef.current;
    if (!video) return;
    const loadProgress = () => {
      const saved = localStorage.getItem("video-progress");
      if (saved) {
        try {
          const data = JSON.parse(saved);
          if (Array.isArray(data)) {
            const found = data.find(item => item.videoid === id);
            if (found) {
              video.currentTime = found.time;
              setCurrentTime(found.time);
              setProgress((found.time / video.duration) * 100);
            }
          }
        } catch (err) {
          console.warn("Lỗi đọc progress:", err);
        }
      }
    };
    loadProgress();
  }, [id]);
  const handleSkipOpening = () => {
    const video = videoRef.current;
    if (!video || !op) return;
    video.currentTime = op.end + 1;
    setCurrentTime(video.currentTime);
    setProgress((video.currentTime / duration) * 100);
  };
  const getFloatingData = () => {
      const container = containerRef.current;
      if (!container) return null;

      const rect = container.getBoundingClientRect();

      return {
          centerX: rect.left + rect.width / 2,
          centerY: rect.top + rect.height / 2,
          width: rect.width,
          height: rect.height,
      };
  };
  const clampXY = (x, y, width, height) => {
      const padding = 16;

      const minX = padding + width / 2;
      const maxX = window.innerWidth - padding - width / 2;

      const minY = padding + height / 2;
      const maxY = window.innerHeight - padding - height / 2;

      return {
          x: Math.max(minX, Math.min(x, maxX)),
          y: Math.max(minY, Math.min(y, maxY))
      };
  };
const handlePointerDown = (e) => {
  if (!isFloating || mobileMode !== false) return;
  if (e.button !== 0) return;

  // Nếu click vào control thì không drag
  if (e.target.closest("button, input, i, svg, a, [role='button']")) return;

  const data = getFloatingData();
  if (!data) return;

  dragRef.current = {
    dragging: true,
    offsetX: e.clientX - data.centerX,
    offsetY: e.clientY - data.centerY,
    width: data.width,
    height: data.height,
  };

  e.currentTarget.setPointerCapture(e.pointerId);
};
const handlePointerMove = (e) => {
  if (!dragRef.current.dragging) return;

  const {
    offsetX,
    offsetY,
    width,
    height,
  } = dragRef.current;

  const newCenterX = e.clientX - offsetX;
  const newCenterY = e.clientY - offsetY;

  const clamped = clampXY(
    newCenterX,
    newCenterY,
    width,
    height
  );

  setPosition({
    x: clamped.x,
    y: clamped.y,
  });
};
const handlePointerUp = (e) => {
  if (!dragRef.current.dragging) return;
  dragRef.current.dragging = false;

  if (e.currentTarget.hasPointerCapture(e.pointerId)) {
    e.currentTarget.releasePointerCapture(e.pointerId);
  }
};
useEffect(() => {
  if (!isFloating || mobileMode !== false) {
    setPosition(null);
    return;
  }

  const data = getFloatingData();
  if (!data) return;

  // Luôn bắt đầu ở góc phải dưới (clampXY đẩy tâm về sát mép, cách 16px)
  const clamped = clampXY(
    window.innerWidth,
    window.innerHeight,
    data.width,
    data.height
  );

  setPosition({
    x: clamped.x,
    y: clamped.y,
  });
}, [isFloating, mobileMode]);
  return (
    <>
      <div
        ref={containerRef}
        onDoubleClick={toggleFullscreen}
        onPointerDown={handlePointerDown}
        onPointerMove={handlePointerMove}
        onPointerUp={handlePointerUp}
        onPointerCancel={handlePointerUp}
        style={
          isFloating && mobileMode === false && position
            ? {
                left: `${position.x}px`,
                top: `${position.y}px`,
                transform: "translate(-50%, -50%)",
                bottom: "auto",
                right: "auto",
              }
            : {}
        }
        className={`
          bg-black overflow-hidden
          ${isFloating && mobileMode === false
            ? "fixed bottom-4 right-4 z-[9999] w-[480px] max-w-[calc(100vw-32px)] aspect-video rounded-2xl shadow-2xl select-none touch-none cursor-move ring-1 ring-white/15"
            : "relative w-full h-full"
          }
          ${showCursor ? "cursor-default" : "cursor-none"}
        `}
      >
        <video
          ref={videoRef}
          className="w-full h-full object-contain"
          poster={poster}
          autoPlay={autoPlay}
          onTimeUpdate={handleTimeUpdate}
          onLoadedMetadata={(e) => {
            if (e.currentTarget.videoHeight) setNativeHeight(e.currentTarget.videoHeight);
            handleTimeUpdate();
          }}
          onPause={() => {
            setShowControls(true);
            setIsLoading(false);
          }}
          onPlay={() => {
            setShowControls(false);
            setIsLoading(false);
          }}
          onEnded={() => {
            setIsPlaying(false);
            setShowControls(true);
            setIsLoading(false);
          }}
          onWaiting={() => setIsLoading(true)}
          onLoadStart={() => setIsLoading(true)}
          onCanPlay={() => setIsLoading(false)}
          onError={() => {
            setIsLoading(false);
            alert("Không tải được video!");
          }}
          preload="auto"
        />
        {/* preload="none": phần tử này chỉ dùng để phát tiếng khi tab bị ẩn.
            Để "auto" thì trình duyệt tải toàn bộ file video lần thứ hai. */}
        <audio ref={audioRef} src={src} preload="none" style={{ display: "none" }} />

        {currentCues.length > 0 && (
          <div
            className={`pointer-events-none absolute inset-x-0 z-[25] flex flex-col items-center gap-1 px-[6%] text-center transition-[bottom] duration-300 ${
              showControls ? "bottom-14" : "bottom-5"
            }`}
          >
            {currentCues.map((cue, i) => (
              <span
                key={`${cue.start}-${i}`}
                className={`whitespace-pre-line rounded bg-black/75 px-2 py-0.5 leading-snug text-white ${
                  fs ? "text-2xl md:text-3xl" : floating ? "text-xs" : "text-sm md:text-lg"
                }`}
              >
                {cue.text}
              </span>
            ))}
          </div>
        )}

        {isLoading ? null : (
          <div className={`absolute inset-0 z-20 flex items-center justify-center gap-6 ${showControls ? "bg-black/30" : ""}`}>
            <div
              onClick={handleSkipBackward}
              role="button"
              className={`cursor-pointer p-4 transition-opacity duration-300 ${showControls ? "opacity-100" : "opacity-0 pointer-events-none"}`}
            >
              <i className="fa-solid fa-rotate-left text-white text-3xl"></i>
            </div>

            {/* Play/Pause */}
            <div
              onClick={togglePlay}
              role="button"
              className={`cursor-pointer transition-opacity duration-300 ${showControls ? "opacity-100" : "opacity-0 pointer-events-none"
                } rounded-full p-6`}
            >
              {isPlaying ? (
                <i className="fa-solid fa-pause text-white text-5xl drop-shadow-lg"></i>
              ) : (
                <i className="fa-solid fa-play text-white text-5xl drop-shadow-lg"></i>
              )
              }
            </div>

            {/* Skip Forward */}
            <div
              onClick={handleSkipForward}
              role="button"
              className={`cursor-pointer p-4 transition-opacity duration-300 ${showControls ? "opacity-100" : "opacity-0 pointer-events-none"}`}
            >
              <i className="fa-solid fa-rotate-right text-white text-3xl"></i>
            </div>
            {(SkipOP) && (
              <button className={`absolute z-[999] bottom-12 ${(!floating) ? "lg:bottom-18" : "lg:bottom-12"} ${fs ? "lg:bottom-18" : ""} right-1 ${fs ? "w-36" : "w-32"} h-12 z-50 bg-black/50 p-2 rounded cursor-pointer hover:bg-black/70 transition-colors`} onClick={handleSkipOpening}>
                <span className="flex items-center justify-between text-2xl text-center align-center"><i className="fa-solid fa-forward text-white text-xl"></i> Skip OP </span>
              </button>
            )}
          </div>
        )}
        {isLoading && (
          <div className="absolute inset-0 z-10 flex items-center justify-center bg-black/50 text-white text-sm">
            <div className="flex flex-col items-center gap-2 animate-pulse">
              <i className="fa-solid fa-spinner fa-spin text-2xl"></i>
              <span>Đang tải video...</span>
            </div>
          </div>
        )}
        {isLoading ? null : (
          <VideoControls
            fs={fs}
            isPlaying={isPlaying}
            showControls={showControls}
            currentTime={currentTime}
            duration={duration}
            volume={volume}
            isMuted={isMuted}
            playbackRate={playbackRate}
            formatTime={formatTime}
            togglePlay={togglePlay}
            toggleMute={toggleMute}
            toggleFullscreen={toggleFullscreen}
            handleSeekChange={handleSeekChange}
            handleVolumeChange={handleVolumeChange}
            handleRateChange={handleRateChange}
            handleNext={handleNext}
            handlePrev={handlePrev}
            prevDisabled={prevDisabled}
            togglePiP={togglePiP}
            PiP={PiP}
            jumptime={jumpToTime}
            bufferedTime={bufferedTime}
            mobile={mobileMode}
            floating={floating}
            subtitleTracks={subtitleTracks}
            ccLang={activeTrack ? ccLang : null}
            cycleCC={cycleCC}
            hlsActive={hlsActive}
            qualityLevels={qualityLevels}
            selectedQuality={selectedQuality}
            activeHeight={activeHeight || nativeHeight}
            handleQualityChange={handleQualityChange}
          />
        )}
      </div>
    </>
  );
}
