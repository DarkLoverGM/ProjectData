import React from "react";
import { Link } from "react-router-dom";
import { AnimatePresence, motion } from "motion/react";
import { useLiveStreamsQuery } from "../hooks/queries/usePlatformQueries";
import { useUiStore } from "../store/useUiStore";
import { useAuthStore } from "../store/useAuthStore";
import LiveCard from "../components/live/LiveCard";
import { springSnappy, swap } from "../utils/motion";
import { formatViews } from "../components/video/VideoCardLong";

const CATEGORIES = ["Tất cả", "Gaming", "Âm nhạc", "Trò chuyện", "Công nghệ", "Học tập", "Giải trí", "Thể thao"];

export default function LiveHub() {
  const user = useAuthStore((s) => s.user);
  const liveCategory = useUiStore((s) => s.liveCategory);
  const setLiveCategory = useUiStore((s) => s.setLiveCategory);
  const liveSearch = useUiStore((s) => s.liveSearch);
  const setLiveSearch = useUiStore((s) => s.setLiveSearch);

  const { data, isLoading, isFetching, refetch } = useLiveStreamsQuery({
    category: liveCategory,
    q: liveSearch,
  });

  const liveStreams = data?.live || [];
  const recentStreams = data?.recent || [];
  const activeCount = data?.activeCount || 0;
  const totalViewers = data?.totalViewers || 0;

  return (
    <div className="space-y-8">
      {/* Vortex Live Hub Hero */}
      <motion.section
        initial={{ opacity: 0, y: 12 }}
        animate={{ opacity: 1, y: 0 }}
        className="relative overflow-hidden rounded-3xl border border-outline-variant/25 bg-surface-container-low/90 p-6 shadow-2xl sm:p-8"
      >
        <div className="pointer-events-none absolute -right-12 -top-12 h-56 w-56 rounded-full bg-tertiary-container/20 blur-3xl" />
        <div className="pointer-events-none absolute -bottom-16 left-1/4 h-48 w-48 rounded-full bg-primary-container/15 blur-3xl" />

        <div className="relative flex flex-col justify-between gap-6 lg:flex-row lg:items-center">
          <div>
            <div className="inline-flex items-center gap-2 rounded-full border border-tertiary-container/35 bg-tertiary-container/15 px-3.5 py-1 font-mono text-[11px] font-bold uppercase tracking-wider text-tertiary">
              <span className="live-dot h-2 w-2 rounded-full bg-tertiary-container" />
              VORTEX LIVE STREAMING HUB
            </div>
            <h1 className="mt-3 text-2xl font-extrabold tracking-tight text-on-surface sm:text-3xl lg:text-4xl">
              Phát Trực Tiếp <span className="vortex-gradient-text">Web-OBS Thời Gian Thực</span>
            </h1>
            <p className="mt-2 max-w-2xl text-sm leading-relaxed text-on-surface-variant">
              Phát sóng đa cảnh như OBS ngay trên trình duyệt qua WebRTC độ trễ cực thấp hoặc đường dẫn HLS, kèm trò chuyện &amp; Super Chat trực tiếp.
            </p>
            <div className="mt-5 flex flex-wrap gap-3 font-mono text-xs font-semibold">
              <span className="inline-flex items-center gap-2 rounded-2xl border border-outline-variant/25 bg-surface-container px-4 py-2 text-on-surface">
                <span className="material-symbols-outlined text-[17px] text-tertiary-container">sensors</span>
                {activeCount} phiên đang phát
              </span>
              <span className="inline-flex items-center gap-2 rounded-2xl border border-outline-variant/25 bg-surface-container px-4 py-2 text-on-surface">
                <span className="material-symbols-outlined text-[17px] text-secondary">group</span>
                {formatViews(totalViewers)} người đang xem
              </span>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-3">
            <button
              type="button"
              onClick={() => refetch()}
              className="inline-flex items-center gap-2 rounded-full border border-outline-variant/35 bg-surface-container-high px-4 py-2.5 text-xs font-bold text-on-surface transition hover:border-secondary/50 hover:text-secondary"
            >
              <span className={`material-symbols-outlined text-[18px] ${isFetching ? "animate-spin" : ""}`}>
                refresh
              </span>
              Làm mới
            </button>
            <Link
              to={user ? "/live/studio" : "/login"}
              className="inline-flex items-center gap-2 rounded-full bg-gradient-to-r from-tertiary-container via-primary-container to-primary-container px-6 py-2.5 text-sm font-bold text-white shadow-xl shadow-primary-container/30 transition hover:brightness-110"
            >
              <span className="material-symbols-outlined text-[19px]">podcasts</span>
              Mở Web-OBS Studio
            </Link>
          </div>
        </div>
      </motion.section>

      {/* Filter bar */}
      <div className="flex flex-col gap-3 md:flex-row md:items-center md:justify-between">
        <div className="no-scrollbar flex items-center gap-2 overflow-x-auto pb-1">
          {CATEGORIES.map((cat) => {
            const active = liveCategory === cat;
            return (
              <button
                key={cat}
                type="button"
                onClick={() => setLiveCategory(cat)}
                className={`relative shrink-0 rounded-full px-4 py-2 text-xs font-bold transition sm:text-sm ${
                  active
                    ? "text-on-primary-container"
                    : "border border-outline-variant/25 bg-surface-container-low/80 text-on-surface-variant hover:text-on-surface"
                }`}
              >
                {active && (
                  <motion.span
                    layoutId="live-cat-pill"
                    transition={springSnappy}
                    className="absolute inset-0 -z-0 rounded-full bg-primary-container shadow-md shadow-primary-container/25"
                  />
                )}
                <span className="relative z-10">{cat}</span>
              </button>
            );
          })}
        </div>

        <div className="relative w-full md:w-64">
          <span className="material-symbols-outlined pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-[18px] text-outline">
            search
          </span>
          <input
            type="text"
            value={liveSearch}
            onChange={(e) => setLiveSearch(e.target.value)}
            placeholder="Lọc kênh LIVE, tag..."
            className="h-10 w-full rounded-full border border-outline-variant/30 bg-surface-container-low pl-10 pr-8 text-sm text-on-surface outline-none placeholder:text-outline focus:border-secondary/60"
          />
          {liveSearch && (
            <button
              type="button"
              onClick={() => setLiveSearch("")}
              className="absolute right-3 top-1/2 -translate-y-1/2 text-outline hover:text-on-surface"
            >
              <span className="material-symbols-outlined text-[16px]">close</span>
            </button>
          )}
        </div>
      </div>

      {/* Live grid */}
      <AnimatePresence mode="wait">
        <motion.div key={`${liveCategory}-${liveSearch}`} {...swap} className="space-y-8">
          <section>
            <div className="mb-4 flex items-center justify-between">
              <h2 className="flex items-center gap-2.5 text-xl font-extrabold text-on-surface">
                <span className="h-2.5 w-2.5 animate-pulse rounded-full bg-tertiary-container" />
                Đang phát trực tiếp ({liveStreams.length})
              </h2>
            </div>

            {isLoading ? (
              <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
                {Array.from({ length: 3 }).map((_, i) => (
                  <div key={i} className="aspect-video animate-pulse rounded-3xl bg-surface-container-low" />
                ))}
              </div>
            ) : liveStreams.length === 0 ? (
              <div className="flex flex-col items-center justify-center rounded-3xl border border-dashed border-outline-variant/35 bg-surface-container-low/60 px-6 py-16 text-center">
                <div className="flex h-16 w-16 items-center justify-center rounded-2xl border border-tertiary-container/30 bg-tertiary-container/15 text-tertiary-container">
                  <span className="material-symbols-outlined text-[30px]">podcasts</span>
                </div>
                <h3 className="mt-4 text-lg font-extrabold text-on-surface">Chưa có phiên LIVE phù hợp</h3>
                <p className="mt-1 max-w-md text-xs leading-relaxed text-on-surface-variant sm:text-sm">
                  Hãy là người đầu tiên lên sóng ngay hôm nay bằng Web-OBS Studio: ghép camera, màn hình, ảnh nền, chữ chạy &amp; âm thanh trực tiếp!
                </p>
                <Link
                  to={user ? "/live/studio" : "/login"}
                  className="mt-5 inline-flex items-center gap-2 rounded-full bg-primary-container px-6 py-2.5 text-xs font-bold text-on-primary-container shadow-lg shadow-primary-container/25 transition hover:brightness-110"
                >
                  <span className="material-symbols-outlined text-[18px]">videocam</span>
                  Tạo phiên LIVE ngay
                </Link>
              </div>
            ) : (
              <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
                {liveStreams.map((stream, i) => (
                  <LiveCard key={stream.id} stream={stream} index={i} />
                ))}
              </div>
            )}
          </section>

          {recentStreams.length > 0 && (
            <section>
              <h2 className="mb-4 text-lg font-extrabold text-on-surface">Các buổi phát gần đây</h2>
              <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
                {recentStreams.map((stream, i) => (
                  <LiveCard key={stream.id} stream={stream} index={i} />
                ))}
              </div>
            </section>
          )}
        </motion.div>
      </AnimatePresence>
    </div>
  );
}
