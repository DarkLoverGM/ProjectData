import React, { useState } from "react";
import { Link } from "react-router-dom";
import { motion } from "motion/react";
import VideoMenu from "./VideoMenu";
import { formatViews } from "./VideoCardLong";
import { cardInView } from "../../utils/motion";

export default function VideoCard({ video, index = 0, disableReveal = false }) {
  const [loaded, setLoaded] = useState(false);
  const revealProps = disableReveal ? {} : cardInView(index);

  return (
    <motion.div
      {...revealProps}
      whileHover={{ y: -5, transition: { duration: 0.2, ease: "easeOut" } }}
      className="group relative"
    >
      <Link
        to={video.video_group === "short" ? `/shorts/${video.id}` : `/watch/${video.info?.slug}/${video.id}`}
        className="custom block"
      >
        <div
          className={`relative aspect-[9/16] w-full overflow-hidden rounded-2xl border border-outline-variant/25 bg-surface-container-lowest transition duration-300 group-hover:border-primary/50 group-hover:shadow-xl group-hover:shadow-primary-container/15 ${
            !loaded ? "animate-pulse" : ""
          }`}
        >
          {video.media?.thumb && (
            <img
              src={video.media.thumb}
              alt={video.info?.title || "No title"}
              loading="lazy"
              onLoad={() => setLoaded(true)}
              onError={(e) => {
                e.target.src = "/thumb/default.jpg";
                setLoaded(true);
              }}
              className={`h-full w-full object-cover transition duration-500 ease-out group-hover:scale-105 ${
                loaded ? "opacity-100" : "opacity-0"
              }`}
            />
          )}

          {/* Top badges */}
          <span className="absolute left-2.5 top-2.5 inline-flex items-center gap-1 rounded-full bg-black/65 px-2 py-0.5 font-mono text-[10px] font-bold uppercase tracking-wider text-tertiary backdrop-blur-md">
            <span className="material-symbols-outlined filled text-[12px] text-tertiary-container">bolt</span>
            V-Short
          </span>

          <span className="absolute right-2.5 top-2.5 rounded-full bg-black/65 px-2 py-0.5 font-mono text-[10px] font-bold text-white backdrop-blur-md md:group-hover:opacity-0 transition-opacity">
            {formatViews(video.stats?.view)}
          </span>

          {/* Play hover */}
          <span className="pointer-events-none absolute inset-0 flex items-center justify-center opacity-0 transition duration-300 group-hover:opacity-100">
            <span className="flex h-12 w-12 items-center justify-center rounded-full bg-primary-container/90 text-on-primary-container shadow-xl shadow-primary-container/40 backdrop-blur-md">
              <span className="material-symbols-outlined filled text-[26px]">play_arrow</span>
            </span>
          </span>

          {/* Bottom obsidian gradient info */}
          <div className="absolute inset-x-0 bottom-0 bg-gradient-to-t from-black/95 via-black/60 to-transparent p-3.5 pt-12">
            <h3
              className="line-clamp-2 text-[13px] font-bold leading-snug text-white"
              title={video.info?.title}
            >
              {video.info?.title}
            </h3>
            <p className="mt-1 truncate font-mono text-[11px] text-secondary/90">
              @{video.uploader?.name || "vortex"}
            </p>
          </div>
        </div>
      </Link>

      <div
        onClick={(e) => {
          e.preventDefault();
          e.stopPropagation();
        }}
        className="absolute right-2 top-2 flex h-7 w-7 items-center justify-center rounded-full bg-black/60 text-white opacity-100 backdrop-blur-md transition hover:bg-black/85 md:opacity-0 md:group-hover:opacity-100"
      >
        <VideoMenu video={video} variant="More" />
      </div>
    </motion.div>
  );
}
