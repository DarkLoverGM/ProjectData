import React, { useEffect, useCallback } from "react";
import { AnimatePresence, motion } from "motion/react";
import useBodyLock from "../../hooks/useBodyLock";
import { fadeDown } from "../../utils/motion";

export default function Modal({
  onClose,
  modal,
  header,
  body,
  footer,
  choose,
  notify,
  overlayAction,
  type = "default",
}) {
  useBodyLock(modal);

  const zIndexMap = {
    default: 9999,
    menu: 10000,
    error: 10010,
    success: 10010,
  };
  const z = zIndexMap[type] || 9999;

  // Hiệu ứng đóng do AnimatePresence lo khi parent tắt `modal`
  const closeWithAnimation = useCallback(
    (callback) => {
      if (callback) callback();
      if (onClose) onClose();
    },
    [onClose]
  );

  // Đóng bằng phím Esc
  useEffect(() => {
    if (!modal) return;
    const onKeyDown = (e) => {
      if (e.key === "Escape") closeWithAnimation(overlayAction);
    };
    document.addEventListener("keydown", onKeyDown);
    return () => document.removeEventListener("keydown", onKeyDown);
  }, [modal, overlayAction, closeWithAnimation]);

  return (
    <AnimatePresence>
    {modal && (
    <motion.div
      {...fadeDown}
      className="fixed inset-0 flex items-center justify-center bg-black/70 p-4 backdrop-blur-sm"
      style={{ zIndex: z }}
      onClick={() => closeWithAnimation(overlayAction)}
    >
      <div
        className="relative w-full max-w-[320px] rounded-2xl border border-fg/10 bg-surface-2 p-5 text-fg shadow-2xl shadow-black/60 md:max-w-[400px]"
        onClick={(e) => e.stopPropagation()}
        role="dialog"
        aria-modal="true"
      >
        {/* Header */}
        <div className={`flex items-center ${body ? "mb-3" : ""}`}>
          <h2 className="w-full text-center text-[22px] font-bold leading-snug text-fg">
            {header}
          </h2>
          {onClose && (
            <button
              type="button"
              aria-label="Đóng"
              className="absolute -top-3 -right-3 flex h-8 w-8 items-center justify-center rounded-full bg-red-500 text-white shadow-lg shadow-red-500/25 transition hover:bg-red-600"
              onClick={() => closeWithAnimation()}
            >
              <i className="fa-solid fa-xmark"></i>
            </button>
          )}
        </div>

        {/* Body */}
        {Array.isArray(body) ? (
          body.map((item, index) => (
            <div
              key={index}
              className="mb-2 text-[15px] leading-relaxed text-fg-2 md:text-[16px]"
            >
              {item}
            </div>
          ))
        ) : (
          <div className="mb-2 text-[15px] leading-relaxed text-fg-2 md:text-[16px]">
            {body}
          </div>
        )}

        {/* Footer: nhiều lựa chọn (Yes/No) */}
        {Array.isArray(footer) && Array.isArray(choose) && (
          <div className="mt-4 flex justify-end gap-2">
            {footer.map((item, index) => (
              <button
                type="button"
                key={index}
                className={`rounded-full px-4 py-2 text-sm font-semibold transition ${
                  index === 0
                    ? "border border-fg/10 bg-fg/[0.08] text-fg hover:bg-fg/[0.14]"
                    : "bg-red-500 text-white shadow-lg shadow-red-500/20 hover:bg-red-600"
                }`}
                onClick={() => closeWithAnimation(choose[index])}
              >
                {item}
              </button>
            ))}
          </div>
        )}

        {/* Footer: 1 nút thông báo (OK) */}
        {typeof footer === "string" && notify && (
          <div className="mt-5 flex justify-center">
            <button
              type="button"
              className="rounded-full bg-red-500 px-6 py-2.5 text-sm font-semibold text-white shadow-lg shadow-red-500/20 transition hover:bg-red-600"
              onClick={() => closeWithAnimation(notify)}
            >
              {footer}
            </button>
          </div>
        )}
      </div>
    </motion.div>
    )}
    </AnimatePresence>
  );
}
