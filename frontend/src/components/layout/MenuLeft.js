import React, { useEffect, useState } from "react";
import { NavLink, Link } from "react-router-dom";
import { AnimatePresence, motion } from "motion/react";
import { drawerSlide } from "../../utils/motion";
import ContactLinks from "./ContactLinks";
import Modal from "../ui/Modal";
import UserAvatar from "../user/UserAvatar";
import { useDarkMode } from "../../utils/theme";

function MenuLeft({ open, onClose, user }) {
  const [isContactOpen, setIsContactOpen] = useState(false);
  const [dark, toggleDark] = useDarkMode();

  useEffect(() => {
    if (!open) return;
    document.body.style.overflow = "hidden";
    return () => {
      document.body.style.overflow = "";
    };
  }, [open]);

  const links = [
    { to: "/main", label: "Khám phá", icon: "explore", color: "text-secondary" },
    { to: "/live", label: "Trực tiếp (LIVE)", icon: "sensors", color: "text-tertiary-container", live: true },
    { to: "/shorts", label: "V-Shorts", icon: "bolt", color: "text-primary" },
    ...(user?.id ? [{ to: `/user/${user.id}`, label: "Kênh của tôi", icon: "person", color: "text-tertiary" }] : []),
    { to: "/library", label: "Thư viện & Lưu trữ", icon: "video_library", color: "text-on-surface-variant" },
    { to: "/upload", label: "Tải lên video", icon: "cloud_upload", color: "text-secondary" },
    { to: "/studio", label: "Studio Sáng tạo", icon: "auto_awesome_mosaic", color: "text-primary" },
    { to: user ? "/live/studio" : "/login", label: "Live Studio (OBS)", icon: "podcasts", color: "text-tertiary-container" },
  ];

  return (
    <>
      <AnimatePresence>
        {open && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.2 }}
            className="fixed inset-0 z-50 flex bg-black/70 backdrop-blur-sm lg:hidden"
            onClick={onClose}
          >
            <motion.div
              {...drawerSlide}
              className="relative z-50 flex h-full w-[285px] flex-col overflow-y-auto border-r border-outline-variant/25 bg-surface-container-low/95 px-4 pb-6 pt-5 text-on-surface shadow-2xl backdrop-blur-2xl"
              onClick={(e) => e.stopPropagation()}
            >
              <div className="mb-5 flex items-center justify-between">
                <span className="font-mono text-xs font-bold uppercase tracking-[0.2em] text-secondary">
                  VORTEX MENU
                </span>
                <button
                  type="button"
                  onClick={onClose}
                  className="flex h-8 w-8 items-center justify-center rounded-full bg-surface-container-high text-on-surface-variant hover:text-on-surface"
                >
                  <span className="material-symbols-outlined text-[18px]">close</span>
                </button>
              </div>

              {user ? (
                <Link
                  to={`/user/${user.id}`}
                  onClick={onClose}
                  className="mb-4 flex items-center gap-3 rounded-2xl border border-primary/25 bg-primary-container/10 p-3"
                >
                  <div className="rounded-full ring-2 ring-primary/40">
                    <UserAvatar src={user.avatar} name={user.username} size="h-10 w-10" />
                  </div>
                  <div className="min-w-0">
                    <p className="truncate text-sm font-bold text-on-surface">{user.username}</p>
                    <p className="text-[11px] text-secondary">Xem kênh của bạn →</p>
                  </div>
                </Link>
              ) : (
                <Link
                  to="/login"
                  onClick={onClose}
                  className="mb-4 w-full rounded-full bg-primary-container py-3 text-center text-sm font-bold text-on-primary-container shadow-lg shadow-primary-container/25"
                >
                  Đăng nhập VORTEX
                </Link>
              )}

              <nav className="flex flex-1 flex-col gap-1">
                {links.map((item) => (
                  <NavLink
                    key={item.to}
                    to={item.to}
                    onClick={onClose}
                    className={({ isActive }) =>
                      `flex items-center gap-3 rounded-xl px-3.5 py-2.5 text-sm font-medium transition ${
                        isActive
                          ? "border border-primary/30 bg-primary-container/20 text-on-surface"
                          : "text-on-surface-variant hover:bg-surface-container-high hover:text-on-surface"
                      }`
                    }
                  >
                    <span className={`material-symbols-outlined text-[20px] ${item.color}`}>{item.icon}</span>
                    <span>{item.label}</span>
                    {item.live && <span className="live-dot ml-auto h-2 w-2 rounded-full bg-tertiary-container" />}
                  </NavLink>
                ))}

                <button
                  type="button"
                  onClick={() => setIsContactOpen(true)}
                  className="flex items-center gap-3 rounded-xl px-3.5 py-2.5 text-left text-sm font-medium text-on-surface-variant transition hover:bg-surface-container-high hover:text-on-surface"
                >
                  <span className="material-symbols-outlined text-[20px]">support_agent</span>
                  <span>Liên hệ &amp; Hỗ trợ</span>
                </button>
              </nav>

              <div className="mt-4 border-t border-outline-variant/20 pt-4">
                <button
                  type="button"
                  role="switch"
                  aria-checked={dark}
                  onClick={toggleDark}
                  className="flex w-full items-center gap-3 rounded-xl border border-outline-variant/25 bg-surface-container/80 p-3 text-left transition hover:bg-surface-container-high"
                >
                  <span className="material-symbols-outlined text-[20px] text-primary">
                    {dark ? "dark_mode" : "light_mode"}
                  </span>
                  <span className="text-xs font-semibold">Giao diện tối (Obsidian)</span>
                  <span
                    className={`relative ml-auto flex h-5 w-10 shrink-0 items-center rounded-full transition-colors ${
                      dark ? "bg-primary-container" : "bg-outline-variant"
                    }`}
                  >
                    <span
                      className={`h-4 w-4 rounded-full bg-white shadow transition-transform ${
                        dark ? "translate-x-[22px]" : "translate-x-[2px]"
                      }`}
                    />
                  </span>
                </button>
              </div>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>

      {isContactOpen && (
        <Modal
          modal={isContactOpen}
          header="Liên hệ & Hỗ trợ VORTEX"
          body={<ContactLinks />}
          onClose={() => setIsContactOpen(false)}
        />
      )}
    </>
  );
}

export default MenuLeft;
