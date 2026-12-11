import React, { useEffect, useState } from "react";
import Dropdown from "../ui/Option";

const API_URL = process.env.REACT_APP_API_URL || "";

// Menu "⋮" dùng chung cho các thẻ video. Sửa video / thay file nằm ở trang Studio (pages/Studio.js).
// variant: "More" = menu mở xuống (nút nằm ở trên thẻ), bỏ trống = mở lên.
export default function VideoMenu({ video, variant }) {
  const [status, setStatus] = useState("");

  useEffect(() => {
    if (!status) return;
    const t = setTimeout(() => setStatus(""), 1800);
    return () => clearTimeout(t);
  }, [status]);

  // Thẻ xem trước ở trang đăng video chưa có id thật
  if (!video?.id || video.id === "preview") return null;

  const watchUrl =
    video.video_group === "short"
      ? `${window.location.origin}/shorts/${video.id}`
      : `${window.location.origin}/watch/${video.info?.slug}/${video.id}`;

  const saveToLibrary = async () => {
    try {
      const res = await fetch(`${API_URL}/api/videos/library`, {
        method: "POST",
        credentials: "include",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ videoId: video.id }),
      });
      if (res.status === 401 || res.status === 403) setStatus("Đăng nhập để lưu video");
      else setStatus(res.ok ? "Đã lưu vào thư viện" : "Lưu thất bại");
    } catch {
      setStatus("Lưu thất bại");
    }
  };

  const share = async () => {
    try {
      if (navigator.share) {
        await navigator.share({ title: video.info?.title, url: watchUrl });
        return;
      }
      await navigator.clipboard.writeText(watchUrl);
      setStatus("Đã copy link");
    } catch {
      // Người dùng huỷ chia sẻ -> bỏ qua
    }
  };

  const download = () => {
    if (!video.media?.src) return setStatus("Không có file để tải");
    const a = document.createElement("a");
    a.href = video.media.src;
    a.download = video.info?.title || "video";
    document.body.appendChild(a);
    a.click();
    a.remove();
  };

  return (
    <div className="relative">
      <Dropdown
        title={<i className="fa-solid fa-ellipsis-vertical"></i>}
        items={["Lưu vào thư viện", "Chia sẻ", "Tải xuống"]}
        NewAction={{
          "Lưu vào thư viện": saveToLibrary,
          "Chia sẻ": share,
          "Tải xuống": download,
        }}
        triggerType="click"
        variant={variant}
      />
      {status && (
        <span className="pointer-events-none absolute right-0 top-full z-[1000] mt-1 whitespace-nowrap rounded-md bg-black/85 px-2 py-1 text-xs text-white shadow-lg">
          {status}
        </span>
      )}
    </div>
  );
}
