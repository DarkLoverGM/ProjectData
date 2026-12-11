import React, { useState } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import { motion } from 'motion/react';
import VideoMenu from './VideoMenu';
import TooltipWrapper from '../ui/Tooltip';
import { cardInView } from '../../utils/motion';

export const formatViews = (n) => {
  const v = Number(n) || 0;
  if (v >= 1e6) return `${(v / 1e6).toFixed(v >= 1e7 ? 0 : 1).replace('.', ',').replace(',0', '')}Tr`;
  if (v >= 1e3) return `${(v / 1e3).toFixed(v >= 1e4 ? 0 : 1).replace('.', ',').replace(',0', '')}K`;
  return String(v);
};

export const timeAgo = (date) => {
  const t = new Date(date).getTime();
  if (!t) return '';
  const s = Math.max(0, (Date.now() - t) / 1000);
  const steps = [
    [31536000, 'năm'],
    [2592000, 'tháng'],
    [604800, 'tuần'],
    [86400, 'ngày'],
    [3600, 'giờ'],
    [60, 'phút'],
  ];
  for (const [sec, label] of steps) {
    if (s >= sec) return `${Math.floor(s / sec)} ${label} trước`;
  }
  return 'Vừa xong';
};

const VideoCardLong = ({ video, list, index = 0, disableReveal = false }) => {
  const navigate = useNavigate();
  const [loaded, setLoaded] = useState(false);

  const profileLink =
    video.uploader?.profileLink || (video.uploader?.user_id ? `/user/${video.uploader.user_id}` : '/');
  const firstTag = video.tags?.[0]?.name;
  const ago = timeAgo(video.info?.uploadedAt);

  const goProfile = (e) => {
    e.stopPropagation();
    e.preventDefault();
    navigate(profileLink);
  };

  const revealProps = disableReveal ? {} : cardInView(index);

  return (
    <motion.div
      {...revealProps}
      whileHover={{ y: -5, transition: { duration: 0.2, ease: 'easeOut' } }}
      className="group rounded-3xl border border-outline-variant/20 bg-surface-container-low/85 p-3.5 text-on-surface shadow-lg shadow-black/15 transition-colors duration-200 hover:border-primary/45 hover:bg-surface-container hover:shadow-xl hover:shadow-primary-container/10"
    >
      <Link to={`/watch/${video.info?.slug}/${video.id}${list ? `?list=${list}` : ''}`} className="custom block">
        <div
          className={`relative aspect-video w-full overflow-hidden rounded-2xl bg-surface-container-lowest ring-1 ring-outline-variant/20 transition group-hover:ring-primary/40 ${
            !loaded ? 'animate-pulse' : ''
          }`}
        >
          {video.media?.thumb && (
            <img
              src={video.media.thumb}
              alt={video.info?.title || 'No title'}
              loading="lazy"
              onLoad={() => setLoaded(true)}
              onError={(e) => {
                e.target.src = '/thumb/default.jpg';
                setLoaded(true);
              }}
              className={`h-full w-full object-cover transition duration-500 ease-out group-hover:scale-105 ${
                loaded ? 'opacity-100' : 'opacity-0'
              }`}
            />
          )}
          <div className="pointer-events-none absolute inset-0 bg-gradient-to-t from-black/65 via-transparent to-black/15 opacity-60 transition duration-300 group-hover:opacity-90" />

          {firstTag && (
            <span className="absolute left-2.5 top-2.5 max-w-[65%] truncate rounded-lg border border-white/15 bg-black/65 px-2 py-0.5 font-mono text-[10px] font-semibold uppercase tracking-wider text-secondary backdrop-blur-md">
              #{firstTag}
            </span>
          )}

          <span className="absolute bottom-2.5 right-2.5 rounded-md bg-black/75 px-2 py-0.5 font-mono text-[10px] font-semibold text-white/90 backdrop-blur-md">
            {formatViews(video.stats?.view)} views
          </span>

          <span className="pointer-events-none absolute inset-0 flex items-center justify-center opacity-0 transition duration-300 group-hover:opacity-100">
            <span className="flex h-12 w-12 items-center justify-center rounded-full bg-primary-container/95 text-on-primary-container shadow-xl shadow-primary-container/45 backdrop-blur-sm transition duration-300 group-hover:scale-110">
              <span className="material-symbols-outlined filled text-[26px]">play_arrow</span>
            </span>
          </span>
        </div>

        <div className="mt-3.5 flex gap-3">
          <div className="custom shrink-0" onClick={goProfile}>
            <TooltipWrapper tooltip={video.uploader?.name}>
              <img
                className="h-9 w-9 rounded-full object-cover ring-2 ring-outline-variant/30 transition group-hover:ring-primary/60"
                src={video.uploader?.avatar || '/default-avatar.png'}
                onError={(e) => (e.target.src = '/default-avatar.png')}
                alt="Avatar"
              />
            </TooltipWrapper>
          </div>

          <div className="min-w-0 flex-1">
            <h3
              className="line-clamp-2 text-[15px] font-bold leading-snug text-on-surface transition-colors group-hover:text-primary"
              title={video.info?.title}
            >
              {video.info?.title}
            </h3>
            <span
              className="custom mt-1 inline-flex max-w-full items-center gap-1 truncate text-xs font-semibold text-on-surface-variant transition hover:text-secondary"
              onClick={goProfile}
            >
              <span className="truncate">{video.uploader?.name}</span>
              <span className="material-symbols-outlined filled text-[13px] text-secondary">verified</span>
            </span>
            <p className="mt-0.5 font-mono text-[11px] text-outline">
              {formatViews(video.stats?.view)} lượt xem{ago && ` • ${ago}`}
            </p>
          </div>

          <div
            onClick={(e) => {
              e.preventDefault();
              e.stopPropagation();
            }}
            className="-mr-1 flex h-8 w-8 shrink-0 items-center justify-center rounded-full text-outline opacity-100 transition hover:bg-surface-container-high hover:text-on-surface md:opacity-0 md:group-hover:opacity-100"
          >
            <VideoMenu video={video} />
          </div>
        </div>
      </Link>
    </motion.div>
  );
};

export default VideoCardLong;
