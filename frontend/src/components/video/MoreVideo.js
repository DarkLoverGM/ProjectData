import React, { useState, useMemo, useEffect, useRef } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import TooltipWrapper from "../ui/Tooltip";
import VideoMenu from "./VideoMenu";
import { formatViews } from "./VideoCardLong";
import { motion } from "motion/react";
import { listItem } from "../../utils/motion";

function shuffleArray(array) {
  const arr = [...array];
  for (let i = arr.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [arr[i], arr[j]] = [arr[j], arr[i]];
  }
  return arr;
}

export default function MoreVideoList({
  videos,
  randomize = false,
  step = 3,
  compact = false,
}) {
  const navigate = useNavigate();
  const { id } = useParams();

  const [visibleCount, setVisibleCount] = useState(step);
  const loadingRef = useRef(false);
  const more = useRef(null);

  const renderVideos = useMemo(() => {
    if (!Array.isArray(videos)) return [];
    const filtered = videos.filter((v) => v.id !== id);
    return randomize ? shuffleArray(filtered) : filtered;
  }, [videos, randomize, id]);

  useEffect(() => {
    if (!more.current) return;

    const observer = new IntersectionObserver(
      ([entry]) => {
        if (!entry.isIntersecting) return;
        if (loadingRef.current) return;
        if (visibleCount >= renderVideos.length) return;

        loadingRef.current = true;
        setTimeout(() => {
          setVisibleCount((prev) => Math.min(prev + step, renderVideos.length));
          loadingRef.current = false;
        }, 400);
      },
      { rootMargin: "300px", threshold: 0 }
    );

    observer.observe(more.current);
    return () => observer.disconnect();
  }, [renderVideos.length, step, visibleCount]);

  const slicedVideos = renderVideos.slice(0, visibleCount);

  if (slicedVideos.length === 0) {
    return (
      <div className="rounded-2xl border border-outline-variant/20 bg-surface-container/60 p-6 text-center text-xs text-outline">
        Không có video đề xuất nào.
      </div>
    );
  }

  return (
    <div className={compact ? "flex flex-col gap-2.5" : "grid gap-4 md:grid-cols-2 xl:grid-cols-3"}>
      {slicedVideos.map((video, index) => (
        <motion.div key={video.id} {...listItem(index)}>
          <Link
            to={`/watch/${video.info.slug || encodeURIComponent(video.info.title)}/${video.id}`}
            className={`group flex gap-3 overflow-hidden rounded-2xl border border-outline-variant/20 bg-surface-container-low/80 text-on-surface transition duration-200 hover:-translate-y-0.5 hover:border-primary/45 hover:bg-surface-container ${
              compact ? "p-2.5" : "p-3"
            }`}
          >
            <div
              className={`relative shrink-0 aspect-video overflow-hidden rounded-xl bg-surface-container-lowest ${
                compact ? "w-32" : "w-40 sm:w-44"
              }`}
            >
              <img
                src={video.media?.thumb || "/thumb/default.jpg"}
                alt={video.info?.title}
                onError={(e) => {
                  e.target.src = "/thumb/default.jpg";
                }}
                className="h-full w-full object-cover transition duration-500 group-hover:scale-105"
              />
            </div>

            <div className="flex min-w-0 flex-1 flex-col justify-between py-0.5">
              <div>
                <h3 className="line-clamp-2 text-xs font-bold leading-snug text-on-surface group-hover:text-primary sm:text-sm">
                  {video.info?.title}
                </h3>
                <div
                  className="mt-1.5 flex items-center gap-1.5"
                  onClick={(e) => {
                    e.preventDefault();
                    e.stopPropagation();
                    navigate(`/user/${video.uploader?.user_id}`);
                  }}
                >
                  <TooltipWrapper tooltip={video.uploader?.name}>
                    <img
                      className="h-5 w-5 rounded-full object-cover ring-1 ring-outline-variant/30"
                      src={video.uploader?.avatar || "/default-avatar.png"}
                      onError={(e) => (e.target.src = "/default-avatar.png")}
                      alt="Avatar"
                    />
                  </TooltipWrapper>
                  <span className="truncate text-[11px] font-semibold text-on-surface-variant hover:text-secondary">
                    {video.uploader?.name}
                  </span>
                </div>
              </div>

              <p className="mt-1 font-mono text-[10px] text-outline">
                {formatViews(video.stats?.view)} lượt xem
              </p>
            </div>

            <div
              className="flex shrink-0 items-start text-outline transition hover:text-on-surface"
              onClick={(e) => {
                e.preventDefault();
                e.stopPropagation();
              }}
            >
              <VideoMenu video={video} variant="More" />
            </div>
          </Link>
        </motion.div>
      ))}

      {visibleCount < renderVideos.length && (
        <div className="col-span-full">
          <div className="flex justify-center py-4">
            <div className="h-7 w-7 animate-spin rounded-full border-2 border-outline-variant/30 border-t-primary-container" />
          </div>
          <div ref={more} className="h-1 w-full" />
        </div>
      )}
    </div>
  );
}
