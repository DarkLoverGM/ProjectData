import React, { useState, useEffect, useMemo, useRef } from "react";
import { useParams, useNavigate, Link } from "react-router-dom";
import { useDispatch, useSelector } from "react-redux";
import { useForm, Controller } from "react-hook-form";

import Modal from "../components/ui/Modal";
import "../App.css";
import Dropdown from "../components/ui/SelectValue";
import UserAvatar from "../components/user/UserAvatar";
import VideoCardLong, { formatViews, timeAgo } from "../components/video/VideoCardLong";
import VideoCard from "../components/video/VideoCard";
import { BANNER_FALLBACK } from "../components/user/BannerPicker";
import { AnimatePresence, motion } from "motion/react";
import { springSnappy, swap } from "../utils/motion";
import MembershipButton from "../components/payment/MembershipButton";

import {
  showSuccess,
  showError,
  showReport,
  clearSuccess,
  clearError,
  clearReport,
} from "../store/notificationSlice";

const API_URL = process.env.REACT_APP_API_URL || "";

const SORTS = [
  { key: "newest", label: "Mới nhất", icon: "schedule" },
  { key: "popular", label: "Phổ biến nhất", icon: "trending_up" },
  { key: "oldest", label: "Cũ nhất", icon: "history" },
];

const sortVideos = (list, sort) => {
  const time = (v) => new Date(v.info?.uploadedAt).getTime() || 0;
  const sorted = [...list];
  if (sort === "popular") sorted.sort((a, b) => (b.stats?.view || 0) - (a.stats?.view || 0));
  else if (sort === "oldest") sorted.sort((a, b) => time(a) - time(b));
  else sorted.sort((a, b) => time(b) - time(a));
  return sorted;
};

function MetricCard({ label, value, sub, icon, accent }) {
  return (
    <div className="flex items-center justify-between gap-3 rounded-2xl border border-outline-variant/25 bg-surface-container-low/85 p-4 backdrop-blur-xl transition hover:border-outline-variant/45">
      <div className="min-w-0">
        <p className="font-mono text-[10px] font-semibold uppercase tracking-[0.16em] text-outline">
          {label}
        </p>
        <div className="mt-1 flex items-baseline gap-2">
          <p className="truncate font-mono text-2xl font-extrabold text-on-surface">{value}</p>
          {sub && <span className="font-mono text-[11px] font-semibold text-secondary">{sub}</span>}
        </div>
      </div>
      <span
        className={`flex h-11 w-11 shrink-0 items-center justify-center rounded-2xl border ${accent}`}
      >
        <span className="material-symbols-outlined text-[22px]">{icon}</span>
      </span>
    </div>
  );
}

function ProfileSkeleton() {
  return (
    <div className="animate-pulse space-y-6">
      <div className="h-[260px] w-full bg-surface-container-low sm:h-[340px]" />
      <div className="space-y-6 px-4 sm:px-8">
        <div className="-mt-20 h-36 rounded-3xl bg-surface-container" />
        <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
          {Array.from({ length: 4 }).map((_, i) => (
            <div key={i} className="h-24 rounded-2xl bg-surface-container-low" />
          ))}
        </div>
        <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-4">
          {Array.from({ length: 4 }).map((_, i) => (
            <div key={i} className="aspect-video rounded-3xl bg-surface-container-low" />
          ))}
        </div>
      </div>
    </div>
  );
}

function EmptyState({ icon, title, children }) {
  return (
    <div className="flex flex-col items-center justify-center rounded-3xl border border-dashed border-outline-variant/35 bg-surface-container-low/60 px-6 py-16 text-center">
      <span className="mb-3 flex h-14 w-14 items-center justify-center rounded-2xl bg-surface-container-high text-outline">
        <span className="material-symbols-outlined text-[28px]">{icon}</span>
      </span>
      <p className="text-base font-bold text-on-surface">{title}</p>
      {children && <div className="mt-1.5 text-xs text-on-surface-variant">{children}</div>}
    </div>
  );
}

