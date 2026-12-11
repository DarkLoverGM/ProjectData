import { useLayoutEffect } from "react";
import { useLocation, useNavigationType } from "react-router-dom";

/**
 * BrowserRouter không tự cuộn khi đổi trang, nên bấm Link vẫn giữ vị trí cuộn cũ.
 * Chỉ cuộn lên đầu khi mở trang mới (PUSH):
 * - Back/Forward (POP): để trình duyệt tự trả về vị trí cũ.
 * - navigate(..., { replace: true }) (REPLACE): vd. trang Shorts đổi :id khi đang cuộn feed.
 */
export default function ScrollToTop() {
  const { pathname, search } = useLocation();
  const navigationType = useNavigationType();

  useLayoutEffect(() => {
    if (navigationType !== "PUSH") return;
    window.scrollTo({ top: 0, left: 0, behavior: "instant" });
  }, [pathname, search, navigationType]);

  return null;
}
