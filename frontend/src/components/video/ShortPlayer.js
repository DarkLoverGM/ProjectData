import React, { useEffect, useRef, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { formatViews } from "./VideoCardLong";
import TagChips from "../tag/TagChips";
import { joinRoom, onRealtime } from "../../utils/realtime";

const API_URL = process.env.REACT_APP_API_URL || "";
// Xem đủ số giây này (hoặc nửa video nếu video ngắn hơn) thì tính 1 lượt xem
const VIEW_AFTER_SECONDS = 3;

/* Nút tròn ở cột hành động bên phải */
function ActionButton({ icon, label, active = false, activeClass = "", onClick, disabled, title }) {
  return (
    <button
      type="button"
      onClick={onClick}
      disabled={disabled}
      title={title}
      className="group flex flex-col items-center gap-1 text-white disabled:opacity-60"
    >
      <span
        className={`flex h-11 w-11 items-center justify-center rounded-full text-lg shadow-lg shadow-black/30 backdrop-blur-sm transition group-hover:scale-105 ${
          active ? activeClass : "bg-white/15 group-hover:bg-white/25"
        }`}
      >
        <i className={icon}></i>
      </span>
      {label !== undefined && <span className="text-[11px] font-semibold drop-shadow">{label}</span>}
    </button>
  );
}

/**
 * Một short trong feed. Chỉ phát khi `active`, các short khác tự dừng.
 * `nearby` = short đang ở gần màn hình, cho phép tải trước video.
 */
export default function ShortPlayer({
  video,
  active,
  nearby,
  muted,
  onToggleMute,
  commentsOpen,
  onToggleComments,
  seekRequest,
}) {
  const navigate = useNavigate();
  const videoRef = useRef(null);
  const progressRef = useRef(null);
  const watchTimeRef = useRef(0);
  const lastTimeRef = useRef(null);
  const viewSentRef = useRef(false);
  const statsLoadedRef = useRef(false);

  const [playing, setPlaying] = useState(false);
  const [buffering, setBuffering] = useState(false);
  const [progress, setProgress] = useState(0);
  const [showDesc, setShowDesc] = useState(false);
  const [views, setViews] = useState(video.stats?.view || 0);
  const [counts, setCounts] = useState({ like: video.stats?.like || 0, dislike: video.stats?.dislike || 0 });
  const [reaction, setReaction] = useState(null);
  const [saved, setSaved] = useState(false);
  const [saving, setSaving] = useState(false);
  const [copied, setCopied] = useState(false);

  const slug = video.info?.slug || "short";

  // Phát / dừng theo short đang active
  useEffect(() => {
    const el = videoRef.current;
    if (!el) return;
    if (active) {
      el.currentTime = 0;
      watchTimeRef.current = 0;
      lastTimeRef.current = null;
      el.play().catch(() => setPlaying(false));
    } else {
      el.pause();
    }
  }, [active]);

  useEffect(() => {
    if (videoRef.current) videoRef.current.muted = muted;
  }, [muted]);

  // Bấm mốc thời gian trong bình luận -> tua short đang active
  useEffect(() => {
    if (!active || !seekRequest || !videoRef.current) return;
    videoRef.current.currentTime = seekRequest.time;
    videoRef.current.play().catch(() => {});
  }, [seekRequest, active]);

  // Lần đầu short được active mới tải like/dislike và trạng thái lưu
  useEffect(() => {
    if (!active || statsLoadedRef.current) return;
    statsLoadedRef.current = true;

    fetch(`${API_URL}/api/videos/viewlike/${slug}/${video.id}/stat`, { credentials: "include" })
      .then((res) => (res.ok ? res.json() : null))
      .then((data) => {
        if (!data) return;
        setCounts({ like: data.like, dislike: data.dislike });
        setReaction(data.userReaction ?? (data.liked ? "like" : data.disliked ? "dislike" : null));
      })
      .catch((err) => console.error("Stats error:", err));

    fetch(`${API_URL}/api/videos/library/${video.id}`, { credentials: "include" })
      .then((res) => (res.ok ? res.json() : { saved: false }))
      .then((data) => setSaved(!!data.saved))
      .catch(() => setSaved(false));
  }, [active, slug, video.id]);

  // Short đang xem: nhận lượt xem / like / dislike mới qua WebSocket (phòng video:<id>)
  useEffect(() => {
    if (!active) return;
    const leave = joinRoom(`video:${video.id}`);
    const off = onRealtime((msg) => {
      if (msg.type !== "video:stats" || String(msg.videoId) !== String(video.id)) return;
      setViews(msg.view);
      setCounts({ like: msg.like, dislike: msg.dislike });
    });
    return () => {
      off();
      leave();
    };
  }, [active, video.id]);

  const sendView = () => {
    viewSentRef.current = true;
    fetch(`${API_URL}/api/videos/viewlike/${slug}/${video.id}/view`, {
      method: "POST",
      credentials: "include",
    })
      .then((res) => (res.ok ? res.json() : null))
      .then((data) => data && setViews(data.view))
      .catch((err) => console.error("View error:", err));
  };

  const handleTimeUpdate = () => {
    const el = videoRef.current;
    if (!el) return;
    if (el.duration) setProgress(el.currentTime / el.duration);

    if (viewSentRef.current) return;
    const current = el.currentTime;
    if (lastTimeRef.current !== null && !el.paused) {
      const delta = current - lastTimeRef.current;
      // Bỏ qua các lần tua (delta lớn hoặc âm)
      if (delta > 0 && delta < 1.5) {
        watchTimeRef.current += delta;
        const need = el.duration ? Math.min(VIEW_AFTER_SECONDS, el.duration / 2) : VIEW_AFTER_SECONDS;
        if (watchTimeRef.current >= need) sendView();
      }
    }
    lastTimeRef.current = current;
  };

  const togglePlay = () => {
    const el = videoRef.current;
    if (!el) return;
    if (el.paused) el.play().catch(() => {});
    else el.pause();
  };

  // Kéo / bấm trên thanh tiến trình để tua
  const seekFromPointer = (e) => {
    const el = videoRef.current;
    const bar = progressRef.current;
    if (!el || !bar || !el.duration) return;
    const rect = bar.getBoundingClientRect();
    const ratio = Math.min(1, Math.max(0, (e.clientX - rect.left) / rect.width));
    el.currentTime = ratio * el.duration;
    lastTimeRef.current = el.currentTime;
    setProgress(ratio);
  };

  const handleReaction = (type) => {
    const isActive = reaction === type;
    const action = isActive ? (type === "like" ? "unlike" : "undislike") : type;
    const prev = { reaction, counts };

    // Cập nhật lạc quan, server trả về sẽ ghi đè lại
    setReaction(isActive ? null : type);
    setCounts((c) => {
      const next = { ...c };
      if (isActive) next[type] = Math.max(0, next[type] - 1);
      else {
        next[type] += 1;
        if (reaction) next[reaction] = Math.max(0, next[reaction] - 1);
      }
      return next;
    });

    fetch(`${API_URL}/api/videos/viewlike/${slug}/${video.id}/${action}`, {
      method: "POST",
      credentials: "include",
    })
      .then((res) => {
        if (res.status === 401 || res.status === 403) {
          setReaction(prev.reaction);
          setCounts(prev.counts);
          navigate("/login");
          return null;
        }
        return res.json();
      })
      .then((data) => {
        if (!data) return;
        setCounts({ like: data.like, dislike: data.dislike });
        if (data.userReaction !== undefined) setReaction(data.userReaction);
      })
      .catch((err) => {
        console.error("Reaction error:", err);
        setReaction(prev.reaction);
        setCounts(prev.counts);
      });
  };

  const handleToggleLibrary = async () => {
    if (saving) return;
    setSaving(true);
    const nextSaved = !saved;
    setSaved(nextSaved);
    try {
      const res = await fetch(
        nextSaved ? `${API_URL}/api/videos/library` : `${API_URL}/api/videos/library/${video.id}`,
        {
          method: nextSaved ? "POST" : "DELETE",
          credentials: "include",
          headers: { "Content-Type": "application/json" },
          body: nextSaved ? JSON.stringify({ videoId: video.id }) : undefined,
        }
      );
      if (res.status === 401 || res.status === 403) {
        setSaved(false);
        navigate("/login");
        return;
      }
      if (!res.ok) throw new Error("Library request failed");
    } catch (err) {
      console.error("Library error:", err);
      setSaved(!nextSaved);
    } finally {
      setSaving(false);
    }
  };

  const handleShare = async () => {
    const url = `${window.location.origin}/shorts/${video.id}`;
    try {
      if (navigator.share) {
        await navigator.share({ title: video.info?.title, url });
        return;
      }
      await navigator.clipboard.writeText(url);
      setCopied(true);
      setTimeout(() => setCopied(false), 1500);
    } catch {
      // Người dùng huỷ chia sẻ -> bỏ qua
    }
  };

  const uploader = video.uploader || {};

  return (
    <div className="flex h-full items-end justify-center gap-3">
      {/* Khung video 9:16 */}
      <div className="relative h-full max-w-full aspect-[9/16] overflow-hidden rounded-2xl bg-black shadow-2xl shadow-black/40 ring-1 ring-white/10">
        <video
          ref={videoRef}
          src={video.media?.src}
          poster={video.media?.thumb}
          preload={nearby ? "auto" : "none"}
          muted={muted}
          loop
          playsInline
          onClick={togglePlay}
          onPlay={() => setPlaying(true)}
          onPause={() => setPlaying(false)}
          onWaiting={() => setBuffering(true)}
          onPlaying={() => setBuffering(false)}
          onTimeUpdate={handleTimeUpdate}
          className="h-full w-full cursor-pointer object-contain"
        />

        {/* Nút play lớn khi đang dừng */}
        {!playing && (
          <div className="pointer-events-none absolute inset-0 flex items-center justify-center">
            <span className="flex h-16 w-16 items-center justify-center rounded-full bg-black/45 text-2xl text-white backdrop-blur-sm">
              <i className="fa-solid fa-play ml-1"></i>
            </span>
          </div>
        )}

        {buffering && playing && (
          <div className="pointer-events-none absolute inset-0 flex items-center justify-center">
            <div className="h-10 w-10 animate-spin rounded-full border-4 border-white/20 border-t-white"></div>
          </div>
        )}

        {/* Thanh trên: nhãn + tắt/bật tiếng */}
        <div className="pointer-events-none absolute inset-x-0 top-0 flex items-center justify-between bg-gradient-to-b from-black/60 to-transparent p-3">
          <span className="inline-flex items-center gap-1 rounded-md bg-black/50 px-2 py-0.5 text-[11px] font-semibold uppercase tracking-wide text-white">
            <i className="fa-solid fa-bolt text-blue-300"></i>Shorts
          </span>
          <button
            type="button"
            onClick={onToggleMute}
            title={muted ? "Bật tiếng (M)" : "Tắt tiếng (M)"}
            className="pointer-events-auto flex h-9 w-9 items-center justify-center rounded-full bg-black/50 text-white transition hover:bg-black/70"
          >
            <i className={`fa-solid ${muted ? "fa-volume-xmark" : "fa-volume-high"}`}></i>
          </button>
        </div>

        {/* Thông tin video phía dưới */}
        <div className="absolute inset-x-0 bottom-0 bg-gradient-to-t from-black/90 via-black/50 to-transparent px-3 pb-4 pt-16 pr-16 sm:pr-3">
          <Link to={`/user/${uploader.user_id}`} className="mb-2 inline-flex items-center gap-2">
            <img
              src={uploader.avatar || "/default-avatar.png"}
              alt={uploader.name}
              onError={(e) => { e.target.src = "/default-avatar.png"; }}
              className="h-8 w-8 rounded-full border border-white/20 object-cover"
            />
            <span className="text-sm font-semibold text-white hover:underline">@{uploader.name}</span>
          </Link>
          <h2 className="line-clamp-2 text-sm font-semibold leading-snug text-white" title={video.info?.title}>
            {video.info?.title}
          </h2>
          <p className="mt-1 text-[11px] text-gray-300">
            <i className="fa-solid fa-eye mr-1 text-[10px]"></i>
            {formatViews(views)} lượt xem
          </p>
          <TagChips tags={video.tags} variant="overlay" className="mt-1 gap-x-2 gap-y-0.5" />
          {video.info?.description && (
            <button
              type="button"
              onClick={() => setShowDesc((s) => !s)}
              className={`mt-1 block text-left text-xs text-gray-300 ${showDesc ? "max-h-32 overflow-y-auto" : "line-clamp-1"}`}
            >
              {video.info.description}
            </button>
          )}
        </div>

        {/* Thanh tiến trình, bấm/kéo để tua */}
        <div
          ref={progressRef}
          onPointerDown={(e) => {
            e.currentTarget.setPointerCapture(e.pointerId);
            seekFromPointer(e);
          }}
          onPointerMove={(e) => e.buttons === 1 && seekFromPointer(e)}
          className="group/progress absolute inset-x-0 bottom-0 h-3 cursor-pointer touch-none"
        >
          <div className="absolute inset-x-0 bottom-0 h-1 bg-white/25 transition-all group-hover/progress:h-1.5">
            <div className="h-full bg-red-500" style={{ width: `${progress * 100}%` }}></div>
          </div>
        </div>

        {/* Mobile: cột hành động nằm đè lên video */}
        <div className="absolute bottom-20 right-2 flex flex-col items-center gap-4 sm:hidden">
          {renderActions()}
        </div>
      </div>

      {/* Desktop: cột hành động nằm cạnh video */}
      <div className="hidden flex-col items-center gap-4 pb-4 sm:flex">
        {renderActions()}
      </div>
    </div>
  );

  function renderActions() {
    return (
      <>
        <ActionButton
          icon="fa-solid fa-thumbs-up"
          label={formatViews(counts.like)}
          active={reaction === "like"}
          activeClass="bg-blue-600 shadow-blue-500/40"
          onClick={() => handleReaction("like")}
          title={reaction === "like" ? "Hủy thích" : "Thích"}
        />
        <ActionButton
          icon="fa-solid fa-thumbs-down"
          label={formatViews(counts.dislike)}
          active={reaction === "dislike"}
          activeClass="bg-rose-600 shadow-rose-500/40"
          onClick={() => handleReaction("dislike")}
          title={reaction === "dislike" ? "Hủy không thích" : "Không thích"}
        />
        <ActionButton
          icon="fa-solid fa-comment-dots"
          label="Bình luận"
          active={commentsOpen}
          activeClass="bg-white/35"
          onClick={onToggleComments}
          title="Bình luận"
        />
        <ActionButton
          icon={`${saved ? "fa-solid" : "fa-regular"} fa-bookmark`}
          label={saved ? "Đã lưu" : "Lưu"}
          active={saved}
          activeClass="bg-amber-500/80 shadow-amber-500/40"
          onClick={handleToggleLibrary}
          disabled={saving}
          title={saved ? "Xoá khỏi thư viện" : "Lưu vào thư viện"}
        />
        <ActionButton
          icon="fa-solid fa-share"
          label={copied ? "Đã copy" : "Chia sẻ"}
          onClick={handleShare}
          title="Chia sẻ"
        />
      </>
    );
  }
}
