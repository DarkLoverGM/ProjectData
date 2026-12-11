import { useCallback, useEffect, useState } from "react";

// Theme ban đầu được đặt trên <html> bởi script trong public/index.html
// (chạy trước React nên không bị nháy màu). Hook này chỉ đọc/đổi class đó
// và báo cho các nút toggle khác (header, menu trái) cập nhật theo.
const STORAGE_KEY = "dark-mode";
const EVENT = "theme:change";

const isDarkNow = () => document.documentElement.classList.contains("dark-mode");

export function useDarkMode() {
  const [dark, setDark] = useState(isDarkNow);

  useEffect(() => {
    const sync = () => setDark(isDarkNow());
    window.addEventListener(EVENT, sync);
    return () => window.removeEventListener(EVENT, sync);
  }, []);

  const toggle = useCallback(() => {
    const next = !isDarkNow();
    document.documentElement.classList.toggle("dark-mode", next);
    try {
      localStorage.setItem(STORAGE_KEY, String(next));
    } catch {}
    window.dispatchEvent(new Event(EVENT));
  }, []);

  return [dark, toggle];
}
