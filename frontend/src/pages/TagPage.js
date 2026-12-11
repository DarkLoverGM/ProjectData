import { useEffect, useState } from "react";
import { useParams } from "react-router-dom";
import Videomain from "../components/video/VideoMain";
import VideoList from "../components/video/VideoList";
import { PopularTags } from "../components/tag/TagChips";

const API_URL = process.env.REACT_APP_API_URL || "";

const Tag = () => {
  const { slug } = useParams();
  const [tag, setTag] = useState(null);
  const [videoTag, setVideoTag] = useState([]);
  const [videoSTag, setVideoSTag] = useState([]);
  const [loading, setLoading] = useState(true);
  const [notFound, setNotFound] = useState(false);

  useEffect(() => {
    let cancelled = false;
    async function fetchData() {
      setLoading(true);
      setNotFound(false);
      try {
        const res = await fetch(`${API_URL}/api/tag/${encodeURIComponent(slug)}`);
        if (res.status === 404) {
          if (!cancelled) {
            setNotFound(true);
            setTag(null);
            setVideoTag([]);
            setVideoSTag([]);
          }
          return;
        }
        if (!res.ok) throw new Error(`HTTP error! status: ${res.status}`);

        const data = await res.json();
        if (cancelled) return;
        setTag(data.tag);
        setVideoTag(Array.isArray(data?.main) ? data.main : []);
        setVideoSTag(Array.isArray(data?.short) ? data.short : []);
      } catch (err) {
        console.error("Fetch error:", err);
        if (!cancelled) {
          setVideoTag([]);
          setVideoSTag([]);
        }
      } finally {
        if (!cancelled) setLoading(false);
      }
    }
    fetchData();
    return () => { cancelled = true; };
  }, [slug]);

  const total = videoTag.length + videoSTag.length;

  return (
    <div className="space-y-5">
      <div className="rounded-lg border border-fg/10 bg-fg/[0.05] p-5 shadow-xl shadow-black/20">
        <p className="text-xs font-semibold uppercase tracking-[0.18em] text-emerald-600 dark-mode:text-emerald-300">Tag</p>
        <h1 className="mt-1 text-2xl font-bold text-fg">#{tag?.name || slug}</h1>
        {!loading && !notFound && <p className="mt-2 text-sm text-fg-3">{total} video</p>}
      </div>

      {loading ? (
        <div className="flex justify-center py-10">
          <div className="h-10 w-10 animate-spin rounded-full border-4 border-fg/20 border-t-red-500"></div>
        </div>
      ) : total === 0 ? (
        <p className="rounded-lg border border-fg/10 bg-fg/[0.04] p-6 text-center text-fg-3">
          {notFound ? "Tag này không tồn tại." : "Không có video nào cho tag này."}
        </p>
      ) : (
        <div className="space-y-6">
          {videoTag.length > 0 && <Videomain videos={videoTag} randomize />}
          {videoSTag.length > 0 && <VideoList videos={videoSTag} randomize />}
        </div>
      )}

      <div>
        <h2 className="mb-3 text-sm font-semibold text-fg-2">Tag khác</h2>
        <PopularTags exclude={tag?.slug || slug} />
      </div>
    </div>
  );
};

export default Tag;
