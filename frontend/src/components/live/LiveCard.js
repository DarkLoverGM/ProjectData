import React from "react";
import { Link } from "react-router-dom";
import { motion } from "motion/react";
import { formatViews, timeAgo } from "../video/VideoCardLong";
import UserAvatar from "../user/UserAvatar";
import { cardInView } from "../../utils/motion";

export default function LiveCard({ stream, index = 0 }) {
  const isLive = stream.status === "LIVE";

  return (
    <motion.div
      {...cardInView(index)}
      whileHover={{ y: -5, transition: { duration: 0.2, ease: "easeOut" } }}
      className="group overflow-hidden rounded-3xl border border-outline-variant/25 bg-surface-container-low/85 shadow-xl shadow-black/20 transition hover:border-tertiary-container/50 hover:shadow-tertiary-container/10"
    >
      <Link to={`/live/${stream.id}`} className="block">
        <div className="relative aspect-video w-full overflow-hidden bg-surface-container-lowest">
          <img
            src={stream.thumbnail || "/banner14banner14.jpg"}
            alt={stream.title}
            loading="lazy"
            onError={(e) => {
              e.target.src = "/banner14banner14.jpg";
            }}
            className="h-full w-full object-cover transition duration-500 group-hover:scale-105"
          />
          <div className="pointer-events-none absolute inset-0 bg-gradient-to-t from-black/80 via-black/15 to-black/30" />

          {/* Status & Viewers */}
          <div className="absolute left-3 top-3 flex items-center gap-2">
            {isLive ? (
              <span className="inline-flex items-center gap-1.5 rounded-full bg-tertiary-container px-2.5 py-1 font-mono text-[10px] font-bold uppercase tracking-wider text-white shadow-lg shadow-tertiary-container/40">
                <span className="h-2 w-2 animate-ping rounded-full bg-white" />
                LIVE
              </span>
            ) : (
              <span className="inline-flex items-center gap-1 rounded-full bg-black/70 px-2.5 py-1 font-mono text-[10px] font-semibold text-white/80 backdrop-blur-md">
                Đã kết thúc
              </span>
            )}
            <span className="rounded-full bg-black/70 px-2.5 py-1 font-mono text-[11px] font-semibold text-white backdrop-blur-md">
              <i className="fa-solid fa-eye mr-1 text-tertiary" />
              {formatViews(stream.viewerCount)}
            </span>
          </div>

          {/* Category + Mode */}
          <div className="absolute bottom-3 left-3 right-3 flex items-center justify-between gap-2">
            <span className="rounded-lg border border-white/15 bg-black/65 px-2.5 py-0.5 text-[11px] font-semibold text-white backdrop-blur-md">
              {stream.category || "Trò chuyện"}
            </span>
            <span className="rounded-lg border border-secondary/35 bg-black/65 px-2 py-0.5 font-mono text-[10px] font-semibold uppercase tracking-wide text-secondary backdrop-blur-md">
              {stream.streamMode === "WEBRTC" ? "WebRTC · OBS" : stream.streamMode || "LIVE"}
            </span>
          </div>
        </div>

        <div className="flex gap-3 p-4">
          <div className="shrink-0">
            <div
              className={`rounded-full p-0.5 ${
                isLive ? "ring-2 ring-tertiary-container" : "ring-1 ring-outline-variant/40"
              }`}
            >
              <UserAvatar src={stream.hostAvatar} name={stream.hostName} size="h-9 w-9" />
            </div>
          </div>
          <div className="min-w-0 flex-1">
            <h3 className="line-clamp-2 text-sm font-bold leading-snug text-on-surface transition-colors group-hover:text-tertiary">
              {stream.title}
            </h3>
            <p className="mt-1 inline-flex items-center gap-1 truncate text-xs font-semibold text-on-surface-variant">
              <span>{stream.hostName}</span>
              <span className="material-symbols-outlined filled text-[13px] text-secondary">verified</span>
            </p>
            <div className="mt-1 flex flex-wrap items-center gap-2 font-mono text-[11px] text-outline">
              <span>
                <i className="fa-solid fa-heart mr-1 text-tertiary-container" />
                {formatViews(stream.likeCount)}
              </span>
              {stream.startedAt && <span>• {timeAgo(stream.startedAt)}</span>}
            </div>
          </div>
        </div>
      </Link>
    </motion.div>
  );
}
