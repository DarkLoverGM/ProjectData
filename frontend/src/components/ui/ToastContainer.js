import React from "react";
import { AnimatePresence, motion } from "motion/react";
import { useUiStore } from "../../store/useUiStore";

const TONE = {
  success: "border-emerald-500/35 bg-emerald-500/15 text-emerald-700 dark-mode:text-emerald-200",
  error: "border-red-500/35 bg-red-500/15 text-red-700 dark-mode:text-red-200",
  live: "border-rose-500/40 bg-rose-500/15 text-rose-700 dark-mode:text-rose-200",
  info: "border-fg/15 bg-surface-2/95 text-fg",
};

const ICON = {
  success: "fa-circle-check text-emerald-500",
  error: "fa-circle-exclamation text-red-500",
  live: "fa-tower-broadcast text-rose-500",
  info: "fa-circle-info text-blue-500",
};

export default function ToastContainer() {
  const toasts = useUiStore((s) => s.toasts);
  const dismissToast = useUiStore((s) => s.dismissToast);

  return (
    <div className="pointer-events-none fixed bottom-4 right-4 z-[90] flex w-full max-w-sm flex-col gap-2 px-3 sm:px-0">
      <AnimatePresence mode="popLayout">
        {toasts.map((t) => (
          <motion.div
            key={t.id}
            layout
            initial={{ opacity: 0, y: 20, scale: 0.94 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, x: 40, scale: 0.94 }}
            transition={{ type: "spring", stiffness: 400, damping: 30 }}
            className={`pointer-events-auto flex items-start gap-3 rounded-2xl border px-4 py-3 shadow-2xl backdrop-blur-xl ${
              TONE[t.type] || TONE.info
            }`}
          >
            <i className={`fa-solid mt-0.5 text-base ${ICON[t.type] || ICON.info}`} />
            <div className="min-w-0 flex-1">
              {t.title && <p className="text-sm font-semibold leading-tight">{t.title}</p>}
              {t.message && <p className="mt-0.5 text-xs opacity-85">{t.message}</p>}
            </div>
            <button
              type="button"
              onClick={() => dismissToast(t.id)}
              className="rounded-full p-1 text-xs opacity-60 transition hover:opacity-100"
              aria-label="Đóng thông báo"
            >
              <i className="fa-solid fa-xmark" />
            </button>
          </motion.div>
        ))}
      </AnimatePresence>
    </div>
  );
}
