import React, { useEffect, useState } from "react";
import { Link } from "react-router-dom";

const API_URL = process.env.REACT_APP_API_URL || "";

/** Danh sách tag dạng #tag, bấm vào mở trang /tag/:slug */
export default function TagChips({ tags, variant = "default", className = "" }) {
  if (!Array.isArray(tags) || tags.length === 0) return null;

  const chipClass =
    variant === "overlay"
      ? "font-mono text-xs font-semibold text-secondary drop-shadow hover:text-white hover:underline"
      : "rounded-full border border-outline-variant/25 bg-surface-container-low/80 px-3 py-1 font-mono text-[11px] font-medium text-secondary transition hover:border-secondary/60 hover:bg-secondary/15";

  return (
    <div className={`flex flex-wrap gap-2 ${className}`}>
      {tags.map((tag) => (
        <Link key={tag.slug || tag.name} to={`/tag/${tag.slug || tag.name}`} className={chipClass} onClick={(e) => e.stopPropagation()}>
          #{tag.name}
        </Link>
      ))}
    </div>
  );
}

/** Tag được dùng nhiều nhất, tự tải từ /api/tag. `exclude` = slug không muốn hiện. */
export function PopularTags({ limit = 15, exclude, className = "" }) {
  const [tags, setTags] = useState([]);

  useEffect(() => {
    fetch(`${API_URL}/api/tag?limit=${limit}`)
      .then((res) => (res.ok ? res.json() : { tags: [] }))
      .then((data) => setTags(data.tags || []))
      .catch(() => setTags([]));
  }, [limit]);

  return <TagChips tags={tags.filter((t) => t.slug !== exclude)} className={className} />;
}
