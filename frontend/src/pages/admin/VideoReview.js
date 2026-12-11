import React, { useEffect, useRef, useState } from "react";
import { useParams } from "react-router-dom";
import CustomVideoPlayer from "../../components/video/CustomVideo";

const API_URL = process.env.REACT_APP_API_URL || "";

// Origin của trang admin đang nhúng iframe này (server/admin). Lấy từ referrer thay vì API_URL
// vì admin có thể được mở qua host khác (vd. IP LAN) mà API_URL vẫn là localhost.
// Cookie đăng nhập là SameSite=lax nên trang lạ nhúng iframe cũng không lấy được dữ liệu video.
const ADMIN_ORIGIN = (() => {
  try { return new URL(document.referrer || API_URL || window.location.origin).origin; } catch { return window.location.origin; }
})();

/**
 * Player để admin xem video trước khi duyệt / chặn (route /review/:videoId, không có header của site).
 * - Lấy video qua /api/admin/videos/:id nên xem được cả video đang bị ẩn, chỉ admin mới gọi được
 * - Không tính lượt xem (countView=false)
 * - Gửi thời điểm đang xem cho trang admin ({ type: 'review:time', t }) để ghi mốc vi phạm,
 *   nhận { type: 'review:seek', t } để tua tới mốc đã ghi
 */
export default function VideoReview() {
  const { videoId } = useParams();
  const [video, setVideo] = useState(null);
  const [error, setError] = useState(null);
  const boxRef = useRef(null);

  useEffect(() => {
    let cancelled = false;
    setVideo(null);
    setError(null);
    fetch(`${API_URL}/api/admin/videos/${encodeURIComponent(videoId)}`, { credentials: "include" })
      .then(async (res) => {
        const data = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(res.status === 403 ? "Chỉ admin mới xem được trang này" : data.message || data.error || `Lỗi ${res.status}`);
        return data;
      })
      .then((data) => { if (!cancelled) setVideo(data); })
      .catch((err) => { if (!cancelled) setError(err.message); });
    return () => { cancelled = true; };
  }, [videoId]);

  // Đồng bộ thời gian với trang admin
  useEffect(() => {
    if (!video || window.parent === window) return;
    const el = boxRef.current?.querySelector("video");
    if (!el) return;

    let last = -1;
    const onTime = () => {
      const t = Math.floor(el.currentTime);
      if (t === last) return;
      last = t;
      window.parent.postMessage({ type: "review:time", t, duration: el.duration || 0 }, ADMIN_ORIGIN);
    };
    const onMessage = (e) => {
      if (e.origin !== ADMIN_ORIGIN || e.data?.type !== "review:seek") return;
      const t = Number(e.data.t);
      if (Number.isFinite(t)) el.currentTime = t;
    };
    el.addEventListener("timeupdate", onTime);
    el.addEventListener("seeked", onTime);
    window.addEventListener("message", onMessage);
    return () => {
      el.removeEventListener("timeupdate", onTime);
      el.removeEventListener("seeked", onTime);
      window.removeEventListener("message", onMessage);
    };
  }, [video]);

  if (error) {
    return <div className="grid min-h-screen place-items-center bg-black p-4 text-center text-sm text-rose-300">{error}</div>;
  }
  if (!video) {
    return <div className="grid min-h-screen place-items-center bg-black text-sm text-gray-400">Đang tải video…</div>;
  }
  if (!video.src) {
    return <div className="grid min-h-screen place-items-center bg-black text-sm text-gray-400">Video này không có file để phát</div>;
  }

  return (
    <div ref={boxRef} className="grid min-h-screen place-items-center bg-black">
      <div className="w-full">
        <CustomVideoPlayer
          key={video.id}
          id={video.id}
          src={video.src}
          title={video.title}
          slug={video.slug}
          poster={video.thumbnail}
          autoPlay={false}
          autoRotate={false}
          floating={false}
          speciallist={video.speciallist}
          countView={false}
        />
      </div>
    </div>
  );
}
