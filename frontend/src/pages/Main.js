import React, { useEffect, useMemo, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { AnimatePresence, motion } from "motion/react";
import { useDispatch, useSelector } from "react-redux";
import { showSuccess, clearSuccess } from "../store/notificationSlice";
import VideoCardLong, { formatViews, timeAgo } from "../components/video/VideoCardLong";
import VideoCard from "../components/video/VideoCard";
import LiveCard from "../components/live/LiveCard";
import Modal from "../components/ui/Modal";
import UserAvatar from "../components/user/UserAvatar";
import { PopularTags } from "../components/tag/TagChips";
import { useVideosAllQuery, useLiveStreamsQuery } from "../hooks/queries/usePlatformQueries";
import { useUiStore } from "../store/useUiStore";
import { useAuthStore } from "../store/useAuthStore";
import { listItem, springSnappy, swap } from "../utils/motion";

const LOAD_BATCH = 9;
const LOAD_DELAY = 300;

const HOME_TABS = [
  { id: "all", label: "Tất cả vũ trụ", icon: "auto_awesome" },
  { id: "newest", label: "Mới phát hành", icon: "schedule" },
  { id: "popular", label: "Thịnh hành", icon: "local_fire_department" },
];

function Main() {
  const dispatch = useDispatch();
  const user = useAuthStore((s) => s.user);
  const homeTab = useUiStore((s) => s.homeTab);
  const setHomeTab = useUiStore((s) => s.setHomeTab);
  const viewMode = useUiStore((s) => s.viewMode);
  const setViewMode = useUiStore((s) => s.setViewMode);
  const { success } = useSelector((state) => state.notifications);

  // TanStack Query: cached video catalog + active live streams
  const { data: videoResp, isLoading: videosLoading } = useVideosAllQuery();
  const { data: liveResp } = useLiveStreamsQuery();

  const [visibleCount, setVisibleCount] = useState(9);
  const sentinelRef = useRef(null);

  const mainVideos = useMemo(() => {
    const list = Array.isArray(videoResp?.videos?.Main) ? [...videoResp.videos.Main] : [];
    const uploadedAt = (v) => new Date(v?.info?.uploadedAt || 0).getTime() || 0;
    if (homeTab === "newest") {
      return list.sort((a, b) => uploadedAt(b) - uploadedAt(a));
    }
    if (homeTab === "popular") {
      return list.sort((a, b) => (Number(b?.stats?.view) || 0) - (Number(a?.stats?.view) || 0));
    }
    return list.sort((a, b) => {
      const scoreA = uploadedAt(a) / 1e10 + (Number(a?.stats?.view) || 0) * 0.002;
      const scoreB = uploadedAt(b) / 1e10 + (Number(b?.stats?.view) || 0) * 0.002;
      return scoreB - scoreA;
    });
  }, [videoResp, homeTab]);

  const shorts = useMemo(
    () => (Array.isArray(videoResp?.videos?.Short) ? videoResp.videos.Short : []),
    [videoResp]
  );

  const liveNow = useMemo(() => (Array.isArray(liveResp?.live) ? liveResp.live : []), [liveResp]);

  // Hero video: prioritize top featured video (or top live stream)
  const heroVideo = mainVideos[0] || null;
  const heroLive = !heroVideo && liveNow[0] ? liveNow[0] : null;
  const spotlightVideo = mainVideos[1] || mainVideos[0] || null;

  // Derive Creator Spotlight dynamically from top-performing uploader in catalog
  const topCreator = useMemo(() => {
    const map = new Map();
    for (const v of [...mainVideos, ...shorts]) {
      const uid = v.uploader?.user_id;
      if (!uid) continue;
      const cur = map.get(uid) || {
        id: uid,
        name: v.uploader?.name || "Vortex Creator",
        avatar: v.uploader?.avatar,
        views: 0,
        count: 0,
        latestTitle: v.info?.title || "",
      };
      cur.views += Number(v.stats?.view) || 0;
      cur.count += 1;
      if (!cur.avatar && v.uploader?.avatar) cur.avatar = v.uploader.avatar;
      map.set(uid, cur);
    }
    const sorted = [...map.values()].sort((a, b) => b.views - a.views);
    return sorted[0] || null;
  }, [mainVideos, shorts]);

  const gridVideos = useMemo(() => {
    // Include all mainVideos cleanly; skip hero if there are many videos so grid stays fresh
    if (mainVideos.length > 4) {
      return mainVideos.slice(1);
    }
    return mainVideos;
  }, [mainVideos]);

  const displayed = useMemo(() => gridVideos.slice(0, visibleCount), [gridVideos, visibleCount]);
  const hasMore = visibleCount < gridVideos.length;

  useEffect(() => {
    setVisibleCount(9);
  }, [homeTab]);

  useEffect(() => {
    const el = sentinelRef.current;
    if (!el || !hasMore) return;
    let timer;
    const observer = new IntersectionObserver(
      ([entry]) => {
        if (!entry.isIntersecting) return;
        observer.disconnect();
        timer = setTimeout(() => {
          setVisibleCount((c) => c + LOAD_BATCH);
        }, LOAD_DELAY);
      },
      { rootMargin: "0px 0px 360px 0px" }
    );
    observer.observe(el);
    return () => {
      observer.disconnect();
      clearTimeout(timer);
    };
  }, [hasMore, visibleCount]);

  useEffect(() => {
    const today = new Date().toISOString().split("T")[0];
    const lastShown = localStorage.getItem("notificationDate");
    if (lastShown !== today) {
      dispatch(showSuccess());
      document.body.style.overflow = "hidden";
      localStorage.setItem("notificationDate", today);
    }
  }, [dispatch]);

  const splitTitle = (raw = "") => {
    const words = raw.trim().split(/\s+/);
    if (words.length <= 2) return [raw, ""];
    const mid = Math.ceil(words.length / 2);
    return [words.slice(0, mid).join(" "), words.slice(mid).join(" ")];
  };

  const [heroPart1, heroPart2] = splitTitle(
    heroVideo?.info?.title || heroLive?.title || "KỶ NGUYÊN THỰC TẠI MỚI"
  );

  return (
    <>
      {videosLoading ? (
        <div className="space-y-8">
          <div className="h-[340px] animate-pulse rounded-3xl border border-outline-variant/20 bg-surface-container-low/70 sm:h-[420px]" />
          <div className="grid gap-5 md:grid-cols-2 lg:grid-cols-3">
            {Array.from({ length: 6 }).map((_, i) => (
              <div key={i} className="aspect-video animate-pulse rounded-3xl bg-surface-container-low/70" />
            ))}
          </div>
        </div>
      ) : (
        <div className="space-y-10">
          {/* 1. 21:9 ULTRA-WIDE CINEMATIC HERO SHOWCASE */}
          <motion.section
            initial={{ opacity: 0, y: 14 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.4 }}
            className="group relative min-h-[340px] overflow-hidden rounded-3xl border border-outline-variant/25 bg-surface-container-lowest shadow-2xl shadow-black/40 sm:min-h-[420px] lg:aspect-[21/9]"
          >
            {/* Backdrop image */}
            <img
              src={heroVideo?.media?.thumb || heroLive?.thumbnail || "/banner14banner14.jpg"}
              alt={heroVideo?.info?.title || "Vortex Showcase"}
              onError={(e) => {
                e.target.src = "/banner14banner14.jpg";
              }}
              className="absolute inset-0 h-full w-full object-cover opacity-75 transition-transform duration-700 group-hover:scale-105"
            />
            <div className="absolute inset-0 bg-gradient-to-r from-[#0d0e13] via-[#0d0e13]/75 to-transparent" />
            <div className="absolute inset-0 bg-gradient-to-t from-[#0d0e13] via-transparent to-[#0d0e13]/30" />

            <div className="relative z-10 flex h-full max-w-2xl flex-col justify-end p-6 sm:p-10 lg:p-12">
              <div className="mb-3 flex flex-wrap items-center gap-2.5">
                <span className="inline-flex items-center gap-1.5 rounded-full bg-primary-container px-3 py-1 font-mono text-[11px] font-bold uppercase tracking-wider text-on-primary-container shadow-lg shadow-primary-container/30">
                  {liveNow.length > 0 ? "SIÊU PHẨM · LIVE SÔI ĐỘNG" : "SIÊU PHẨM TUẦN NÀY"}
                </span>
                <span className="font-mono text-xs text-white/75">
                  {heroVideo
                    ? `${formatViews(heroVideo.stats?.view)} lượt xem • ${timeAgo(heroVideo.info?.uploadedAt) || "Mới đăng"}`
                    : `${liveNow.length} phiên LIVE • Microservices 4K`}
                </span>
              </div>

              <h1 className="text-3xl font-extrabold leading-[1.08] tracking-tight text-white sm:text-4xl lg:text-5xl">
                {heroPart1}{" "}
                {heroPart2 && <span className="vortex-gradient-text">{heroPart2}</span>}
              </h1>

              <p className="mt-3 line-clamp-2 max-w-xl text-sm leading-relaxed text-white/80 sm:text-base">
                {heroVideo?.info?.description ||
                  "Trải nghiệm xem video không quảng cáo, phát trực tiếp Web-OBS đa cảnh độ trễ thấp và nén video FFmpeg tự động trên nền tảng VORTEX."}
              </p>

              <div className="mt-6 flex flex-wrap items-center gap-3">
                <Link
                  to={
                    heroVideo
                      ? `/watch/${heroVideo.info?.slug}/${heroVideo.id}`
                      : heroLive
                      ? `/live/${heroLive.id}`
                      : "/live"
                  }
                  className="inline-flex items-center gap-2 rounded-full bg-primary-container px-6 py-3 text-sm font-bold text-on-primary-container shadow-xl shadow-primary-container/30 transition hover:scale-[1.02] hover:brightness-110"
                >
                  <span className="material-symbols-outlined filled text-[20px]">play_arrow</span>
                  <span>Xem ngay</span>
                </Link>

                <Link
                  to={user ? "/live/studio" : "/live"}
                  className="inline-flex items-center gap-2 rounded-full border border-white/20 bg-white/10 px-5 py-3 text-sm font-semibold text-white backdrop-blur-xl transition hover:border-secondary/60 hover:bg-white/15"
                >
                  <span className="h-2 w-2 animate-pulse rounded-full bg-tertiary-container" />
                  <span>{liveNow.length > 0 ? `Xem ${liveNow.length} kênh LIVE` : "Mở Live Studio (OBS)"}</span>
                </Link>
              </div>
            </div>
          </motion.section>

          {/* 2. FLUID FILTER CHIPS + VIEW TOGGLE */}
          <div className="space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div className="no-scrollbar flex items-center gap-2 overflow-x-auto pb-1">
                {HOME_TABS.map((tab) => {
                  const active = homeTab === tab.id;
                  return (
                    <button
                      key={tab.id}
                      type="button"
                      onClick={() => setHomeTab(tab.id)}
                      className={`relative flex shrink-0 items-center gap-2 rounded-full px-4 py-2 text-xs font-semibold transition sm:text-sm ${
                        active
                          ? "text-on-primary-container"
                          : "border border-outline-variant/25 bg-surface-container-low/80 text-on-surface-variant hover:border-outline-variant/50 hover:text-on-surface"
                      }`}
                    >
                      {active && (
                        <motion.span
                          layoutId="vortex-home-tab"
                          transition={springSnappy}
                          className="absolute inset-0 -z-0 rounded-full bg-primary-container shadow-lg shadow-primary-container/25"
                        />
                      )}
                      <span className="material-symbols-outlined relative z-10 text-[18px]">{tab.icon}</span>
                      <span className="relative z-10">{tab.label}</span>
                    </button>
                  );
                })}

                <Link
                  to="/live"
                  className="flex shrink-0 items-center gap-2 rounded-full border border-tertiary-container/35 bg-tertiary-container/10 px-4 py-2 text-xs font-semibold text-tertiary transition hover:bg-tertiary-container hover:text-white sm:text-sm"
                >
                  <span className="live-dot h-2 w-2 rounded-full bg-tertiary-container" />
                  <span>Trực tiếp</span>
                  {liveNow.length > 0 && (
                    <span className="rounded-full bg-tertiary-container px-1.5 py-0.5 font-mono text-[10px] font-bold text-white">
                      {liveNow.length}
                    </span>
                  )}
                </Link>

                <Link
                  to="/shorts"
                  className="flex shrink-0 items-center gap-1.5 rounded-full border border-outline-variant/25 bg-surface-container-low/80 px-4 py-2 text-xs font-semibold text-on-surface-variant transition hover:border-primary/40 hover:text-primary sm:text-sm"
                >
                  <span className="material-symbols-outlined text-[18px] text-secondary">bolt</span>
                  <span>V-Shorts</span>
                </Link>
              </div>

              <div className="flex items-center gap-2">
                <span className="hidden font-mono text-[11px] uppercase tracking-wider text-outline sm:inline">
                  {mainVideos.length} video · {shorts.length} shorts
                </span>
                <div className="flex items-center rounded-full border border-outline-variant/25 bg-surface-container-low p-1">
                  <button
                    type="button"
                    onClick={() => setViewMode("grid")}
                    title="Chế độ lưới"
                    className={`flex h-7 w-7 items-center justify-center rounded-full transition ${
                      viewMode === "grid"
                        ? "bg-primary-container text-on-primary-container"
                        : "text-on-surface-variant hover:text-on-surface"
                    }`}
                  >
                    <span className="material-symbols-outlined text-[16px]">grid_view</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => setViewMode("list")}
                    title="Chế độ danh sách"
                    className={`flex h-7 w-7 items-center justify-center rounded-full transition ${
                      viewMode === "list"
                        ? "bg-primary-container text-on-primary-container"
                        : "text-on-surface-variant hover:text-on-surface"
                    }`}
                  >
                    <span className="material-symbols-outlined text-[16px]">view_agenda</span>
                  </button>
                </div>
              </div>
            </div>

            <PopularTags limit={14} />
          </div>

          {/* 3. ACTIVE LIVE NOW SWIMLANE */}
          {liveNow.length > 0 && (
            <section className="space-y-4">
              <div className="flex items-end justify-between gap-3">
                <div>
                  <p className="flex items-center gap-2 font-mono text-[11px] font-bold uppercase tracking-[0.2em] text-tertiary-container">
                    <span className="h-2 w-2 animate-pulse rounded-full bg-tertiary-container" />
                    LIVE ON AIR
                  </p>
                  <h2 className="mt-0.5 text-xl font-extrabold tracking-tight text-on-surface sm:text-2xl">
                    Đang Phát Trực Tiếp Trên VORTEX
                  </h2>
                </div>
                <Link
                  to="/live"
                  className="inline-flex items-center gap-1 rounded-full border border-tertiary-container/35 bg-tertiary-container/10 px-4 py-1.5 text-xs font-semibold text-tertiary transition hover:bg-tertiary-container hover:text-white"
                >
                  Xem tất cả LIVE
                  <span className="material-symbols-outlined text-[16px]">arrow_forward</span>
                </Link>
              </div>

              <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
                {liveNow.slice(0, 3).map((stream, i) => (
                  <LiveCard key={stream.id} stream={stream} index={i} />
                ))}
              </div>
            </section>
          )}

          {/* 4. 12-COL BENTO SPOTLIGHT (8-COL FEATURED VIDEO + 4-COL CREATOR SPOTLIGHT) */}
          {spotlightVideo && (
            <section className="grid grid-cols-1 gap-6 lg:grid-cols-12">
              {/* Featured Video Spotlight (8 cols) */}
              <motion.div
                whileHover={{ y: -3 }}
                className="group relative overflow-hidden rounded-3xl border border-outline-variant/25 bg-surface-container-low/85 p-4 shadow-xl transition hover:border-primary/40 sm:p-5 lg:col-span-8"
              >
                <Link
                  to={`/watch/${spotlightVideo.info?.slug}/${spotlightVideo.id}`}
                  className="block"
                >
                  <div className="relative aspect-video w-full overflow-hidden rounded-2xl bg-surface-container-lowest">
                    <img
                      src={spotlightVideo.media?.thumb || "/thumb/default.jpg"}
                      alt={spotlightVideo.info?.title}
                      onError={(e) => {
                        e.target.src = "/thumb/default.jpg";
                      }}
                      className="h-full w-full object-cover transition duration-700 group-hover:scale-105"
                    />
                    <div className="pointer-events-none absolute inset-0 bg-gradient-to-t from-black/75 via-transparent to-black/25" />

                    <div className="absolute left-3.5 top-3.5 flex items-center gap-2">
                      <span className="rounded-lg border border-secondary/40 bg-black/65 px-2.5 py-1 font-mono text-[11px] font-semibold text-secondary backdrop-blur-md">
                        SPOTLIGHT
                      </span>
                      {spotlightVideo.tags?.[0]?.name && (
                        <span className="rounded-lg bg-black/65 px-2.5 py-1 font-mono text-[11px] text-white/90 backdrop-blur-md">
                          #{spotlightVideo.tags[0].name}
                        </span>
                      )}
                    </div>

                    <div className="pointer-events-none absolute inset-0 flex items-center justify-center opacity-0 transition duration-300 group-hover:opacity-100">
                      <span className="flex h-16 w-16 items-center justify-center rounded-full bg-primary-container/95 text-on-primary-container shadow-2xl shadow-primary-container/50 backdrop-blur-md">
                        <span className="material-symbols-outlined filled text-[34px]">play_arrow</span>
                      </span>
                    </div>

                    {/* Decorative glowing timeline bar */}
                    <div className="absolute bottom-0 left-0 right-0 h-1 bg-white/15">
                      <div className="h-full w-2/3 bg-gradient-to-r from-primary-container via-secondary to-tertiary-container" />
                    </div>
                  </div>

                  <div className="mt-4 flex items-center gap-3.5">
                    <div className="shrink-0 rounded-full ring-2 ring-primary/40">
                      <UserAvatar
                        src={spotlightVideo.uploader?.avatar}
                        name={spotlightVideo.uploader?.name}
                        size="h-11 w-11"
                      />
                    </div>
                    <div className="min-w-0 flex-1">
                      <h3 className="truncate text-lg font-bold text-on-surface transition-colors group-hover:text-primary">
                        {spotlightVideo.info?.title}
                      </h3>
                      <div className="mt-0.5 flex flex-wrap items-center gap-2 text-xs text-on-surface-variant">
                        <span className="inline-flex items-center gap-1 font-semibold text-on-surface">
                          {spotlightVideo.uploader?.name}
                          <span className="material-symbols-outlined filled text-[14px] text-secondary">
                            verified
                          </span>
                        </span>
                        <span className="font-mono text-outline">
                          • {formatViews(spotlightVideo.stats?.view)} lượt xem
                        </span>
                        {spotlightVideo.info?.uploadedAt && (
                          <span className="font-mono text-outline">
                            • {timeAgo(spotlightVideo.info.uploadedAt)}
                          </span>
                        )}
                      </div>
                    </div>
                  </div>
                </Link>
              </motion.div>

              {/* Creator Spotlight Card (4 cols) */}
              <div className="flex flex-col justify-between rounded-3xl border border-outline-variant/25 bg-surface-container-low/85 p-6 shadow-xl lg:col-span-4">
                <div className="flex items-center justify-between gap-2">
                  <span className="inline-flex items-center gap-1.5 font-mono text-[11px] font-bold uppercase tracking-wider text-primary">
                    <span className="material-symbols-outlined text-[16px]">stars</span>
                    Nhà Sáng Tạo Nổi Bật
                  </span>
                  <span className="rounded-full border border-outline-variant/30 bg-surface-container-high px-2.5 py-0.5 font-mono text-[10px] font-semibold text-secondary">
                    TOP #1
                  </span>
                </div>

                {topCreator ? (
                  <div className="my-5 flex flex-col items-center text-center">
                    <div className="relative">
                      <div className="rounded-full bg-gradient-to-tr from-primary-container via-secondary to-tertiary-container p-[2.5px] shadow-xl shadow-primary-container/20">
                        <div className="rounded-full bg-surface-container-lowest p-0.5">
                          <UserAvatar src={topCreator.avatar} name={topCreator.name} size="h-20 w-20" text="text-2xl" />
                        </div>
                      </div>
                      <span className="absolute -bottom-1 -right-1 flex h-7 w-7 items-center justify-center rounded-full border-2 border-surface-container-low bg-secondary text-on-secondary">
                        <span className="material-symbols-outlined filled text-[16px]">verified</span>
                      </span>
                    </div>

                    <h3 className="mt-4 text-xl font-extrabold text-on-surface">{topCreator.name}</h3>
                    <p className="mt-0.5 font-mono text-xs text-outline">
                      @{topCreator.name.toLowerCase().replace(/\s+/g, "_")}
                    </p>

                    <div className="mt-5 grid w-full grid-cols-2 gap-3 rounded-2xl border border-outline-variant/20 bg-surface-container/70 p-3.5">
                      <div>
                        <p className="font-mono text-lg font-extrabold text-on-surface">
                          {topCreator.count}
                        </p>
                        <p className="font-mono text-[10px] uppercase tracking-wider text-outline">
                          Tác phẩm
                        </p>
                      </div>
                      <div className="border-l border-outline-variant/20">
                        <p className="font-mono text-lg font-extrabold text-secondary">
                          {formatViews(topCreator.views)}
                        </p>
                        <p className="font-mono text-[10px] uppercase tracking-wider text-outline">
                          Tổng lượt xem
                        </p>
                      </div>
                    </div>

                    <Link
                      to={`/user/${topCreator.id}`}
                      className="mt-5 inline-flex w-full items-center justify-center gap-2 rounded-full bg-secondary py-2.5 text-sm font-bold text-on-secondary shadow-lg shadow-secondary/20 transition hover:brightness-110"
                    >
                      <span className="material-symbols-outlined text-[18px]">person_add</span>
                      Khám phá Kênh
                    </Link>

                    {topCreator.latestTitle && (
                      <p className="mt-3 line-clamp-1 text-[11px] text-outline">
                        Mới phát hành: “{topCreator.latestTitle}”
                      </p>
                    )}
                  </div>
                ) : (
                  <div className="my-auto py-8 text-center">
                    <p className="text-sm text-on-surface-variant">Trở thành Nhà Sáng Tạo đầu tiên trên VORTEX!</p>
                    <Link
                      to={user ? "/upload" : "/login"}
                      className="mt-4 inline-flex items-center gap-2 rounded-full bg-secondary px-5 py-2.5 text-xs font-bold text-on-secondary"
                    >
                      Tải video đầu tiên
                    </Link>
                  </div>
                )}
              </div>
            </section>
          )}

          {/* 5. V-SHORTS THỊNH HÀNH (12-COL GLASS PANEL, 9:16 VERTICAL CARDS) */}
          {shorts.length > 0 && (
            <section className="rounded-3xl border border-outline-variant/25 bg-surface-container-low/80 p-5 shadow-xl sm:p-6">
              <div className="mb-5 flex items-center justify-between gap-3">
                <div className="flex items-center gap-3">
                  <span className="flex h-10 w-10 items-center justify-center rounded-2xl border border-tertiary-container/30 bg-tertiary-container/15 text-tertiary-container">
                    <span className="material-symbols-outlined filled text-[22px]">bolt</span>
                  </span>
                  <div>
                    <h2 className="text-lg font-extrabold text-on-surface sm:text-xl">
                      V-Shorts Thịnh Hành
                    </h2>
                    <p className="font-mono text-xs text-outline">
                      Cuộn dọc nhanh • Độ phân giải cao 9:16
                    </p>
                  </div>
                </div>
                <Link
                  to="/shorts"
                  className="inline-flex items-center gap-1 rounded-full border border-outline-variant/30 bg-surface-container-high/80 px-4 py-2 text-xs font-semibold text-on-surface transition hover:border-primary/40 hover:text-primary"
                >
                  Xem toàn bộ
                  <span className="material-symbols-outlined text-[16px]">chevron_right</span>
                </Link>
              </div>

              <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
                {shorts.slice(0, 5).map((short, idx) => (
                  <VideoCard key={short.id} video={short} index={idx} />
                ))}
              </div>
            </section>
          )}

          {/* 6. TRENDING & EXPLORE BENTO GRID */}
          <AnimatePresence mode="wait">
            <motion.section key={`${homeTab}-${viewMode}`} {...swap} className="space-y-5">
              <div className="flex flex-wrap items-end justify-between gap-3">
                <div className="flex items-center gap-3">
                  <span className="flex h-10 w-10 items-center justify-center rounded-2xl border border-primary/30 bg-primary-container/15 text-primary">
                    <span className="material-symbols-outlined text-[22px]">trending_up</span>
                  </span>
                  <div>
                    <h2 className="text-xl font-extrabold tracking-tight text-on-surface sm:text-2xl">
                      Đang Thịnh Hành Trên VORTEX
                    </h2>
                    <p className="text-xs text-on-surface-variant">
                      Cập nhật thời gian thực từ cộng đồng nhà sáng tạo &amp; cụm Microservices
                    </p>
                  </div>
                </div>
                <Link
                  to="/live"
                  className="inline-flex items-center gap-1 text-xs font-semibold text-secondary transition hover:underline"
                >
                  Xem luồng LIVE <span className="material-symbols-outlined text-[15px]">arrow_forward</span>
                </Link>
              </div>

              {displayed.length === 0 ? (
                <div className="rounded-3xl border border-dashed border-outline-variant/35 bg-surface-container-low/60 px-6 py-16 text-center">
                  <span className="material-symbols-outlined mb-2 text-4xl text-outline">movie</span>
                  <p className="text-base font-bold text-on-surface">Chưa có video nào</p>
                  <p className="mt-1 text-xs text-on-surface-variant">
                    Hãy là người đầu tiên đăng tải tác phẩm lên VORTEX!
                  </p>
                  <Link
                    to={user ? "/upload" : "/login"}
                    className="mt-4 inline-flex items-center gap-2 rounded-full bg-primary-container px-5 py-2.5 text-xs font-bold text-on-primary-container"
                  >
                    <span className="material-symbols-outlined text-[16px]">cloud_upload</span>
                    Tải video ngay
                  </Link>
                </div>
              ) : viewMode === "list" ? (
                <div className="space-y-3">
                  {displayed.map((v, i) => (
                    <motion.div key={v.id} {...listItem(i)}>
                      <Link
                        to={`/watch/${v.info?.slug}/${v.id}`}
                        className="group flex flex-col gap-4 rounded-3xl border border-outline-variant/20 bg-surface-container-low/80 p-4 transition hover:border-primary/40 hover:bg-surface-container sm:flex-row"
                      >
                        <div className="relative aspect-video w-full shrink-0 overflow-hidden rounded-2xl bg-surface-container-lowest sm:w-72">
                          <img
                            src={v.media?.thumb || "/thumb/default.jpg"}
                            alt={v.info?.title}
                            onError={(e) => {
                              e.target.src = "/thumb/default.jpg";
                            }}
                            className="h-full w-full object-cover transition duration-500 group-hover:scale-105"
                          />
                        </div>
                        <div className="flex min-w-0 flex-1 flex-col justify-between py-1">
                          <div>
                            <h3 className="line-clamp-2 text-lg font-bold text-on-surface group-hover:text-primary">
                              {v.info?.title}
                            </h3>
                            <p className="mt-2 line-clamp-2 text-xs text-on-surface-variant">
                              {v.info?.description || "Xem video chất lượng cao trên VORTEX."}
                            </p>
                          </div>
                          <div className="mt-3 flex items-center gap-2.5">
                            <UserAvatar src={v.uploader?.avatar} name={v.uploader?.name} size="h-7 w-7" />
                            <span className="text-xs font-semibold text-on-surface">{v.uploader?.name}</span>
                            <span className="font-mono text-xs text-outline">
                              • {formatViews(v.stats?.view)} lượt xem • {timeAgo(v.info?.uploadedAt)}
                            </span>
                          </div>
                        </div>
                      </Link>
                    </motion.div>
                  ))}
                </div>
              ) : (
                <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
                  {displayed.map((v, i) => (
                    <VideoCardLong key={v.id} video={v} index={i} />
                  ))}
                </div>
              )}

              {hasMore && (
                <div ref={sentinelRef} className="flex justify-center py-6" aria-hidden="true">
                  <span className="h-7 w-7 animate-spin rounded-full border-2 border-outline-variant/30 border-t-primary-container" />
                </div>
              )}
            </motion.section>
          </AnimatePresence>

          {/* 7. PRO CREATOR STUDIO PROMO BANNER */}
          <section className="relative overflow-hidden rounded-3xl border border-outline-variant/25 bg-surface-container-low/90 p-6 shadow-xl sm:p-8">
            <div className="pointer-events-none absolute -right-12 -top-12 h-48 w-48 rounded-full bg-primary-container/20 blur-3xl" />
            <div className="pointer-events-none absolute -bottom-12 left-1/3 h-40 w-40 rounded-full bg-secondary/15 blur-3xl" />
            <div className="relative flex flex-col justify-between gap-5 md:flex-row md:items-center">
              <div className="flex items-start gap-4">
                <span className="flex h-12 w-12 shrink-0 items-center justify-center rounded-2xl border border-primary/35 bg-primary-container/20 text-primary shadow-lg shadow-primary-container/15">
                  <span className="material-symbols-outlined text-[26px]">deployed_code</span>
                </span>
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <h3 className="text-lg font-extrabold text-on-surface sm:text-xl">
                      Bạn đã sẵn sàng phát sóng tác phẩm?
                    </h3>
                    <span className="rounded-md border border-secondary/35 bg-secondary/15 px-2 py-0.5 font-mono text-[10px] font-bold uppercase text-secondary">
                      PRO CREATOR
                    </span>
                  </div>
                  <p className="mt-1 max-w-2xl text-xs leading-relaxed text-on-surface-variant sm:text-sm">
                    Tải lên video với bộ nén FFmpeg tự động, biên tập phụ đề đa ngôn ngữ hoặc phát trực tiếp bằng phòng thu Web-OBS tích hợp sẵn.
                  </p>
                </div>
              </div>

              <div className="flex shrink-0 flex-wrap items-center gap-3">
                <Link
                  to={user ? "/live/studio" : "/login"}
                  className="inline-flex items-center gap-2 rounded-full border border-outline-variant/35 bg-surface-container-high px-5 py-2.5 text-xs font-bold text-on-surface transition hover:border-secondary/50 hover:text-secondary"
                >
                  <span className="material-symbols-outlined text-[18px]">podcasts</span>
                  Mở Web-OBS
                </Link>
                <Link
                  to={user ? "/studio" : "/login"}
                  className="inline-flex items-center gap-2 rounded-full bg-gradient-to-r from-secondary via-primary-container to-primary-container px-5 py-2.5 text-xs font-bold text-on-primary-container shadow-lg shadow-primary-container/25 transition hover:brightness-110"
                >
                  <span className="material-symbols-outlined text-[18px]">cloud_upload</span>
                  Mở Vortex Studio
                </Link>
              </div>
            </div>
          </section>
        </div>
      )}

      {success && (
        <Modal
          modal={true}
          onClose={() => {
            dispatch(clearSuccess());
            document.body.style.overflow = "";
          }}
          header="Chào mừng đến với VORTEX Stream!"
          body={[
            "Giao diện mới theo phong cách Vortex Obsidian Glassmorphism — chạy trên cụm Java Microservices gọn nhẹ với Web-OBS Live Studio & nén video FFmpeg.",
            "Chúc bạn có trải nghiệm xem video và phát trực tiếp thật mượt mà!",
          ]}
        />
      )}
    </>
  );
}

export default Main;
