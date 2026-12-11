import { useCallback, useEffect, useRef } from "react";

const API_URL = process.env.REACT_APP_API_URL || "";

// Lấy captcha mới mà không re-render: token giữ trong ref, SVG ghi thẳng vào nút qua svgRef
export default function useCaptcha() {
  const svgRef = useRef(null);
  const tokenRef = useRef("");

  const refresh = useCallback(async () => {
    try {
      const res = await fetch(`${API_URL}/api/user/create-captcha`, { credentials: "include" });
      const data = await res.json();
      tokenRef.current = data.token || "";
      if (svgRef.current) svgRef.current.innerHTML = data.data?.svg || "";
    } catch (err) {
      console.error("Lỗi tải CAPTCHA:", err);
    }
  }, []);

  useEffect(() => {
    refresh();
  }, [refresh]);

  return { svgRef, tokenRef, refresh };
}
