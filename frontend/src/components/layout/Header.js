import React, { useState, useEffect, useRef } from "react";
import { useNavigate, Link, useLocation } from "react-router-dom";
import { useForm, Controller } from "react-hook-form";
import { AnimatePresence, motion } from "motion/react";
import { fadeDown } from "../../utils/motion";
import MenuLeft from "./MenuLeft";
import ContactLinks from "./ContactLinks";
import "../../App.css";
import Modal from "../ui/Modal";
import { showSuccessAndWait } from "../../store/notificationActions";
import { useSelector, useDispatch } from "react-redux";
import { showLogout, clearLogout } from "../../store/notificationSlice";
import Notify from "../ui/Notify";
import UserAvatar from "../user/UserAvatar";
import { useDarkMode } from "../../utils/theme";
import {
  isPushAvailable,
  pushPermission,
  enablePush,
  syncPush,
  disablePush,
  onForegroundPush,
} from "../../utils/push";
import {
  useNotificationsQuery,
  useMarkNotificationReadMutation,
  useLiveStreamsQuery,
} from "../../hooks/queries/usePlatformQueries";
import { useUiStore } from "../../store/useUiStore";

const API_URL = process.env.REACT_APP_API_URL || "";

const VortexMark = () => (
  <span className="relative flex h-8 w-8 items-center justify-center rounded-xl bg-gradient-to-br from-primary-container via-secondary to-tertiary-container p-[1.5px] shadow-lg shadow-primary-container/25">
    <span className="flex h-full w-full items-center justify-center rounded-[10px] bg-surface-container-lowest">
      <svg viewBox="0 0 24 24" className="h-4 w-4" fill="none">
        <path
          d="M4 6.5L12 19L20 6.5"
          stroke="url(#vortex-grad)"
          strokeWidth="2.6"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
        <path
          d="M8.5 6.5L12 12L15.5 6.5"
          stroke="#4cd7f6"
          strokeWidth="2"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
        <defs>
          <linearGradient id="vortex-grad" x1="4" y1="6.5" x2="20" y2="19" gradientUnits="userSpaceOnUse">
            <stop stopColor="#d0bcff" />
            <stop offset="0.55" stopColor="#4cd7f6" />
            <stop offset="1" stopColor="#ff516a" />
          </linearGradient>
        </defs>
      </svg>
    </span>
  </span>
);

