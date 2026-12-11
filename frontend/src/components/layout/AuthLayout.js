import { useLayoutEffect, useRef, useState } from "react";
import { useLocation, useOutlet } from "react-router-dom";
import { AnimatePresence, motion } from "motion/react";

const FADE = 0.2;
const RESIZE = 0.3;

// Khung chung cho các trang auth. Khi chuyển trang: form cũ mờ dần -> khung co/giãn theo
// chiều cao form mới -> form mới hiện ra. Khung không bị unmount nên không bị "nháy".
export default function AuthLayout() {
  const { pathname } = useLocation();
  // useOutlet (không dùng <Outlet />) để form đang exit giữ nguyên trang cũ
  const outlet = useOutlet();
  const contentRef = useRef(null);
  const [height, setHeight] = useState(null);

  useLayoutEffect(() => {
    const el = contentRef.current;
    const ro = new ResizeObserver(() => setHeight(el.offsetHeight));
    ro.observe(el);
    return () => ro.disconnect();
  }, []);

  return (
    <div className="flex min-h-[70vh] items-center justify-center">
      <div className="w-full max-w-[480px] rounded-lg border border-fg/10 bg-fg/[0.06] p-5 shadow-2xl shadow-black/30 sm:p-6">
        <motion.div
          className="overflow-hidden"
          initial={false}
          animate={height === null ? undefined : { height }}
          transition={{ duration: RESIZE, ease: "easeInOut" }}
        >
          <div ref={contentRef}>
            <AnimatePresence mode="wait" initial={false}>
              <motion.div
                key={pathname}
                initial={{ opacity: 0 }}
                animate={{ opacity: 1, transition: { duration: FADE, delay: RESIZE } }}
                exit={{ opacity: 0, transition: { duration: FADE } }}
              >
                {outlet}
              </motion.div>
            </AnimatePresence>
          </div>
        </motion.div>
      </div>
    </div>
  );
}
