import React, { useState, useEffect } from "react";
import { useNavigate } from "react-router-dom";
import VideoCardLong from "../components/video/VideoCardLong";
import VideoCard from "../components/video/VideoCard";
import SkeletonVideoCard from "../components/ui/SkeletonLong";
import '../App.css';
import Modal from "../components/ui/Modal";
import { AnimatePresence, motion } from "motion/react";
import { listItem } from "../utils/motion";
import { showError, clearError } from "../store/notificationSlice";
import { useSelector, useDispatch } from "react-redux";

const API_URL = process.env.REACT_APP_API_URL || "";
// Video bị bỏ khỏi thư viện: thu nhỏ rồi biến mất, các video còn lại trượt vào chỗ trống (layout)
const REMOVED = { opacity: 0, scale: 0.9, transition: { duration: 0.2 } };
// Trượt vào chỗ trống ngay, không chờ delay lần lượt của listItem
const item = (i) => {
  const preset = listItem(i);
  return { ...preset, transition: { ...preset.transition, layout: { duration: 0.25, ease: "easeOut" } } };
};

function RemoveButton({ onClick }) {
  return (
    <button
      onClick={onClick}
      title="Xoá khỏi thư viện"
      className="absolute left-3 top-3 z-10 flex h-8 w-8 items-center justify-center rounded-full bg-black/70 text-gray-300 opacity-100 backdrop-blur-sm transition hover:bg-red-500 hover:text-white md:opacity-0 md:group-hover/lib:opacity-100"
    >
      <i className="fa-solid fa-trash text-xs"></i>
    </button>
  );
}

export default function Library() {
  const navigate = useNavigate();
  const dispatch = useDispatch();
  const { error } = useSelector((state) => state.notifications);

  const [authorized, setAuthorized] = useState(true);
  const [videoMain, setVideoMain] = useState([]);
  const [videoShort, setVideoShort] = useState([]);
  const [loading, setLoading] = useState(true);
  const [fetchError, setFetchError] = useState(null);

  useEffect(() => {
    let cancelled = false;
    fetch(`${API_URL}/api/videos/library`, {
      method: "GET",
      credentials: "include",
    })
      .then((res) => {
        if (res.status === 401 || res.status === 403) {
          if (!cancelled) setAuthorized(false);
          return null;
        }
        if (!res.ok) throw new Error("Không thể tải thư viện");
        return res.json();
      })
      .then((data) => {
        if (cancelled || !data) return;
        setVideoMain(data.Main || []);
        setVideoShort(data.Short || []);
      })
      .catch((err) => {
        console.error("Can't Fetch", err);
        if (!cancelled) setFetchError(err.message);
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => { cancelled = true; };
  }, []);

  useEffect(() => {
    if (!loading && !authorized) {
      dispatch(showError("Bạn cần đăng nhập để xem thư viện."));
    }
  }, [loading, authorized, dispatch]);

  useEffect(() => {
    document.body.style.overflow = error ? "hidden" : "";
    return () => {
      document.body.style.overflow = "";
    };
  }, [error]);

  const handleRemove = (videoId) => async (e) => {
    e.preventDefault();
    e.stopPropagation();
    const prevMain = videoMain;
    const prevShort = videoShort;
    setVideoMain((list) => list.filter((v) => v.id !== videoId));
    setVideoShort((list) => list.filter((v) => v.id !== videoId));
    try {
      const res = await fetch(`${API_URL}/api/videos/library/${videoId}`, {
        method: "DELETE",
        credentials: "include",
      });
      if (!res.ok) throw new Error("Xoá thất bại");
    } catch (err) {
      console.error("Remove from library error:", err);
      setVideoMain(prevMain);
      setVideoShort(prevShort);
    }
  };

  const total = videoMain.length + videoShort.length;

  return (
    <>
      {authorized ? (
        <div className="space-y-6">
          <div className="rounded-lg border border-fg/10 bg-fg/[0.05] p-5 shadow-xl shadow-black/20">
            <p className="text-xs font-semibold uppercase tracking-[0.18em] text-red-600 dark-mode:text-red-300">Library</p>
            <h1 className="mt-1 text-2xl font-bold text-fg">Video đã lưu</h1>
            <p className="mt-2 text-sm text-fg-3">
              {loading ? "Đang tải..." : `${total} video trong thư viện`}
            </p>
          </div>

          {loading ? (
            <div className="-mx-2 grid gap-x-2 gap-y-4 md:grid-cols-2 lg:grid-cols-3">
              {Array.from({ length: 6 }).map((_, i) => (
                <SkeletonVideoCard key={i} />
              ))}
            </div>
          ) : fetchError ? (
            <p className="rounded-lg border border-red-400/30 bg-red-500/10 p-6 text-center text-red-700 dark-mode:text-red-200">
              Lỗi: {fetchError}
            </p>
          ) : total === 0 ? (
            <div className="flex h-[45vh] flex-col items-center justify-center gap-4 text-center">
              <span className="rounded-lg border border-fg/10 bg-fg/[0.04] p-6 text-2xl text-fg-2">
                Chưa có video nào trong thư viện
              </span>
              <p className="text-sm text-fg-4">
                Bấm nút <i className="fa-solid fa-bookmark mx-1"></i> Lưu ở trang xem video để thêm vào đây.
              </p>
            </div>
          ) : (
            <div className="space-y-8">
              {videoMain.length > 0 && (
                <section className="space-y-3">
                  <h2 className="text-lg font-semibold text-fg">Video ({videoMain.length})</h2>
                  <div className="-mx-2 grid gap-x-2 gap-y-4 md:grid-cols-2 lg:grid-cols-3">
                    <AnimatePresence>
                    {videoMain.map((video, i) => (
                      <motion.div key={video.id} layout {...item(i)} exit={REMOVED} className="group/lib relative">
                        <RemoveButton onClick={handleRemove(video.id)} />
                        <VideoCardLong video={video} list="library" disableReveal />
                      </motion.div>
                    ))}
                    </AnimatePresence>
                  </div>
                </section>
              )}
              {videoShort.length > 0 && (
                <section className="space-y-3">
                  <h2 className="text-lg font-semibold text-fg">Shorts ({videoShort.length})</h2>
                  <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
                    <AnimatePresence>
                    {videoShort.map((video, i) => (
                      <motion.div key={video.id} layout {...item(i)} exit={REMOVED} className="group/lib relative">
                        <RemoveButton onClick={handleRemove(video.id)} />
                        <VideoCard video={video} disableReveal />
                      </motion.div>
                    ))}
                    </AnimatePresence>
                  </div>
                </section>
              )}
            </div>
          )}
        </div>
      ) : (
        <div className="flex h-[45vh] items-center justify-center">
          <p className="rounded-lg border border-fg/10 bg-fg/[0.06] p-6 text-center text-xl text-fg-2">Bạn cần đăng nhập để xem thư viện</p>
        </div>
      )}
      {error && (
        <Modal
          modal={true}
          header={"Please login to see library!"}
          footer={"Go to login!"}
          notify={() => {
            dispatch(clearError());
            navigate("/login");
          }}
          overlayAction={() => {
            dispatch(clearError());
          }}
        />
      )}
    </>
  );
}