const Header = ({ LinkS, title, auth = false, user }) => {
  const dispatch = useDispatch();
  const location = useLocation();
  const addToast = useUiStore((s) => s.addToast);
  const { control, handleSubmit, setValue, watch } = useForm({ defaultValues: { search: "" } });
  const search = watch("search");

  const [isMenuOpen, setIsMenuOpen] = useState(false);
  const [isContactOpen, setIsContactOpen] = useState(false);
  const [showNotification, setShowNotification] = useState(false);
  const [dark, toggleDark] = useDarkMode();
  const [canEnablePush, setCanEnablePush] = useState(false);
  const [isUserMenuOpen, setIsUserMenuOpen] = useState(false);
  const [suggestions, setSuggestions] = useState([]);
  const [showSuggest, setShowSuggest] = useState(false);
  const userMenuTimer = useRef(null);
  const searchInputRef = useRef(null);
  const searchBoxRef = useRef(null);
  const notiRef = useRef(null);
  const navigate = useNavigate();
  const { logout } = useSelector((state) => state.notifications);

  const {
    data: notifications = [],
    refetch: refetchNotifications,
  } = useNotificationsQuery(user?.id, Boolean(user?.id));
  const markReadMutation = useMarkNotificationReadMutation(user?.id);
  const { data: liveSummary } = useLiveStreamsQuery();
  const activeLiveCount = liveSummary?.activeCount || 0;

  // ⌘K / Ctrl+K shortcut focuses global search
  useEffect(() => {
    const onKey = (e) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "k") {
        e.preventDefault();
        searchInputRef.current?.focus();
      }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, []);

  // Close notification & search suggestions on outside click
  useEffect(() => {
    const onDown = (e) => {
      if (showNotification && notiRef.current && !notiRef.current.contains(e.target)) {
        setShowNotification(false);
      }
      if (showSuggest && searchBoxRef.current && !searchBoxRef.current.contains(e.target)) {
        setShowSuggest(false);
      }
    };
    document.addEventListener("mousedown", onDown);
    return () => document.removeEventListener("mousedown", onDown);
  }, [showNotification, showSuggest]);

  // Debounced Fuzzy Search live suggestions
  useEffect(() => {
    const q = (search || "").trim();
    if (q.length < 1) {
      setSuggestions([]);
      return;
    }
    let cancelled = false;
    const timer = setTimeout(() => {
      fetch(`${API_URL}/api/search/suggest?q=${encodeURIComponent(q)}&limit=6`)
        .then((res) => (res.ok ? res.json() : { suggestions: [] }))
        .then((data) => {
          if (!cancelled) setSuggestions(Array.isArray(data.suggestions) ? data.suggestions : []);
        })
        .catch(() => {
          if (!cancelled) setSuggestions([]);
        });
    }, 200);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [search]);

  useEffect(() => {
    if (showNotification && user?.id) refetchNotifications();
  }, [showNotification, user?.id, refetchNotifications]);

  useEffect(() => {
    const proto = window.location.protocol === "https:" ? "wss:" : "ws:";
    const wsUrl = API_URL
      ? `${API_URL.replace(/^http/, "ws").replace(/\/$/, "")}/ws/video`
      : `${proto}//${window.location.host}/ws/video`;
    const ws = new WebSocket(wsUrl);

    const sendLogin = () => {
      if (user && ws.readyState === WebSocket.OPEN) {
        ws.send(JSON.stringify({ type: "LOGIN", data: user }));
      }
    };

    if (ws.readyState === WebSocket.OPEN) sendLogin();
    else ws.addEventListener("open", sendLogin, { once: true });

    ws.onmessage = (event) => {
      try {
        const data = JSON.parse(event.data);
        if (data.type === "LOGOUT_SUCCESS") dispatch(clearLogout());
      } catch {
        // ignore
      }
    };

    return () => ws.close();
  }, [user, dispatch]);

  const openUserMenu = () => {
    clearTimeout(userMenuTimer.current);
    setIsUserMenuOpen(true);
  };
  const closeUserMenu = (delay = 180) => {
    clearTimeout(userMenuTimer.current);
    userMenuTimer.current = setTimeout(() => setIsUserMenuOpen(false), delay);
  };
  useEffect(() => () => clearTimeout(userMenuTimer.current), []);

  const handleCloseContact = () => {
    setTimeout(() => {
      setIsContactOpen(false);
      document.body.style.overflow = "";
    }, 200);
  };

  const handleLogout = async () => {
    try {
      await disablePush();
      const res = await fetch(`${API_URL}/api/user/logout`, {
        method: "POST",
        credentials: "include",
      });
      if (res.ok) {
        await showSuccessAndWait("Đăng xuất thành công!", showLogout);
      } else {
        addToast({ title: "Lỗi", message: "Đăng xuất thất bại", type: "error" });
      }
    } catch (err) {
      console.error("Logout error:", err);
    }
  };

  const handleSearchSubmit = handleSubmit(({ search: q }) => {
    const query = q.trim();
    if (!query) return;
    setShowSuggest(false);
    navigate(`/search?result=${encodeURIComponent(query)}`);
  });

  useEffect(() => {
    const handleResize = () => {
      if (window.innerWidth >= 1024) setIsMenuOpen(false);
    };
    window.addEventListener("resize", handleResize);
    handleResize();
    return () => window.removeEventListener("resize", handleResize);
  }, []);

  useEffect(() => {
    if (!user?.id) {
      setCanEnablePush(false);
      return;
    }
    let active = true;
    syncPush();
    isPushAvailable().then((ok) => active && setCanEnablePush(ok && pushPermission() === "default"));

    const stopPush = onForegroundPush(({ title: pTitle, body, link }) => {
      refetchNotifications();
      addToast({ title: pTitle || "Thông báo mới", message: body, type: "info" });
      navigator.serviceWorker?.getRegistration("/").then((reg) =>
        reg?.showNotification(pTitle || "Thông báo mới", {
          body,
          icon: "/logo192.png",
          data: { link: link || "/" },
        })
      );
    });
    const onSwMessage = (e) => {
      if (e.data?.type === "push:navigate" && typeof e.data.link === "string") navigate(e.data.link);
    };
    navigator.serviceWorker?.addEventListener("message", onSwMessage);
    return () => {
      active = false;
      stopPush();
      navigator.serviceWorker?.removeEventListener("message", onSwMessage);
    };
  }, [user?.id, navigate, refetchNotifications, addToast]);

  const handleEnablePush = async () => {
    const ok = await enablePush();
    setCanEnablePush(!ok && pushPermission() === "default");
    if (!ok && pushPermission() === "denied") {
      addToast({
        title: "Thông báo bị chặn",
        message: "Hãy bật lại quyền thông báo trong cài đặt trình duyệt.",
        type: "error",
      });
    }
  };

  const handleMarkAsRead = (notiId) => {
    markReadMutation.mutate(notiId);
  };

  const unreadCount = Array.isArray(notifications)
    ? notifications.filter((n) => Number(n.is_read) === 0).length
    : 0;

  const quickChips = [
    { label: "Xu hướng", to: "/main", active: location.pathname === "/main" || location.pathname === "/" },
    { label: "LIVE", to: "/live", active: location.pathname.startsWith("/live"), live: true },
    { label: "V-Shorts", to: "/shorts", active: location.pathname.startsWith("/shorts") },
  ];

  return (
    <>
      <header className="glass-panel fixed left-0 right-0 top-0 z-50 flex h-16 items-center justify-between gap-3 border-b border-outline-variant/25 px-3 sm:px-6">
        {/* Left: Mobile drawer button + Brand */}
        <div className="flex shrink-0 items-center gap-2.5">
          <button
            type="button"
            className="flex h-9 w-9 items-center justify-center rounded-xl border border-outline-variant/30 bg-surface-container-high/70 text-on-surface transition hover:border-primary/40 hover:text-primary lg:hidden"
            onClick={() => setIsMenuOpen(!isMenuOpen)}
            aria-label="Mở menu điều hướng"
          >
            <span className="material-symbols-outlined text-[20px]">{isMenuOpen ? "close" : "menu"}</span>
          </button>

          <Link to="/main" className="group flex items-center gap-2.5">
            <motion.div whileHover={{ rotate: -6, scale: 1.05 }} whileTap={{ scale: 0.95 }}>
              <VortexMark />
            </motion.div>
            <span className="text-lg font-extrabold tracking-tight text-on-surface sm:text-xl">
              VORTEX
            </span>
          </Link>
        </div>

        {/* Center: Search Bar (⌘K) + Fuzzy Autocomplete + Quick Filter Pills */}
        <div className="flex min-w-0 flex-1 items-center justify-center gap-3 md:max-w-2xl">
          <div ref={searchBoxRef} className="relative w-full max-w-md">
            <form onSubmit={handleSearchSubmit} className="group relative w-full">
              <span className="material-symbols-outlined pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-[19px] text-outline transition-colors group-focus-within:text-secondary">
                search
              </span>
              <Controller
                name="search"
                control={control}
                render={({ field }) => (
                  <input
                    {...field}
                    ref={(el) => {
                      field.ref(el);
                      searchInputRef.current = el;
                    }}
                    onFocus={() => setShowSuggest(true)}
                    onKeyDown={(e) => {
                      if (e.key === "Escape") setShowSuggest(false);
                    }}
                    autoComplete="off"
                    type="text"
                    placeholder="Tìm video, tag, kênh (hỗ trợ không dấu, lỗi chính tả)..."
                    className="h-10 w-full rounded-full border border-outline-variant/30 bg-surface-container-high/75 pl-10 pr-14 text-sm text-on-surface placeholder:text-outline transition-all focus:border-secondary/60 focus:bg-surface-container-highest focus:ring-2 focus:ring-secondary/20"
                  />
                )}
              />
              {search.length > 0 ? (
                <button
                  type="button"
                  onClick={() => {
                    setValue("search", "");
                    setSuggestions([]);
                  }}
                  className="absolute right-3 top-1/2 -translate-y-1/2 text-outline transition hover:text-on-surface"
                  aria-label="Xóa từ khóa"
                >
                  <span className="material-symbols-outlined text-[18px]">close</span>
                </button>
              ) : (
                <kbd className="pointer-events-none absolute right-3 top-1/2 hidden -translate-y-1/2 rounded-md border border-outline-variant/30 bg-surface-container-highest px-1.5 py-0.5 font-mono text-[10px] text-outline sm:inline-block">
                  ⌘K
                </kbd>
              )}
            </form>

            {/* Live Fuzzy Search Suggestions */}
            <AnimatePresence>
              {showSuggest && search.trim().length > 0 && suggestions.length > 0 && (
                <motion.div
                  {...fadeDown}
                  className="absolute left-0 right-0 top-full z-50 mt-2 overflow-hidden rounded-2xl border border-outline-variant/30 bg-surface-container-low/95 p-1.5 shadow-2xl shadow-black/50 backdrop-blur-2xl"
                >
                  <div className="flex items-center justify-between px-3 py-1 font-mono text-[10px] uppercase tracking-wider text-secondary">
                    <span>Gợi ý Fuzzy Search</span>
                    <span>Enter để xem tất cả</span>
                  </div>
                  {suggestions.map((item, idx) => (
                    <button
                      key={`${item.type}-${item.url}-${idx}`}
                      type="button"
                      onClick={() => {
                        setShowSuggest(false);
                        navigate(item.url);
                      }}
                      className="flex w-full items-center gap-3 rounded-xl px-2.5 py-2 text-left transition hover:bg-surface-container-high"
                    >
                      {item.thumb ? (
                        <img
                          src={item.thumb}
                          alt=""
                          className="h-9 w-14 shrink-0 rounded-lg bg-surface-container-lowest object-cover"
                        />
                      ) : (
                        <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-secondary/15 text-secondary">
                          <span className="material-symbols-outlined text-[18px]">
                            {item.type === "tag" ? "tag" : "bolt"}
                          </span>
                        </span>
                      )}
                      <div className="min-w-0 flex-1">
                        <p className="truncate text-xs font-bold text-on-surface">{item.text}</p>
                        {item.sub && <p className="truncate text-[11px] text-outline">{item.sub}</p>}
                      </div>
                      <span className="rounded-md bg-surface-container px-1.5 py-0.5 font-mono text-[10px] uppercase text-outline">
                        {item.type === "tag" ? "Tag" : item.type === "short" ? "Short" : "Video"}
                      </span>
                    </button>
                  ))}
                </motion.div>
              )}
            </AnimatePresence>
          </div>

          {/* Quick Category Pills (xl+) */}
          <div className="hidden items-center gap-1.5 xl:flex">
            {quickChips.map((chip) => (
              <Link
                key={chip.label}
                to={chip.to}
                className={`inline-flex items-center gap-1.5 rounded-full px-3.5 py-1.5 text-xs font-semibold transition-all ${
                  chip.active
                    ? "bg-primary-container text-on-primary-container shadow-md shadow-primary-container/25"
                    : "border border-outline-variant/25 bg-surface-container-high/70 text-on-surface-variant hover:border-outline-variant/50 hover:text-on-surface"
                }`}
              >
                {chip.live && <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-tertiary-container" />}
                <span>{chip.label}</span>
                {chip.live && activeLiveCount > 0 && (
                  <span className="rounded-full bg-tertiary-container px-1.5 py-0.5 font-mono text-[9px] font-bold leading-none text-white">
                    {activeLiveCount}
                  </span>
                )}
              </Link>
            ))}
          </div>
        </div>

        {/* Right: Neon +Tải lên CTA, LIVE CTA, Theme, Notifications, Profile */}
        <div className="flex shrink-0 items-center gap-2 sm:gap-2.5">
          {/* Neon gradient-bordered Upload pill */}
          <motion.button
            type="button"
            whileHover={{ scale: 1.03 }}
            whileTap={{ scale: 0.96 }}
            onClick={() => navigate(user ? "/upload" : "/login")}
            className="hidden rounded-full bg-gradient-to-r from-secondary via-primary-container to-tertiary-container p-[1.5px] shadow-lg shadow-primary-container/20 transition hover:shadow-primary-container/40 sm:inline-flex"
            title="Tải video lên"
          >
            <span className="flex items-center gap-1.5 rounded-full bg-surface-container-lowest/95 px-3.5 py-1.5 text-xs font-bold text-on-surface transition hover:bg-surface-container/90">
              <span className="material-symbols-outlined text-[16px] text-secondary">add</span>
              <span>Tải lên</span>
            </span>
          </motion.button>

          {/* Compact Go Live pill */}
          <motion.button
            type="button"
            whileHover={{ scale: 1.03 }}
            whileTap={{ scale: 0.96 }}
            onClick={() => navigate(user ? "/live/studio" : "/login")}
            className="hidden h-9 items-center gap-1.5 rounded-full border border-tertiary-container/40 bg-tertiary-container/15 px-3 text-xs font-bold text-tertiary transition hover:bg-tertiary-container hover:text-white md:inline-flex"
            title="Mở Web-OBS Live Studio"
          >
            <span className="h-2 w-2 animate-pulse rounded-full bg-tertiary-container" />
            <span>Phát LIVE</span>
          </motion.button>

          {/* Dark / Light Toggle */}
          <motion.button
            type="button"
            whileTap={{ scale: 0.9, rotate: 18 }}
            onClick={toggleDark}
            className="flex h-9 w-9 items-center justify-center rounded-full border border-outline-variant/25 bg-surface-container-high/70 text-on-surface-variant transition hover:border-primary/40 hover:text-on-surface"
            title={dark ? "Chuyển sang giao diện sáng" : "Chuyển sang giao diện tối"}
            aria-label={dark ? "Chuyển sang giao diện sáng" : "Chuyển sang giao diện tối"}
          >
            <span className="material-symbols-outlined text-[19px]">
              {dark ? "light_mode" : "dark_mode"}
            </span>
          </motion.button>

          {/* Notification Bell */}
          <div className="relative" ref={notiRef}>
            <motion.button
              type="button"
              whileTap={{ scale: 0.92 }}
              onClick={() => setShowNotification(!showNotification)}
              className="relative flex h-9 w-9 items-center justify-center rounded-full border border-outline-variant/25 bg-surface-container-high/70 text-on-surface-variant transition hover:border-primary/40 hover:text-on-surface"
              title="Thông báo"
            >
              <span className="material-symbols-outlined text-[20px]">notifications</span>
              {unreadCount > 0 && (
                <span className="absolute -right-0.5 -top-0.5 flex h-4 min-w-[16px] items-center justify-center rounded-full bg-tertiary-container px-1 font-mono text-[10px] font-bold text-white shadow-md shadow-tertiary-container/50">
                  {unreadCount > 9 ? "9+" : unreadCount}
                </span>
              )}
            </motion.button>
            <AnimatePresence>
              {showNotification && (
                <motion.div {...fadeDown} className="absolute right-0 z-50 mt-2.5 w-[330px] sm:w-[360px]">
                  {canEnablePush && (
                    <button
                      type="button"
                      onClick={handleEnablePush}
                      className="mb-2 flex w-full items-center gap-2.5 rounded-2xl border border-secondary/35 bg-surface-container-high px-3.5 py-2.5 text-left text-xs font-semibold text-on-surface shadow-2xl transition hover:bg-secondary/15"
                    >
                      <span className="material-symbols-outlined text-[18px] text-secondary">notifications_active</span>
                      Bật thông báo đẩy để nhận tin cả khi đóng trang
                    </button>
                  )}
                  <Notify
                    noti={notifications}
                    onMarkRead={handleMarkAsRead}
                    onNavigate={() => setShowNotification(false)}
                  />
                </motion.div>
              )}
            </AnimatePresence>
          </div>

          {/* User Profile / Login */}
          {user ? (
            <div
              className="relative"
              onMouseEnter={openUserMenu}
              onMouseLeave={() => closeUserMenu()}
              onFocus={openUserMenu}
              onBlur={(e) => {
                if (!e.currentTarget.contains(e.relatedTarget)) closeUserMenu(0);
              }}
            >
              <motion.button
                type="button"
                whileTap={{ scale: 0.95 }}
                onClick={() => setIsUserMenuOpen((v) => !v)}
                aria-haspopup="menu"
                aria-expanded={isUserMenuOpen}
                className="flex items-center gap-2 rounded-full border border-primary/35 bg-surface-container-high/80 p-0.5 pr-2.5 text-xs font-semibold text-on-surface shadow-md transition hover:border-primary/70"
              >
                <div className="rounded-full ring-2 ring-primary/40">
                  <UserAvatar src={user.avatar} name={user.username} size="h-8 w-8" />
                </div>
                <span className="hidden max-w-[96px] truncate sm:inline">{user.username}</span>
                <span className="material-symbols-outlined hidden text-[16px] text-outline sm:inline">
                  expand_more
                </span>
              </motion.button>

              <AnimatePresence>
                {isUserMenuOpen && (
                  <motion.div {...fadeDown} className="absolute right-0 top-full z-50 w-56 pt-2">
                    <div
                      role="menu"
                      className="overflow-hidden rounded-2xl border border-outline-variant/30 bg-surface-container-low/95 p-1.5 shadow-2xl shadow-black/50 backdrop-blur-2xl"
                    >
                      <div className="mb-1 flex items-center gap-2.5 rounded-xl bg-surface-container/80 px-3 py-2">
                        <UserAvatar src={user.avatar} name={user.username} size="h-8 w-8" />
                        <div className="min-w-0">
                          <p className="truncate text-xs font-bold text-on-surface">{user.username}</p>
                          <p className="truncate font-mono text-[10px] text-secondary">@{user.username}</p>
                        </div>
                      </div>

                      <button
                        role="menuitem"
                        onClick={() => {
                          closeUserMenu(0);
                          navigate(`/user/${user.id}`);
                        }}
                        className="flex w-full items-center gap-2.5 rounded-xl px-3 py-2 text-left text-xs font-medium text-on-surface-variant transition hover:bg-surface-container-high hover:text-on-surface"
                      >
                        <span className="material-symbols-outlined text-[18px] text-primary">person</span>
                        Kênh của tôi
                      </button>
                      <button
                        role="menuitem"
                        onClick={() => {
                          closeUserMenu(0);
                          navigate("/live/studio");
                        }}
                        className="flex w-full items-center gap-2.5 rounded-xl px-3 py-2 text-left text-xs font-semibold text-tertiary transition hover:bg-tertiary-container/20"
                      >
                        <span className="material-symbols-outlined text-[18px] text-tertiary-container">podcasts</span>
                        Live Studio (Web-OBS)
                      </button>
                      <button
                        role="menuitem"
                        onClick={() => {
                          closeUserMenu(0);
                          navigate("/studio");
                        }}
                        className="flex w-full items-center gap-2.5 rounded-xl px-3 py-2 text-left text-xs font-medium text-on-surface-variant transition hover:bg-surface-container-high hover:text-on-surface"
                      >
                        <span className="material-symbols-outlined text-[18px] text-secondary">auto_awesome_mosaic</span>
                        Studio Sáng tạo
                      </button>
                      <button
                        role="menuitem"
                        onClick={() => {
                          closeUserMenu(0);
                          navigate("/purchases");
                        }}
                        className="flex w-full items-center gap-2.5 rounded-xl px-3 py-2 text-left text-xs font-medium text-on-surface-variant transition hover:bg-surface-container-high hover:text-on-surface"
                      >
                        <span className="material-symbols-outlined text-[18px]">receipt_long</span>
                        Giao dịch &amp; Hội viên
                      </button>
                      <button
                        role="menuitem"
                        onClick={() => {
                          closeUserMenu(0);
                          navigate("/change");
                        }}
                        className="flex w-full items-center gap-2.5 rounded-xl px-3 py-2 text-left text-xs font-medium text-on-surface-variant transition hover:bg-surface-container-high hover:text-on-surface"
                      >
                        <span className="material-symbols-outlined text-[18px]">tune</span>
                        Cài đặt kênh
                      </button>

                      <div className="my-1.5 border-t border-outline-variant/20" />

                      <button
                        role="menuitem"
                        onClick={() => {
                          closeUserMenu(0);
                          handleLogout();
                        }}
                        className="flex w-full items-center gap-2.5 rounded-xl px-3 py-2 text-left text-xs font-semibold text-tertiary-container transition hover:bg-tertiary-container hover:text-white"
                      >
                        <span className="material-symbols-outlined text-[18px]">logout</span>
                        Đăng xuất
                      </button>
                    </div>
                  </motion.div>
                )}
              </AnimatePresence>
            </div>
          ) : (
            <motion.button
              type="button"
              whileHover={{ scale: 1.03 }}
              whileTap={{ scale: 0.96 }}
              onClick={() => navigate("/login")}
              className="rounded-full bg-primary-container px-4 py-2 text-xs font-bold text-on-primary-container shadow-lg shadow-primary-container/25 transition hover:brightness-110"
            >
              Đăng nhập
            </motion.button>
          )}
        </div>
      </header>

      <MenuLeft
        LinkS={LinkS}
        title={title}
        open={isMenuOpen}
        onClose={() => setIsMenuOpen(false)}
        auth={auth}
        user={user}
      />

      {isContactOpen && (
        <Modal
          modal={isContactOpen}
          onClose={handleCloseContact}
          header="Liên hệ VORTEX"
          body={<ContactLinks />}
        />
      )}
      {logout && (
        <Modal
          modal={true}
          header={logout}
          footer="Xác nhận"
          notify={() => {
            dispatch(clearLogout());
            window.location.reload();
          }}
          overlayAction={() => {
            dispatch(clearLogout());
            window.location.reload();
          }}
        />
      )}
    </>
  );
};

export default Header;