export default function UserProfile() {
  const { id } = useParams();
  const navigate = useNavigate();
  const dispatch = useDispatch();
  const { success, error, report } = useSelector((state) => state.notifications);

  const [userData, setUserData] = useState(null);
  const [viewer, setViewer] = useState(null);
  const [loading, setLoading] = useState(true);

  const [block, setBlock] = useState(false);
  const [follow, setFollow] = useState(false);
  const [followBusy, setFollowBusy] = useState(false);
  const [count, setCount] = useState(0);

  const [tab, setTab] = useState("featured"); // featured | videos | shorts
  const [sort, setSort] = useState("newest");
  const [channelQuery, setChannelQuery] = useState("");
  const [menuOpen, setMenuOpen] = useState(false);
  const menuRef = useRef(null);

  const reportForm = useForm({ defaultValues: { reason: null, detail: "" } });
  const isOwner = viewer?.id === id;

  useEffect(() => {
    const fetchUserInfo = async () => {
      try {
        const res = await fetch(`${API_URL}/api/user/userinfo`, {
          method: "GET",
          credentials: "include",
        });
        if (!res.ok) {
          setViewer(null);
          return;
        }
        const data = await res.json();
        setViewer(data);
        setBlock(data.blockedUsers?.includes(id) || false);
        setFollow(data.following?.includes(id) || false);
      } catch (err) {
        console.error("fetchUserInfo error:", err);
      }
    };
    fetchUserInfo();
  }, [id]);

  useEffect(() => {
    const fetchUserData = async () => {
      setLoading(true);
      setTab("featured");
      setChannelQuery("");
      try {
        const res = await fetch(`${API_URL}/api/user/userdata/${id}`, {
          method: "GET",
          credentials: "include",
        });
        if (!res.ok) throw new Error("Không tìm thấy thông tin kênh");
        const data = await res.json();
        setUserData(data);
        setCount(data.followersCount || 0);
      } catch (err) {
        setUserData(null);
        dispatch(showError(err.message));
      } finally {
        setLoading(false);
      }
    };
    fetchUserData();
  }, [id, dispatch]);

  useEffect(() => {
    if (!menuOpen) return;
    const onDown = (e) => {
      if (menuRef.current && !menuRef.current.contains(e.target)) setMenuOpen(false);
    };
    const onKey = (e) => e.key === "Escape" && setMenuOpen(false);
    document.addEventListener("mousedown", onDown);
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("mousedown", onDown);
      document.removeEventListener("keydown", onKey);
    };
  }, [menuOpen]);

  const { longVideos, shorts, totalViews, pinnedVideo } = useMemo(() => {
    const list = (userData?.videos || []).map((v) => ({
      ...v,
      uploader: {
        ...v.uploader,
        user_id: userData.id,
        name: userData.username,
        avatar: userData.avatar,
      },
    }));
    const longs = list.filter((v) => v.video_group !== "short");
    const sh = list.filter((v) => v.video_group === "short");
    const top = [...longs].sort((a, b) => (Number(b.stats?.view) || 0) - (Number(a.stats?.view) || 0))[0] || null;
    return {
      longVideos: longs,
      shorts: sh,
      totalViews: list.reduce((sum, v) => sum + (Number(v.stats?.view) || 0), 0),
      pinnedVideo: top,
    };
  }, [userData]);

  const shownVideos = useMemo(() => {
    const base = tab === "shorts" ? shorts : longVideos;
    const q = channelQuery.trim().toLowerCase();
    const filtered = q
      ? base.filter((v) => (v.info?.title || "").toLowerCase().includes(q))
      : base;
    return sortVideos(filtered, sort);
  }, [tab, sort, shorts, longVideos, channelQuery]);

  const requireLogin = () => {
    if (viewer) return true;
    navigate("/login");
    return false;
  };

  const toggleBlock = async () => {
    if (!requireLogin()) return;
    const next = !block;
    try {
      const res = await fetch(`${API_URL}/api/user/block/${id}`, {
        method: next ? "POST" : "DELETE",
        credentials: "include",
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) throw new Error(data.message || "Thao tác thất bại, vui lòng đăng nhập lại");
      setBlock(next);
      dispatch(showSuccess(data.message));
    } catch (err) {
      dispatch(showError(err.message));
    }
  };

  const toggleFollow = async () => {
    if (!requireLogin() || followBusy) return;
    const next = !follow;
    setFollowBusy(true);
    try {
      const res = await fetch(`${API_URL}/api/follow/${userData.id}`, {
        method: next ? "POST" : "DELETE",
        credentials: "include",
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        throw new Error(
          data.message || data.error || `${next ? "Follow" : "Unfollow"} thất bại! Vui lòng đăng nhập lại.`
        );
      }
      setFollow(next);
      setCount((prev) => Math.max(prev + (next ? 1 : -1), 0));
    } catch (err) {
      dispatch(showError(err.message));
    } finally {
      setFollowBusy(false);
    }
  };

  const copyLink = async () => {
    setMenuOpen(false);
    try {
      await navigator.clipboard.writeText(window.location.href);
      dispatch(showSuccess("Đã sao chép liên kết kênh sáng tạo"));
    } catch {
      dispatch(showError("Không sao chép được liên kết"));
    }
  };

  const reportInvalid = (errors) => dispatch(showError(errors.reason.message));

  const submitReport = async ({ reason, detail }) => {
    try {
      const res = await fetch(`${API_URL}/api/user/report/${id}`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        credentials: "include",
        body: JSON.stringify({ reason, detail }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) throw new Error(data.message || "Gửi báo cáo thất bại, vui lòng đăng nhập lại");
      dispatch(showSuccess(data.message));
      dispatch(clearReport());
      reportForm.reset();
    } catch (err) {
      dispatch(showError(err.message));
    }
  };

  const tabs = [
    { key: "featured", label: "Nổi bật", icon: "auto_awesome" },
    { key: "videos", label: `Tất cả Video (${longVideos.length})`, icon: "movie" },
    { key: "shorts", label: `V-Shorts (${shorts.length})`, icon: "bolt" },
  ];

  const menuItemClass =
    "flex w-full items-center gap-2.5 rounded-xl px-3 py-2 text-left text-xs font-medium transition";

  const renderVideos = () => {
    const isShorts = tab === "shorts";
    if (shownVideos.length === 0) {
      return (
        <EmptyState
          icon={isShorts ? "bolt" : "movie"}
          title={isShorts ? "Chưa có V-Shorts nào" : "Chưa có video nào"}
        >
          {isOwner ? (
            <Link
              to="/upload"
              className="mt-4 inline-flex items-center gap-2 rounded-full bg-primary-container px-5 py-2.5 text-xs font-bold text-on-primary-container shadow-lg shadow-primary-container/25 transition hover:brightness-110"
            >
              <span className="material-symbols-outlined text-[16px]">cloud_upload</span>
              Đăng tác phẩm đầu tiên
            </Link>
          ) : (
            "Nhà sáng tạo này chưa xuất bản nội dung ở mục này."
          )}
        </EmptyState>
      );
    }

    if (isShorts) {
      return (
        <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
          {shownVideos.map((v, i) => (
            <VideoCard key={v.id} video={v} index={i} />
          ))}
        </div>
      );
    }

    return (
      <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
        {shownVideos.map((v, i) => (
          <VideoCardLong key={v.id} video={v} index={i} />
        ))}
      </div>
    );
  };

  return (
    <>
      {loading ? (
        <ProfileSkeleton />
      ) : !userData ? (
        <div className="px-4 py-12 sm:px-8">
          <EmptyState icon="person_off" title="Không tìm thấy kênh sáng tạo">
            <Link to="/main" className="mt-2 inline-block font-semibold text-secondary hover:underline">
              ← Quay về trang Khám phá
            </Link>
          </EmptyState>
        </div>
      ) : (
        <div className="space-y-8">
          {/* 1. FULL-BLEED PARALLAX BANNER */}
          <div className="relative h-[220px] w-full overflow-hidden sm:h-[300px] lg:h-[350px]">
            {userData.banner ? (
              <img
                src={userData.banner}
                alt=""
                aria-hidden="true"
                onError={(e) => (e.target.style.display = "none")}
                className="h-full w-full object-cover"
              />
            ) : (
              <>
                {userData.avatar && (
                  <img
                    src={userData.avatar}
                    alt=""
                    aria-hidden="true"
                    onError={(e) => (e.target.style.display = "none")}
                    className="h-full w-full scale-125 object-cover opacity-50 blur-2xl"
                  />
                )}
                <div className={`absolute inset-0 ${BANNER_FALLBACK} opacity-75`} />
              </>
            )}
            <div className="absolute inset-0 bg-gradient-to-t from-surface via-surface/45 to-black/20" />
            <div className="absolute inset-0 bg-gradient-to-r from-surface/70 via-transparent to-surface/40" />

            {isOwner && (
              <Link
                to="/change"
                className="absolute right-4 top-4 inline-flex items-center gap-1.5 rounded-full border border-white/20 bg-black/55 px-4 py-2 text-xs font-semibold text-white backdrop-blur-md transition hover:bg-black/75 sm:right-8 sm:top-6"
              >
                <span className="material-symbols-outlined text-[16px]">photo_camera</span>
                <span>{userData.banner ? "Đổi ảnh bìa" : "Thêm ảnh bìa"}</span>
              </Link>
            )}
          </div>

          {/* 2. OVERLAPPING CREATOR SHOWCASE + METRICS + CONTENT */}
          <div className="relative z-10 -mt-20 space-y-8 px-4 sm:px-6 lg:px-8">
            {/* Creator Showcase Glass Bar */}
            <section className="rounded-3xl border border-outline-variant/25 bg-surface-container-low/85 p-5 shadow-2xl shadow-black/35 backdrop-blur-2xl sm:p-6">
              <div className="flex flex-col gap-5 lg:flex-row lg:items-center lg:justify-between">
                <div className="flex flex-col items-center gap-4 text-center sm:flex-row sm:text-left">
                  <div className="shrink-0 rounded-full bg-gradient-to-tr from-primary-container via-secondary to-tertiary-container p-[2.5px] shadow-xl shadow-primary-container/25">
                    <div className="rounded-full bg-surface-container-lowest p-1">
                      <UserAvatar
                        src={userData.avatar}
                        name={userData.username}
                        size="h-24 w-24 sm:h-28 sm:w-28"
                        text="text-4xl"
                      />
                    </div>
                  </div>

                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center justify-center gap-2 sm:justify-start">
                      <h1 className="truncate text-2xl font-extrabold tracking-tight text-on-surface sm:text-3xl">
                        {userData.username}
                      </h1>
                      <span className="material-symbols-outlined filled text-[22px] text-secondary">
                        verified
                      </span>
                    </div>
                    <p className="mt-1 font-mono text-xs text-secondary">
                      @{userData.username?.toLowerCase().replace(/\s+/g, "_")}_vortex
                    </p>
                    <p className="mt-2 max-w-xl text-xs leading-relaxed text-on-surface-variant sm:text-sm">
                      Nhà sáng tạo nội dung trên hệ sinh thái VORTEX — chia sẻ video chất lượng cao, V-Shorts và các phiên phát trực tiếp Web-OBS.
                    </p>
                  </div>
                </div>

                {/* Action CTAs */}
                <div className="flex flex-wrap items-center justify-center gap-2.5 lg:justify-end">
                  {isOwner ? (
                    <>
                      <Link
                        to="/change"
                        className="inline-flex items-center gap-1.5 rounded-full border border-outline-variant/35 bg-surface-container-high px-4 py-2.5 text-xs font-bold text-on-surface transition hover:border-primary/40"
                      >
                        <span className="material-symbols-outlined text-[16px]">edit</span>
                        Chỉnh sửa kênh
                      </Link>
                      <Link
                        to="/studio"
                        className="inline-flex items-center gap-1.5 rounded-full border border-outline-variant/35 bg-surface-container-high px-4 py-2.5 text-xs font-bold text-on-surface transition hover:border-secondary/50 hover:text-secondary"
                      >
                        <span className="material-symbols-outlined text-[16px]">auto_awesome_mosaic</span>
                        Studio
                      </Link>
                      <Link
                        to="/upload"
                        className="inline-flex items-center gap-1.5 rounded-full bg-primary-container px-5 py-2.5 text-xs font-bold text-on-primary-container shadow-lg shadow-primary-container/25 transition hover:brightness-110"
                      >
                        <span className="material-symbols-outlined text-[16px]">cloud_upload</span>
                        Đăng video
                      </Link>
                    </>
                  ) : (
                    <button
                      type="button"
                      onClick={toggleFollow}
                      disabled={followBusy}
                      className={`inline-flex min-w-[145px] items-center justify-center gap-2 rounded-full px-5 py-2.5 text-xs font-bold transition disabled:opacity-60 ${
                        follow
                          ? "border border-outline-variant/40 bg-surface-container-high text-on-surface hover:border-primary/40"
                          : "bg-primary-container text-on-primary-container shadow-lg shadow-primary-container/30 hover:brightness-110"
                      }`}
                    >
                      <span className="material-symbols-outlined text-[18px]">
                        {follow ? "notifications_active" : "person_add"}
                      </span>
                      {follow ? "Đang theo dõi" : "Theo dõi kênh"}
                    </button>
                  )}

                  <MembershipButton channelId={id} user={viewer} />

                  <div className="relative" ref={menuRef}>
                    <button
                      type="button"
                      onClick={() => setMenuOpen((o) => !o)}
                      aria-haspopup="menu"
                      aria-expanded={menuOpen}
                      aria-label="Tuỳ chọn khác"
                      className="flex h-10 w-10 items-center justify-center rounded-full border border-outline-variant/35 bg-surface-container-high text-on-surface-variant transition hover:border-primary/40 hover:text-on-surface"
                    >
                      <span className="material-symbols-outlined text-[20px]">more_horiz</span>
                    </button>
                    {menuOpen && (
                      <div
                        role="menu"
                        className="absolute right-0 top-full z-30 mt-2 w-60 rounded-2xl border border-outline-variant/30 bg-surface-container-low/95 p-1.5 shadow-2xl shadow-black/50 backdrop-blur-xl"
                      >
                        <button
                          role="menuitem"
                          onClick={copyLink}
                          className={`${menuItemClass} text-on-surface-variant hover:bg-surface-container-high hover:text-on-surface`}
                        >
                          <span className="material-symbols-outlined text-[18px]">link</span>
                          Sao chép liên kết kênh
                        </button>
                        {!isOwner && (
                          <>
                            <button
                              role="menuitem"
                              onClick={() => {
                                setMenuOpen(false);
                                toggleBlock();
                              }}
                              className={`${menuItemClass} text-on-surface-variant hover:bg-surface-container-high hover:text-on-surface`}
                            >
                              <span className="material-symbols-outlined text-[18px]">
                                {block ? "visibility" : "visibility_off"}
                              </span>
                              {block ? "Đề xuất lại kênh này" : "Không đề xuất kênh này"}
                            </button>
                            <button
                              role="menuitem"
                              onClick={() => {
                                setMenuOpen(false);
                                if (requireLogin()) dispatch(showReport());
                              }}
                              className={`${menuItemClass} text-tertiary-container hover:bg-tertiary-container/15`}
                            >
                              <span className="material-symbols-outlined text-[18px]">flag</span>
                              Báo cáo người dùng
                            </button>
                          </>
                        )}
                      </div>
                    )}
                  </div>
                </div>
              </div>
            </section>

            {/* 3. 4-CARD TELEMETRY METRICS RIBBON */}
            <section className="grid grid-cols-2 gap-4 lg:grid-cols-4">
              <MetricCard
                label="Người theo dõi"
                value={formatViews(count)}
                icon="group"
                accent="border-primary/30 bg-primary-container/15 text-primary"
              />
              <MetricCard
                label="Tổng lượt xem"
                value={formatViews(totalViews)}
                icon="visibility"
                accent="border-secondary/30 bg-secondary/15 text-secondary"
              />
              <MetricCard
                label="Kho tác phẩm"
                value={`${longVideos.length + shorts.length}`}
                sub="Phim"
                icon="movie"
                accent="border-tertiary-container/30 bg-tertiary-container/15 text-tertiary-container"
              />
              <MetricCard
                label="Định dạng"
                value={`${longVideos.length} / ${shorts.length}`}
                sub="Dài · Short"
                icon="trending_up"
                accent="border-secondary/30 bg-secondary/15 text-secondary"
              />
            </section>

            {/* 4. DYNAMIC TABS + IN-CHANNEL SEARCH */}
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div className="no-scrollbar flex items-center gap-2 overflow-x-auto pb-1" role="tablist">
                {tabs.map((t) => {
                  const active = tab === t.key;
                  return (
                    <button
                      key={t.key}
                      type="button"
                      role="tab"
                      aria-selected={active}
                      onClick={() => setTab(t.key)}
                      className={`relative flex shrink-0 items-center gap-2 rounded-full px-4 py-2 text-xs font-bold transition sm:text-sm ${
                        active
                          ? "text-on-primary-container"
                          : "border border-outline-variant/25 bg-surface-container-low/80 text-on-surface-variant hover:border-outline-variant/50 hover:text-on-surface"
                      }`}
                    >
                      {active && (
                        <motion.span
                          layoutId="vortex-profile-tab"
                          transition={springSnappy}
                          className="absolute inset-0 -z-0 rounded-full bg-gradient-to-r from-primary-container to-secondary shadow-lg shadow-primary-container/25"
                        />
                      )}
                      <span className="material-symbols-outlined relative z-10 text-[17px]">{t.icon}</span>
                      <span className="relative z-10">{t.label}</span>
                    </button>
                  );
                })}
              </div>

              <div className="flex flex-wrap items-center gap-2">
                <div className="relative w-48 sm:w-56">
                  <span className="material-symbols-outlined pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-[16px] text-outline">
                    search
                  </span>
                  <input
                    type="text"
                    value={channelQuery}
                    onChange={(e) => setChannelQuery(e.target.value)}
                    placeholder="Tìm trong kênh..."
                    className="h-9 w-full rounded-full border border-outline-variant/30 bg-surface-container-low pl-9 pr-3 text-xs text-on-surface placeholder:text-outline focus:border-secondary/60"
                  />
                </div>

                <div className="flex gap-1 rounded-full border border-outline-variant/25 bg-surface-container-low p-1">
                  {SORTS.map((s) => (
                    <button
                      key={s.key}
                      type="button"
                      onClick={() => setSort(s.key)}
                      aria-pressed={sort === s.key}
                      className={`rounded-full px-3 py-1 text-xs font-semibold transition ${
                        sort === s.key
                          ? "bg-primary-container text-on-primary-container"
                          : "text-on-surface-variant hover:text-on-surface"
                      }`}
                    >
                      {s.label}
                    </button>
                  ))}
                </div>
              </div>
            </div>

            {/* 5. PINNED MASTERPIECE HERO CARD (on Nổi bật tab) */}
            {tab === "featured" && pinnedVideo && !channelQuery && (
              <section className="overflow-hidden rounded-3xl border border-outline-variant/25 bg-surface-container-low/85 p-5 shadow-xl sm:p-6">
                <div className="grid grid-cols-1 items-center gap-6 lg:grid-cols-12">
                  <Link
                    to={`/watch/${pinnedVideo.info?.slug}/${pinnedVideo.id}`}
                    className="group relative aspect-video overflow-hidden rounded-2xl bg-surface-container-lowest lg:col-span-7"
                  >
                    <img
                      src={pinnedVideo.media?.thumb || "/thumb/default.jpg"}
                      alt={pinnedVideo.info?.title}
                      onError={(e) => {
                        e.target.src = "/thumb/default.jpg";
                      }}
                      className="h-full w-full object-cover transition duration-700 group-hover:scale-105"
                    />
                    <div className="absolute inset-0 flex items-center justify-center bg-black/25 transition group-hover:bg-black/40">
                      <span className="flex h-16 w-16 items-center justify-center rounded-full bg-primary-container/95 text-on-primary-container shadow-2xl shadow-primary-container/50 transition group-hover:scale-110">
                        <span className="material-symbols-outlined filled text-[34px]">play_arrow</span>
                      </span>
                    </div>
                  </Link>

                  <div className="space-y-4 lg:col-span-5">
                    <span className="inline-flex items-center gap-1.5 rounded-full border border-tertiary-container/35 bg-tertiary-container/15 px-3 py-1 font-mono text-[11px] font-bold uppercase tracking-wider text-tertiary">
                      <span className="material-symbols-outlined text-[15px]">workspace_premium</span>
                      Tác phẩm tiêu biểu của kênh
                    </span>

                    <h2 className="text-2xl font-extrabold leading-tight text-on-surface">
                      {pinnedVideo.info?.title}
                    </h2>

                    <div className="flex flex-wrap items-center gap-3 font-mono text-xs text-outline">
                      <span className="font-semibold text-secondary">
                        {formatViews(pinnedVideo.stats?.view)} lượt xem
                      </span>
                      <span>•</span>
                      <span>{timeAgo(pinnedVideo.info?.uploadedAt) || "Gần đây"}</span>
                    </div>

                    <p className="line-clamp-3 text-sm leading-relaxed text-on-surface-variant">
                      {pinnedVideo.info?.description ||
                        "Tác phẩm có lượt xem cao nhất trên kênh sáng tạo này. Bấm xem ngay trên trình phát Vortex Theater."}
                    </p>

                    <div className="flex flex-wrap items-center gap-3 pt-1">
                      <Link
                        to={`/watch/${pinnedVideo.info?.slug}/${pinnedVideo.id}`}
                        className="inline-flex items-center gap-2 rounded-full bg-primary-container px-6 py-2.5 text-sm font-bold text-on-primary-container shadow-lg shadow-primary-container/30 transition hover:brightness-110"
                      >
                        <span className="material-symbols-outlined filled text-[20px]">play_circle</span>
                        Xem tác phẩm ngay
                      </Link>
                      <button
                        type="button"
                        onClick={copyLink}
                        className="inline-flex h-10 w-10 items-center justify-center rounded-full border border-outline-variant/35 bg-surface-container-high text-on-surface-variant transition hover:text-on-surface"
                        title="Chia sẻ kênh"
                      >
                        <span className="material-symbols-outlined text-[18px]">share</span>
                      </button>
                    </div>
                  </div>
                </div>
              </section>
            )}

            {/* 6. CREATIVE GALLERY GRID */}
            <section className="space-y-4">
              <div>
                <p className="font-mono text-[11px] font-bold uppercase tracking-[0.2em] text-secondary">
                  • Danh mục tuyển chọn
                </p>
                <h2 className="text-xl font-extrabold text-on-surface sm:text-2xl">
                  {tab === "shorts" ? "Kho V-Shorts Sáng Tạo" : "Lưới Tác Phẩm Sáng Tạo"}
                </h2>
              </div>

              <AnimatePresence mode="wait" initial={false}>
                <motion.div key={`${tab}-${sort}-${channelQuery}`} {...swap}>
                  {renderVideos()}
                </motion.div>
              </AnimatePresence>
            </section>
          </div>
        </div>
      )}

      {success && <Modal modal={true} onClose={() => dispatch(clearSuccess())} header={success} />}

      {report && (
        <Modal
          modal={true}
          onClose={() => {
            dispatch(clearReport());
            reportForm.reset();
          }}
          header="Báo cáo người dùng"
          body={
            <form
              className="flex flex-col gap-3 text-left"
              onSubmit={reportForm.handleSubmit(submitReport, reportInvalid)}
            >
              <label className="text-xs font-bold uppercase tracking-wider text-on-surface-variant">
                Lý do báo cáo
              </label>
              <Controller
                name="reason"
                control={reportForm.control}
                rules={{ required: "Vui lòng chọn lý do báo cáo" }}
                render={({ field }) => (
                  <Dropdown
                    options={[
                      { label: "Spam", value: "spam" },
                      { label: "Nội dung phản cảm", value: "inappropriate" },
                      { label: "Xúc phạm hoặc công kích cá nhân", value: "insult or personal attack" },
                      { label: "Lừa đảo", value: "Scam" },
                    ]}
                    placeholder="Chọn lý do"
                    onSelect={field.onChange}
                  />
                )}
              />
              <textarea
                className="h-28 w-full resize-none rounded-2xl border border-outline-variant/30 bg-surface-container-high p-3 text-sm text-on-surface outline-none transition placeholder:text-outline focus:border-primary"
                placeholder="Mô tả chi tiết..."
                {...reportForm.register("detail")}
              />
              <button
                type="submit"
                disabled={reportForm.formState.isSubmitting}
                className="mt-1 rounded-full bg-tertiary-container px-5 py-2.5 text-sm font-bold text-white shadow-lg transition hover:brightness-110 disabled:opacity-60"
              >
                Gửi báo cáo
              </button>
            </form>
          }
        />
      )}

      {error && <Modal modal={true} onClose={() => dispatch(clearError())} header={error} />}
    </>
  );
}
