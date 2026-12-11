import React, { useState } from "react";
import { NavLink, useLocation } from "react-router-dom";
import { motion } from "motion/react";
import { springSnappy } from "../../utils/motion";
import { useLiveStreamsQuery } from "../../hooks/queries/usePlatformQueries";
import Modal from "../ui/Modal";
import ContactLinks from "./ContactLinks";

export default function Sidebar({ user }) {
  const location = useLocation();
  const [contactOpen, setContactOpen] = useState(false);
  const { data: liveSummary } = useLiveStreamsQuery();
  const activeLiveCount = liveSummary?.activeCount || 0;

  const navItems = [
    {
      to: "/main",
      label: "Khám phá",
      icon: "explore",
      iconColor: "text-secondary",
      match: (p) => p === "/" || p === "/main",
    },
    {
      to: "/live",
      label: "Trực tiếp",
      icon: "sensors",
      iconColor: "text-tertiary-container",
      isLive: true,
      match: (p) => p === "/live" || (p.startsWith("/live/") && !p.startsWith("/live/studio")),
    },
    {
      to: "/shorts",
      label: "V-Shorts",
      icon: "bolt",
      iconColor: "text-primary",
      match: (p) => p.startsWith("/shorts"),
    },
    {
      to: user?.id ? `/user/${user.id}` : "/login",
      label: "Kênh của tôi",
      icon: "person",
      iconColor: "text-tertiary",
      match: (p) => Boolean(user?.id) && p === `/user/${user.id}`,
    },
    {
      to: "/library",
      label: "Thư viện & Lưu trữ",
      icon: "video_library",
      iconColor: "text-on-surface-variant",
      match: (p) => p.startsWith("/library"),
    },
    {
      to: "/upload",
      label: "Tải lên",
      icon: "cloud_upload",
      iconColor: "text-secondary",
      match: (p) => p.startsWith("/upload"),
    },
    {
      to: "/studio",
      label: "Studio Sáng tạo",
      icon: "auto_awesome_mosaic",
      iconColor: "text-primary",
      match: (p) => p.startsWith("/studio"),
    },
    {
      to: user ? "/live/studio" : "/login",
      label: "Live Studio (OBS)",
      icon: "podcasts",
      iconColor: "text-tertiary-container",
      match: (p) => p.startsWith("/live/studio"),
    },
  ];

  return (
    <>
      <aside className="fixed bottom-0 left-0 top-16 z-40 hidden w-64 flex-col border-r border-outline-variant/20 bg-surface-container-low/85 px-4 py-6 backdrop-blur-2xl lg:flex">
        <div className="mb-3 px-3 text-[11px] font-mono uppercase tracking-[0.2em] text-outline">
          Khám phá Vortex
        </div>

        <nav className="flex flex-1 flex-col gap-1 overflow-y-auto no-scrollbar">
          {navItems.map((item) => {
            const active = item.match(location.pathname);
            return (
              <NavLink
                key={item.label}
                to={item.to}
                className={`group relative flex items-center gap-3.5 rounded-xl px-3.5 py-2.5 text-sm font-medium transition-colors ${
                  active
                    ? "text-on-surface"
                    : "text-on-surface-variant hover:bg-surface-container-high/55 hover:text-on-surface"
                }`}
              >
                {active && (
                  <motion.span
                    layoutId="vortex-sidebar-active"
                    transition={springSnappy}
                    className="absolute inset-0 -z-10 rounded-xl border border-primary/30 bg-gradient-to-r from-primary-container/25 via-primary-container/15 to-secondary/10 shadow-[0_0_20px_rgba(160,120,255,0.12)]"
                  />
                )}
                <span
                  className={`material-symbols-outlined text-[21px] transition-transform group-hover:scale-110 ${
                    active ? "filled text-primary" : item.iconColor
                  }`}
                >
                  {item.icon}
                </span>
                <span className="truncate">{item.label}</span>
                {item.isLive && (
                  <span className="ml-auto flex items-center gap-1.5">
                    {activeLiveCount > 0 ? (
                      <span className="rounded-full bg-tertiary-container px-2 py-0.5 font-mono text-[10px] font-bold text-white shadow-sm shadow-tertiary-container/40">
                        {activeLiveCount}
                      </span>
                    ) : (
                      <span className="live-dot h-2 w-2 rounded-full bg-tertiary-container" />
                    )}
                  </span>
                )}
              </NavLink>
            );
          })}
        </nav>

        {/* Bottom Promo & System Info */}
        <div className="mt-4 space-y-3 border-t border-outline-variant/20 pt-4">
          <NavLink
            to={user ? "/live/studio" : "/login"}
            className="block rounded-2xl border border-outline-variant/25 bg-surface-container/80 p-3.5 transition hover:border-secondary/40 hover:bg-surface-container-high/70"
          >
            <div className="mb-1.5 flex items-center gap-2">
              <span className="h-2 w-2 animate-pulse rounded-full bg-secondary shadow-[0_0_10px_rgba(76,215,246,0.9)]" />
              <span className="font-mono text-[11px] font-bold uppercase tracking-wider text-secondary">
                Phát sóng 4K · OBS
              </span>
            </div>
            <p className="text-[11px] leading-relaxed text-on-surface-variant">
              Phát trực tiếp Web-OBS đa cảnh, nén video FFmpeg tự động &amp; chat thời gian thực.
            </p>
          </NavLink>

          <div className="flex items-center justify-between px-2 font-mono text-[11px] text-outline">
            <button
              type="button"
              onClick={() => setContactOpen(true)}
              className="transition hover:text-on-surface"
            >
              Liên hệ
            </button>
            <NavLink to="/purchases" className="transition hover:text-on-surface">
              Giao dịch
            </NavLink>
            <span>• v2.4</span>
          </div>
        </div>
      </aside>

      {contactOpen && (
        <Modal
          modal={contactOpen}
          onClose={() => setContactOpen(false)}
          header="Liên hệ & Hỗ trợ VORTEX"
          body={<ContactLinks />}
        />
      )}
    </>
  );
}
