import React, { useEffect, useState, useRef } from "react";
import { Link, useParams, useNavigate } from "react-router-dom";
import { AnimatePresence, motion } from "motion/react";
import { fadeDown, springSnappy } from "../utils/motion";
import "../App.css";
import CustomVideoPlayer from "../components/video/CustomVideo";
import CommentSection from "../components/comment/Comment";
import MoreVideoList from "../components/video/MoreVideo";
import TagChips from "../components/tag/TagChips";
import UserAvatar from "../components/user/UserAvatar";
import { formatViews, timeAgo } from "../components/video/VideoCardLong";
import { joinRoom, onRealtime } from "../utils/realtime";
import MembershipButton from "../components/payment/MembershipButton";
import SuperThanksButton from "../components/payment/SuperThanksButton";
import { canEditSubtitles } from "../utils/subtitle";
import { useUiStore } from "../store/useUiStore";

const API_URL = process.env.REACT_APP_API_URL || "";

export default function Video({ user }) {
  const { slug, id } = useParams();
  const addToast = useUiStore((s) => s.addToast);
  const [video, setVideo] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [showDesc, setShowDesc] = useState(true);
  const [sideTab, setSideTab] = useState("comments"); // comments | next
  const [reaction, setReaction] = useState(null);
  const [counts, setCounts] = useState({ like: 0, dislike: 0 });
  const [jumpTime, setJumpTime] = useState(0);
  const videoWrapperRef = useRef(null);
  const [mobileMode] = useState(() => window.innerWidth <= 1024);
  const [floating, setFloating] = useState(false);
  const navigate = useNavigate();
  const [saved, setSaved] = useState(false);
  const [saving, setSaving] = useState(false);
  const [joinSignal, setJoinSignal] = useState(0);
  const [videoData, setVideoData] = useState([]);

  useEffect(() => {
    setJumpTime(0);
    setShowDesc(true);
  }, [id]);

  useEffect(() => {
    setSaved(false);
    fetch(`${API_URL}/api/videos/library/${id}`, {
      method: "GET",
      credentials: "include",
    })
      .then((res) => (res.ok ? res.json() : { saved: false }))
      .then((data) => setSaved(!!data.saved))
      .catch(() => setSaved(false));
  }, [id]);

  const handleToggleLibrary = async () => {
    if (saving) return;
    setSaving(true);
    const nextSaved = !saved;
    setSaved(nextSaved);
    try {
      const res = await fetch(
        nextSaved ? `${API_URL}/api/videos/library` : `${API_URL}/api/videos/library/${id}`,
        {
          method: nextSaved ? "POST" : "DELETE",
          credentials: "include",
          headers: { "Content-Type": "application/json" },
          body: nextSaved ? JSON.stringify({ videoId: id }) : undefined,
        }
      );
      if (res.status === 401 || res.status === 403) {
        setSaved(false);
        navigate("/login");
        return;
      }
      if (!res.ok) throw new Error("Library request failed");
      addToast({
        title: nextSaved ? "Đã lưu vào Thư viện" : "Đã gỡ khỏi Thư viện",
        message: nextSaved ? "Bạn có thể xem lại bất cứ lúc nào trong Thư viện." : "",
        type: "success",
      });
    } catch (err) {
      console.error("Library error:", err);
      setSaved(!nextSaved);
    } finally {
      setSaving(false);
    }
  };

  const handleShare = async () => {
    try {
      await navigator.clipboard.writeText(window.location.href);
      addToast({ title: "Đã sao chép liên kết", message: "Sẵn sàng chia sẻ với bạn bè!", type: "info" });
    } catch {
      addToast({ title: "Không sao chép được liên kết", type: "error" });
    }
  };

  useEffect(() => {
    fetch(`${API_URL}/api/videos/viewlike/${slug}/${id}/stat`, {
      method: "GET",
      credentials: "include",
    })
      .then((res) => res.json())
      .then((data) => {
        setCounts({ like: data.like, dislike: data.dislike });
        if (data.userReaction !== undefined) {
          setReaction(data.userReaction);
        } else if (data.liked) {
          setReaction("like");
        } else if (data.disliked) {
          setReaction("dislike");
        } else {
          setReaction(null);
        }
      })
      .catch((err) => console.error("Stats error:", err));
  }, [slug, id]);

  const handleReaction = (reactionType) => {
    const isCurrentlyActive = reaction === reactionType;
    const actionUrl = isCurrentlyActive
      ? reactionType === "like"
        ? "unlike"
        : "undislike"
      : reactionType;

    const nextReaction = isCurrentlyActive ? null : reactionType;
    setReaction(nextReaction);

    fetch(`${API_URL}/api/videos/viewlike/${slug}/${id}/${actionUrl}`, {
      method: "POST",
      credentials: "include",
    })
      .then((res) => res.json())
      .then((data) => {
        setCounts({ like: data.like, dislike: data.dislike });
        if (data.userReaction !== undefined) {
          setReaction(data.userReaction);
        }
      })
      .catch((err) => console.error("Reaction error:", err));
  };

  useEffect(() => {
    setLoading(true);
    fetch(`${API_URL}/api/videos/watch/${slug}/${id}`, {
      method: "GET",
      credentials: "include",
    })
      .then((res) => {
        if (!res.ok) throw new Error("Video không tồn tại");
        return res.json();
      })
      .then((data) => {
        setVideo(data);
        setError(null);
      })
      .catch((err) => {
        setError(err.message);
        setVideo(null);
      })
      .finally(() => setLoading(false));
  }, [slug, id]);

  // Nếu video mới đăng xong và HLS ABR đang chạy nền ở media-service,
  // tự kiểm tra lại mỗi 5s (tối đa 12 lần) để tự bật nút chuyển chất lượng không cần F5!
  const currentVideoId = video?.video?.id;
  const currentHasHls = Boolean(video?.video?.media?.hlsUrl);
  const currentUploadedAt = video?.video?.info?.uploadedAt;
  const currentLocked = Boolean(video?.locked);

  useEffect(() => {
    if (!currentVideoId || currentLocked || currentHasHls) return;
    const uploadedMs = new Date(currentUploadedAt || 0).getTime();
    const isRecent = uploadedMs > 0 && Date.now() - uploadedMs < 15 * 60 * 1000;
    if (!isRecent) return;

    let attempts = 0;
    const timer = setInterval(() => {
      attempts += 1;
      if (attempts > 12) {
        clearInterval(timer);
        return;
      }
      fetch(`${API_URL}/api/videos/watch/${slug}/${id}`, { credentials: "include" })
        .then((res) => (res.ok ? res.json() : null))
        .then((fresh) => {
          if (fresh?.video?.media?.hlsUrl) {
            setVideo(fresh);
            clearInterval(timer);
          }
        })
        .catch(() => {});
    }, 5000);

    return () => clearInterval(timer);
  }, [currentVideoId, currentHasHls, currentUploadedAt, currentLocked, slug, id]);

  useEffect(() => {
    fetch(`${API_URL}/api/videos/more`)
      .then((res) => res.json())
      .then((data) => {
        setVideoData(data.videos?.Main || []);
      })
      .catch((err) => console.error("Lỗi khi fetch video:", err));
  }, []);

  useEffect(() => {
    if (!video) return;
    const el = videoWrapperRef.current;
    if (!el) return;

    const observer = new IntersectionObserver(
      ([entry]) => {
        setFloating(!entry.isIntersecting);
      },
      { threshold: 0 }
    );

    observer.observe(el);
    return () => observer.disconnect();
  }, [video]);

  useEffect(() => {
    if (!id) return;
    const leave = joinRoom(`video:${id}`);
    const off = onRealtime((msg) => {
      if (msg.type !== "video:stats" || String(msg.videoId) !== String(id)) return;
      setCounts({ like: msg.like, dislike: msg.dislike });
      setVideo((prev) =>
        prev?.video && String(prev.video.id) === String(id)
          ? { ...prev, video: { ...prev.video, stats: { ...prev.video.stats, view: msg.view } } }
          : prev
      );
    });
    return () => {
      off();
      leave();
    };
  }, [id]);

  if (loading) {
    return (
      <div className="space-y-6">
        <div className="h-6 w-56 animate-pulse rounded-full bg-surface-container-high" />
        <div className="grid grid-cols-1 gap-6 xl:grid-cols-12">
          <div className="space-y-5 xl:col-span-8">
            <div className="aspect-video w-full animate-pulse rounded-3xl bg-surface-container-low" />
            <div className="h-44 animate-pulse rounded-3xl bg-surface-container-low" />
          </div>
          <div className="h-[540px] animate-pulse rounded-3xl bg-surface-container-low xl:col-span-4" />
        </div>
      </div>
    );
  }

  if (error) {
    return (
      <div className="mt-10 rounded-3xl border border-tertiary-container/35 bg-tertiary-container/10 p-8 text-center">
        <span className="material-symbols-outlined mb-2 text-4xl text-tertiary-container">error</span>
        <p className="text-base font-bold text-on-surface">Lỗi: {error || "Không tìm thấy video"}</p>
        <Link
          to="/main"
          className="mt-4 inline-flex items-center gap-2 rounded-full bg-primary-container px-5 py-2 text-xs font-bold text-on-primary-container"
        >
          Quay lại Khám phá
        </Link>
      </div>
    );
  }

  const v = video?.video;
  const firstTag = v?.tags?.[0]?.name;

  return (
    <div className="space-y-8">
      {video && v && (
        <>
          {/* Breadcrumb & Live Telemetry Strip */}
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-2 font-mono text-xs uppercase tracking-wider">
              <Link
                to="/main"
                className="inline-flex items-center gap-1.5 font-semibold text-secondary transition hover:brightness-125"
              >
                <span className="material-symbols-outlined text-[16px]">arrow_back</span>
                Khám phá
              </Link>
              <span className="text-outline">/</span>
              <span className="truncate text-on-surface-variant">
                {firstTag ? firstTag : "VORTEX THEATER"}
              </span>
            </div>

            <div className="flex flex-wrap items-center gap-2">
              {v.media?.hlsUrl && (
                <span className="inline-flex items-center gap-1.5 rounded-full border border-secondary/35 bg-secondary/10 px-3 py-1 font-mono text-[11px] font-bold text-secondary">
                  <span className="h-1.5 w-1.5 rounded-full bg-secondary" />
                  HLS ABR{v.media.hlsQualities?.length ? ` · ${v.media.hlsQualities.join("/")}` : ""}
                </span>
              )}
              <div className="inline-flex items-center gap-2 rounded-full border border-tertiary-container/30 bg-tertiary-container/10 px-3 py-1 font-mono text-xs font-semibold text-tertiary">
                <span className="material-symbols-outlined text-[15px] text-tertiary-container">visibility</span>
                <span>{Number(v.stats?.view || 0).toLocaleString("vi-VN")} lượt xem</span>
              </div>
            </div>
          </div>

          {/* 12-Col Theater Grid */}
          <div className="grid grid-cols-1 gap-6 xl:grid-cols-12">
            {/* LEFT 8 COLS: Player with Ambilight + Metadata Glass Card */}
            <div className="space-y-6 xl:col-span-8">
              {/* Ambilight Wrapper */}
              <div className="relative">
                <div className="pointer-events-none absolute -inset-1.5 rounded-[28px] bg-gradient-to-r from-primary-container/25 via-secondary/20 to-tertiary-container/20 opacity-75 blur-2xl" />
                <div className="relative overflow-hidden rounded-3xl border border-outline-variant/25 bg-black shadow-2xl shadow-black/50">
                  <div ref={videoWrapperRef} className="aspect-video w-full">
                    {video.locked ? (
                      <div className="relative flex h-full w-full items-center justify-center overflow-hidden">
                        {v.media?.thumb && (
                          <img
                            src={v.media.thumb}
                            alt=""
                            className="absolute inset-0 h-full w-full scale-110 object-cover opacity-40 blur-md"
                          />
                        )}
                        <div className="relative mx-4 max-w-sm rounded-3xl border border-amber-400/35 bg-black/70 p-6 text-center text-white backdrop-blur-xl">
                          <i className="fa-solid fa-crown mb-3 text-3xl text-amber-400" />
                          <p className="text-base font-bold">Video dành riêng cho hội viên</p>
                          <p className="mt-1.5 text-xs leading-relaxed text-white/75">
                            Tham gia hội viên kênh {v.uploader?.name} để mở khóa video này và nhận huy hiệu khi bình luận.
                          </p>
                          <button
                            type="button"
                            onClick={() => (user ? setJoinSignal((n) => n + 1) : navigate("/login"))}
                            className="mt-4 rounded-full bg-gradient-to-r from-amber-500 to-orange-500 px-6 py-2.5 text-sm font-bold text-white shadow-lg shadow-amber-500/30 transition hover:brightness-110"
                          >
                            {user ? "Tham gia để xem" : "Đăng nhập để tham gia"}
                          </button>
                        </div>
                      </div>
                    ) : (
                      <CustomVideoPlayer
                        key={v.id}
                        id={v.id}
                        src={v.media.src}
                        hlsUrl={v.media.hlsUrl}
                        title={v.info.title}
                        slug={v.info.slug}
                        poster={v.media.thumb}
                        autoPlay={false}
                        jumpToTime={jumpTime}
                        floating={floating}
                        mobileMode={mobileMode}
                        speciallist={v.info.speciallist}
                      />
                    )}
                  </div>
                </div>
              </div>

              {/* Glass Metadata & Actions Panel */}
              <section className="rounded-3xl border border-outline-variant/20 bg-surface-container-low/80 p-5 shadow-xl backdrop-blur-xl sm:p-6">
                <div className="flex flex-wrap items-start gap-2">
                  {(v.visibility === "unlisted" || v.visibility === "private") && (
                    <span className="inline-flex items-center gap-1 rounded-full border border-outline-variant/30 bg-surface-container-high px-2.5 py-0.5 font-mono text-[11px] font-semibold text-on-surface-variant">
                      <i className={`fa-solid ${v.visibility === "private" ? "fa-lock" : "fa-link"} text-[10px]`} />
                      {v.visibility === "private" ? "Riêng tư" : "Không công khai"}
                    </span>
                  )}
                  {v.membersOnly && (
                    <span className="inline-flex items-center gap-1 rounded-full border border-amber-400/40 bg-amber-500/15 px-2.5 py-0.5 text-[11px] font-bold text-amber-300">
                      <i className="fa-solid fa-crown text-[10px]" />
                      Hội viên VIP
                    </span>
                  )}
                </div>

                <h1 className="mt-1 text-xl font-extrabold leading-tight tracking-tight text-on-surface sm:text-2xl lg:text-3xl">
                  {v.info.title}
                </h1>

                {/* Creator & Actions Bar */}
                <div className="mt-5 flex flex-wrap items-center justify-between gap-4 border-b border-outline-variant/20 pb-5">
                  <div className="flex flex-wrap items-center gap-3">
                    <Link
                      to={`/user/${v.uploader.user_id}`}
                      className="group flex items-center gap-3 rounded-full pr-2 transition"
                    >
                      <div className="rounded-full ring-2 ring-primary/45 transition group-hover:ring-secondary">
                        <UserAvatar src={v.uploader?.avatar} name={v.uploader?.name} size="h-11 w-11" />
                      </div>
                      <div>
                        <p className="inline-flex items-center gap-1 text-sm font-bold text-on-surface group-hover:text-primary">
                          <span>{v.uploader.name}</span>
                          <span className="material-symbols-outlined filled text-[16px] text-secondary">
                            verified
                          </span>
                        </p>
                        <p className="font-mono text-[11px] text-outline">Nhà sáng tạo VORTEX</p>
                      </div>
                    </Link>

                    <MembershipButton channelId={v.uploader.user_id} user={user} openSignal={joinSignal} />
                  </div>

                  {/* Pill Action Controls */}
                  <div className="flex flex-wrap items-center gap-2">
                    {/* Like / Dislike pill */}
                    <div className="inline-flex items-center rounded-full border border-outline-variant/30 bg-surface-container-high/80 p-1">
                      <button
                        type="button"
                        onClick={() => handleReaction("like")}
                        title={reaction === "like" ? "Hủy thích" : "Thích"}
                        className={`flex items-center gap-1.5 rounded-full px-3.5 py-1.5 text-xs font-bold transition ${
                          reaction === "like"
                            ? "bg-primary-container text-on-primary-container shadow-md shadow-primary-container/30"
                            : "text-on-surface-variant hover:bg-surface-container-highest hover:text-on-surface"
                        }`}
                      >
                        <span className={`material-symbols-outlined text-[17px] ${reaction === "like" ? "filled" : ""}`}>
                          favorite
                        </span>
                        <span className="font-mono">{formatViews(counts.like)}</span>
                      </button>

                      <div className="mx-0.5 h-4 w-px bg-outline-variant/35" />

                      <button
                        type="button"
                        onClick={() => handleReaction("dislike")}
                        title={reaction === "dislike" ? "Hủy không thích" : "Không thích"}
                        className={`flex items-center gap-1.5 rounded-full px-3 py-1.5 text-xs font-bold transition ${
                          reaction === "dislike"
                            ? "bg-tertiary-container text-white shadow-md shadow-tertiary-container/30"
                            : "text-on-surface-variant hover:bg-surface-container-highest hover:text-on-surface"
                        }`}
                      >
                        <span className="material-symbols-outlined text-[16px]">thumb_down</span>
                        <span className="font-mono">{formatViews(counts.dislike)}</span>
                      </button>
                    </div>

                    {/* Save to Library */}
                    <button
                      type="button"
                      onClick={handleToggleLibrary}
                      disabled={saving}
                      className={`inline-flex items-center gap-1.5 rounded-full border px-4 py-2 text-xs font-bold transition disabled:opacity-60 ${
                        saved
                          ? "border-secondary/50 bg-secondary/15 text-secondary"
                          : "border-outline-variant/30 bg-surface-container-high/80 text-on-surface-variant hover:border-outline-variant/60 hover:text-on-surface"
                      }`}
                    >
                      <span className={`material-symbols-outlined text-[17px] ${saved ? "filled" : ""}`}>
                        bookmark
                      </span>
                      <span>{saved ? "Đã lưu trữ" : "Lưu trữ"}</span>
                    </button>

                    {/* Share */}
                    <button
                      type="button"
                      onClick={handleShare}
                      className="inline-flex items-center gap-1.5 rounded-full border border-outline-variant/30 bg-surface-container-high/80 px-4 py-2 text-xs font-bold text-on-surface-variant transition hover:border-outline-variant/60 hover:text-on-surface"
                    >
                      <span className="material-symbols-outlined text-[17px]">share</span>
                      <span>Chia sẻ</span>
                    </button>

                    <SuperThanksButton videoId={v.id} user={user} uploaderId={v.uploader?.user_id} />

                    {canEditSubtitles(user, v.uploader?.user_id) && (
                      <Link
                        to={`/subtitles/${v.id}`}
                        className="inline-flex items-center gap-1.5 rounded-full border border-outline-variant/30 bg-surface-container-high/80 px-3.5 py-2 text-xs font-bold text-on-surface-variant transition hover:border-primary/50 hover:text-primary"
                      >
                        <span className="material-symbols-outlined text-[17px]">closed_caption</span>
                        <span>Phụ đề</span>
                      </Link>
                    )}
                  </div>
                </div>

                {/* Synopsis & Metadata Glass Box */}
                <div className="mt-5 rounded-2xl border border-outline-variant/20 bg-surface-container/70 p-4">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="flex flex-wrap items-center gap-2 font-mono text-xs text-outline">
                      <span>Đăng tải: {timeAgo(v.info.uploadedAt) || new Date(v.info.uploadedAt).toLocaleDateString("vi-VN")}</span>
                      <span>•</span>
                      <span className="font-semibold text-secondary">
                        {Number(v.stats?.view || 0).toLocaleString("vi-VN")} lượt xem
                      </span>
                    </div>
                    <button
                      type="button"
                      onClick={() => setShowDesc((s) => !s)}
                      className="inline-flex items-center gap-1 font-mono text-[11px] font-semibold text-primary hover:underline"
                    >
                      <span>{showDesc ? "Thu gọn" : "Xem mô tả"}</span>
                      <span className={`material-symbols-outlined text-[16px] transition-transform ${showDesc ? "rotate-180" : ""}`}>
                        expand_more
                      </span>
                    </button>
                  </div>

                  <TagChips tags={v.tags} className="mt-3" />

                  <AnimatePresence initial={false}>
                    {showDesc && (
                      <motion.div
                        {...fadeDown}
                        exit={{ opacity: 0, y: -6 }}
                        className="mt-3 text-sm leading-relaxed text-on-surface-variant"
                      >
                        <p className="whitespace-pre-line break-words">
                          {v.info.description || video.description || "Không có mô tả cho video này."}
                        </p>
                      </motion.div>
                    )}
                  </AnimatePresence>
                </div>
              </section>
            </div>

            {/* RIGHT 4 COLS: Dual Tab Switcher (Bình luận Trực tiếp ↔ Dòng tiếp nối) */}
            <aside className="flex flex-col gap-4 xl:col-span-4">
              {/* Dual Tab Switcher */}
              <div className="grid grid-cols-2 gap-1.5 rounded-2xl border border-outline-variant/25 bg-surface-container-low/90 p-1.5 backdrop-blur-xl">
                <button
                  type="button"
                  onClick={() => setSideTab("comments")}
                  className={`relative flex items-center justify-center gap-1.5 rounded-xl px-3 py-2.5 text-xs font-bold transition ${
                    sideTab === "comments"
                      ? "text-on-primary-container"
                      : "text-on-surface-variant hover:text-on-surface"
                  }`}
                >
                  {sideTab === "comments" && (
                    <motion.span
                      layoutId="watch-side-tab"
                      transition={springSnappy}
                      className="absolute inset-0 -z-0 rounded-xl bg-primary-container shadow-md shadow-primary-container/25"
                    />
                  )}
                  <span className="material-symbols-outlined relative z-10 text-[17px]">forum</span>
                  <span className="relative z-10">Bình luận Trực tiếp</span>
                </button>

                <button
                  type="button"
                  onClick={() => setSideTab("next")}
                  className={`relative flex items-center justify-center gap-1.5 rounded-xl px-3 py-2.5 text-xs font-bold transition ${
                    sideTab === "next"
                      ? "text-on-primary-container"
                      : "text-on-surface-variant hover:text-on-surface"
                  }`}
                >
                  {sideTab === "next" && (
                    <motion.span
                      layoutId="watch-side-tab"
                      transition={springSnappy}
                      className="absolute inset-0 -z-0 rounded-xl bg-primary-container shadow-md shadow-primary-container/25"
                    />
                  )}
                  <span className="material-symbols-outlined relative z-10 text-[17px]">queue_play_next</span>
                  <span className="relative z-10">Dòng tiếp nối</span>
                </button>
              </div>

              {/* Active Panel */}
              <div className="overflow-hidden rounded-3xl border border-outline-variant/25 bg-surface-container-low/85 shadow-xl backdrop-blur-xl">
                <div className="flex items-center justify-between border-b border-outline-variant/20 px-4 py-3">
                  <div className="flex items-center gap-2">
                    <span className="h-2 w-2 rounded-full bg-secondary shadow-[0_0_8px_rgba(76,215,246,0.8)]" />
                    <span className="font-mono text-xs font-semibold text-on-surface">
                      {sideTab === "comments" ? "Vortex Canvas Feed" : "Next Flow Recommendations"}
                    </span>
                  </div>
                  <span className="font-mono text-[10px] uppercase text-outline">Realtime</span>
                </div>

                {sideTab === "comments" ? (
                  <div className="p-2">
                    <CommentSection onClickTime={(time) => setJumpTime(time)} />
                  </div>
                ) : (
                  <div className="max-h-[680px] overflow-y-auto p-3">
                    <MoreVideoList videos={videoData} randomize={true} step={6} compact />
                  </div>
                )}
              </div>
            </aside>
          </div>

          {/* Below-the-fold Up Next Grid (shown when right panel is on Comments) */}
          {sideTab === "comments" && videoData.length > 0 && (
            <section className="space-y-4 pt-2">
              <div className="flex items-end justify-between gap-3">
                <div>
                  <p className="font-mono text-[11px] font-bold uppercase tracking-[0.2em] text-secondary">
                    Next Flow
                  </p>
                  <h2 className="text-xl font-extrabold text-on-surface sm:text-2xl">
                    Dòng Video Tiếp Nối
                  </h2>
                </div>
              </div>
              <MoreVideoList videos={videoData} randomize={true} step={6} />
            </section>
          )}
        </>
      )}
    </div>
  );
}
