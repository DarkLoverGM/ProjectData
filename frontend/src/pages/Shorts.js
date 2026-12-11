import React, { useCallback, useEffect, useLayoutEffect, useRef, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import ShortPlayer from "../components/video/ShortPlayer";
import CommentSection from "../components/comment/Comment";

const API_URL = process.env.REACT_APP_API_URL || "";

function shuffle(array) {
  const arr = [...array];
  for (let i = arr.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [arr[i], arr[j]] = [arr[j], arr[i]];
  }
  return arr;
}

export default function Shorts() {
  const { id } = useParams();
  const navigate = useNavigate();
  const [shorts, setShorts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [activeIndex, setActiveIndex] = useState(0);
  // Trình duyệt chỉ cho autoplay khi tắt tiếng, người dùng tự bật lại
  const [muted, setMuted] = useState(true);
  const [showComments, setShowComments] = useState(false);
  const [seekRequest, setSeekRequest] = useState(null);
  const [feedHeight, setFeedHeight] = useState(600);
  const feedRef = useRef(null);
  const itemRefs = useRef([]);
  // Chỉ dùng id ban đầu để chọn short mở đầu; về sau id trên URL đi theo short đang xem
  const initialIdRef = useRef(id);

  // Feed cao vừa khít phần còn lại của màn hình (dưới header)
  useLayoutEffect(() => {
    const updateHeight = () => {
      const el = feedRef.current;
      if (!el) return;
      const top = el.getBoundingClientRect().top + window.scrollY;
      setFeedHeight(Math.max(480, window.innerHeight - top - 16));
    };
    updateHeight();
    window.addEventListener("resize", updateHeight);
    return () => window.removeEventListener("resize", updateHeight);
  }, [loading]);

  useEffect(() => {
    let cancelled = false;
    const load = async () => {
      setLoading(true);
      try {
        const res = await fetch(`${API_URL}/api/videos/all`, { credentials: "include" });
        if (!res.ok) throw new Error("Không tải được danh sách short");
        const data = await res.json();
        let list = Array.isArray(data.videos?.Short) ? data.videos.Short : [];

        // Short được mở bằng link lên đầu, còn lại xáo trộn
        const startId = initialIdRef.current;
        let first = startId ? list.find((v) => String(v.id) === String(startId)) : null;
        if (startId && !first) {
          const one = await fetch(`${API_URL}/api/videos/watch/short/${startId}`, { credentials: "include" });
          if (one.ok) first = (await one.json()).video;
        }
        const rest = shuffle(list.filter((v) => !first || String(v.id) !== String(first.id)));
        list = first ? [first, ...rest] : rest;

        if (cancelled) return;
        setShorts(list);
        setError(null);
      } catch (err) {
        if (!cancelled) setError(err.message);
      } finally {
        if (!cancelled) setLoading(false);
      }
    };
    load();
    return () => { cancelled = true; };
  }, []);

  // Theo dõi short nào đang chiếm phần lớn màn hình
  useEffect(() => {
    const root = feedRef.current;
    if (!root || shorts.length === 0) return;
    const observer = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          if (entry.isIntersecting) setActiveIndex(Number(entry.target.dataset.index));
        });
      },
      { root, threshold: 0.6 }
    );
    itemRefs.current.forEach((el) => el && observer.observe(el));
    return () => observer.disconnect();
  }, [shorts]);

  // Đồng bộ URL với short đang xem (để comment + chia sẻ link đúng video)
  const activeShort = shorts[activeIndex];
  useEffect(() => {
    if (!activeShort) return;
    if (String(activeShort.id) !== String(id)) {
      navigate(`/shorts/${activeShort.id}`, { replace: true });
    }
  }, [activeShort, id, navigate]);

  const scrollToIndex = useCallback(
    (index) => {
      if (index < 0 || index >= shorts.length) return;
      itemRefs.current[index]?.scrollIntoView({ behavior: "smooth", block: "start" });
    },
    [shorts.length]
  );

  // Phím tắt: ↑/↓ chuyển short, M bật/tắt tiếng, C mở bình luận
  useEffect(() => {
    const onKey = (e) => {
      const tag = e.target.tagName;
      if (tag === "INPUT" || tag === "TEXTAREA" || e.target.isContentEditable) return;
      if (e.key === "ArrowDown") {
        e.preventDefault();
        scrollToIndex(activeIndex + 1);
      } else if (e.key === "ArrowUp") {
        e.preventDefault();
        scrollToIndex(activeIndex - 1);
      } else if (e.key === "m" || e.key === "M") {
        setMuted((m) => !m);
      } else if (e.key === "c" || e.key === "C") {
        setShowComments((s) => !s);
      }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [activeIndex, scrollToIndex]);

  if (loading)
    return (
      <div className="flex min-h-[600px] flex-col items-center justify-center">
        <div className="h-11 w-11 animate-spin rounded-full border-4 border-fg/20 border-t-red-500"></div>
        <p className="mt-4 text-sm text-fg-2">Đang tải shorts...</p>
      </div>
    );

  if (error)
    return (
      <p className="mt-10 rounded-lg border border-red-400/30 bg-red-500/10 p-6 text-center text-red-700 dark-mode:text-red-200">
        Lỗi: {error}
      </p>
    );

  if (shorts.length === 0)
    return (
      <div className="mt-10 rounded-lg border border-fg/10 bg-fg/[0.04] p-8 text-center text-fg-2">
        <i className="fa-solid fa-bolt mb-3 text-3xl text-blue-600 dark-mode:text-blue-300"></i>
        <p>Chưa có short nào.</p>
        <Link to="/upload" className="mt-4 inline-block rounded-full bg-red-500 px-5 py-2 text-sm font-semibold text-white hover:bg-red-600">
          Đăng short đầu tiên
        </Link>
      </div>
    );

  return (
    <div className="flex justify-center gap-4" style={{ height: feedHeight }}>
      {/* Feed cuộn dọc, mỗi lần dừng đúng 1 short */}
      <div
        ref={feedRef}
        className="h-full w-full max-w-[520px] snap-y snap-mandatory overflow-y-auto overscroll-contain no-scrollbar"
      >
        {shorts.map((video, index) => (
          <section
            key={video.id}
            ref={(el) => (itemRefs.current[index] = el)}
            data-index={index}
            className="h-full snap-start snap-always py-2"
          >
            <ShortPlayer
              video={video}
              active={index === activeIndex}
              nearby={Math.abs(index - activeIndex) <= 1}
              muted={muted}
              onToggleMute={() => setMuted((m) => !m)}
              commentsOpen={showComments}
              onToggleComments={() => setShowComments((s) => !s)}
              seekRequest={index === activeIndex ? seekRequest : null}
            />
          </section>
        ))}
      </div>

      {/* Nút lên/xuống trên desktop */}
      <div className="hidden flex-col justify-center gap-3 md:flex">
        <button
          type="button"
          onClick={() => scrollToIndex(activeIndex - 1)}
          disabled={activeIndex === 0}
          title="Short trước (↑)"
          className="flex h-11 w-11 items-center justify-center rounded-full bg-fg/10 text-fg transition hover:bg-fg/20 disabled:opacity-30"
        >
          <i className="fa-solid fa-arrow-up"></i>
        </button>
        <button
          type="button"
          onClick={() => scrollToIndex(activeIndex + 1)}
          disabled={activeIndex >= shorts.length - 1}
          title="Short tiếp theo (↓)"
          className="flex h-11 w-11 items-center justify-center rounded-full bg-fg/10 text-fg transition hover:bg-fg/20 disabled:opacity-30"
        >
          <i className="fa-solid fa-arrow-down"></i>
        </button>
      </div>

      {/* Bình luận: panel bên phải trên desktop, bottom sheet trên mobile */}
      {showComments && activeShort && (
        <>
          <div className="fixed inset-0 z-40 bg-black/50 lg:hidden" onClick={() => setShowComments(false)}></div>
          <aside className="fixed inset-x-0 bottom-0 z-50 max-h-[75vh] overflow-y-auto rounded-t-2xl border border-fg/10 bg-surface-2 shadow-2xl lg:static lg:z-auto lg:max-h-none lg:w-[380px] lg:flex-shrink-0 lg:self-center lg:rounded-lg lg:bg-fg/[0.05]">
            <div className="flex items-center justify-between px-4 pt-3">
              <span className="mx-auto h-1 w-10 rounded-full bg-fg/20 lg:hidden"></span>
              <button
                type="button"
                onClick={() => setShowComments(false)}
                title="Đóng"
                className="ml-auto flex h-8 w-8 items-center justify-center rounded-full text-fg-2 hover:bg-fg/10 hover:text-fg"
              >
                <i className="fa-solid fa-xmark"></i>
              </button>
            </div>
            <CommentSection
              key={activeShort.id}
              onClickTime={(time) => setSeekRequest({ time, at: Date.now() })}
            />
          </aside>
        </>
      )}
    </div>
  );
}
