import { useEffect, useState } from "react";
import { Link, useLocation } from "react-router-dom";
import Videomain from "../components/video/VideoMain";
import VideoCard from "../components/video/VideoCard";

const API_URL = process.env.REACT_APP_API_URL || "";

export default function SearchPage() {
  const location = useLocation();
  const [mainVideos, setMainVideos] = useState([]);
  const [shortVideos, setShortVideos] = useState([]);
  const [loading, setLoading] = useState(false);

  const params = new URLSearchParams(location.search);
  const query = params.get("result") || "";

  useEffect(() => {
    if (!query.trim()) {
      setMainVideos([]);
      setShortVideos([]);
      return;
    }

    let cancelled = false;
    setLoading(true);
    fetch(`${API_URL}/api/search?q=${encodeURIComponent(query)}`, { credentials: "include" })
      .then((res) => res.json())
      .then((data) => {
        if (!cancelled && data.success) {
          setMainVideos(data.main || []);
          setShortVideos(data.short || []);
        }
      })
      .catch((err) => console.error("Search error:", err))
      .finally(() => {
        if (!cancelled) setLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [query]);

  const totalResults = mainVideos.length + shortVideos.length;

  return (
    <div className="space-y-7">
      <div className="rounded-3xl border border-outline-variant/25 bg-surface-container-low/85 p-6 shadow-xl backdrop-blur-xl">
        <div className="flex flex-wrap items-center gap-2">
          <span className="inline-flex items-center gap-1.5 rounded-full border border-secondary/35 bg-secondary/15 px-3 py-0.5 font-mono text-[11px] font-bold uppercase tracking-wider text-secondary">
            <span className="material-symbols-outlined text-[14px]">auto_awesome</span>
            Fuzzy Search · Không dấu &amp; Chịu lỗi chính tả
          </span>
        </div>
        <h1 className="mt-2.5 text-2xl font-extrabold text-on-surface sm:text-3xl">
          Kết quả cho: <span className="vortex-gradient-text">“{query}”</span>
        </h1>
        <p className="mt-1.5 font-mono text-xs text-outline">
          {loading
            ? "Đang chấm điểm độ khớp..."
            : `${totalResults} kết quả phù hợp (${mainVideos.length} video dài · ${shortVideos.length} V-Shorts)`}
        </p>
      </div>

      {loading ? (
        <div className="grid gap-5 md:grid-cols-2 lg:grid-cols-3">
          {Array.from({ length: 6 }).map((_, i) => (
            <div key={i} className="aspect-video animate-pulse rounded-3xl bg-surface-container-low" />
          ))}
        </div>
      ) : totalResults === 0 ? (
        <div className="flex flex-col items-center justify-center rounded-3xl border border-dashed border-outline-variant/35 bg-surface-container-low/60 px-6 py-16 text-center">
          <span className="material-symbols-outlined mb-3 text-4xl text-outline">search_off</span>
          <p className="text-base font-bold text-on-surface">Không tìm thấy video phù hợp với “{query}”</p>
          <p className="mt-1 text-xs text-on-surface-variant">
            Thử từ khóa ngắn hơn, tên kênh hoặc gõ <code className="text-secondary">random</code> để khám phá ngẫu nhiên.
          </p>
          <Link
            to="/main"
            className="mt-4 inline-flex items-center gap-2 rounded-full bg-primary-container px-5 py-2 text-xs font-bold text-on-primary-container"
          >
            Về trang Khám phá
          </Link>
        </div>
      ) : (
        <div className="space-y-8">
          {mainVideos.length > 0 && (
            <section className="space-y-4">
              <h2 className="text-lg font-extrabold text-on-surface">Video dài ({mainVideos.length})</h2>
              <Videomain videos={mainVideos} />
            </section>
          )}

          {shortVideos.length > 0 && (
            <section className="space-y-4">
              <h2 className="text-lg font-extrabold text-on-surface">V-Shorts ({shortVideos.length})</h2>
              <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
                {shortVideos.map((v, i) => (
                  <VideoCard key={v.id} video={v} index={i} />
                ))}
              </div>
            </section>
          )}
        </div>
      )}
    </div>
  );
}
