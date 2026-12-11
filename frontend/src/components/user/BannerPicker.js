import React, { useEffect, useRef, useState } from "react";
import { AVATAR_TYPES } from "./AvatarPicker";

// Giống giới hạn ở server/utils/imageUpload.js
export const MAX_BANNER_SIZE = 5 * 1024 * 1024;

/* Nền mặc định khi chưa có ảnh bìa (dùng chung với trang cá nhân) */
export const BANNER_FALLBACK =
  "bg-[radial-gradient(circle_at_20%_20%,rgba(239,68,68,0.45),transparent_55%),radial-gradient(circle_at_85%_30%,rgba(59,130,246,0.35),transparent_50%)]";

/**
 * Chọn ảnh bìa + xem trước ngang (tỉ lệ như trên trang cá nhân).
 * Trả file đã kiểm tra qua onChange(file | null), lỗi qua onError(message).
 */
function BannerPicker({ file, currentSrc, onChange, onError }) {
  const inputRef = useRef(null);
  const [preview, setPreview] = useState(null);
  const [broken, setBroken] = useState(false);

  useEffect(() => setBroken(false), [currentSrc]);

  useEffect(() => {
    if (!file) {
      setPreview(null);
      if (inputRef.current) inputRef.current.value = "";
      return;
    }
    const url = URL.createObjectURL(file);
    setPreview(url);
    return () => URL.revokeObjectURL(url);
  }, [file]);

  const handleSelect = (e) => {
    const picked = e.target.files?.[0];
    if (!picked) return;
    if (!AVATAR_TYPES.includes(picked.type)) {
      e.target.value = "";
      onError?.("Ảnh bìa chỉ nhận JPG, PNG, WEBP hoặc GIF");
      return;
    }
    if (picked.size > MAX_BANNER_SIZE) {
      e.target.value = "";
      onError?.("Ảnh bìa tối đa 5MB");
      return;
    }
    onChange(picked);
  };

  const src = preview || (!broken && currentSrc);

  return (
    <div>
      <span className="mb-1.5 block text-sm font-medium text-fg-2">Ảnh bìa</span>
      <div className="group relative h-28 overflow-hidden rounded-lg border border-fg/10 bg-fg/[0.06] sm:h-36">
        {src ? (
          <img
            src={src}
            alt="Ảnh bìa"
            onError={() => setBroken(true)}
            className="h-full w-full object-cover"
          />
        ) : (
          <div className={`h-full w-full ${BANNER_FALLBACK}`}></div>
        )}

        <div className="absolute inset-0 flex items-center justify-center gap-2 bg-black/0 transition group-hover:bg-black/40">
          <button
            type="button"
            onClick={() => inputRef.current?.click()}
            className="rounded-full bg-black/60 px-4 py-2 text-sm font-medium text-white backdrop-blur-sm transition hover:bg-black/80"
          >
            <i className="fa-solid fa-camera mr-2"></i>
            {src ? "Đổi ảnh bìa" : "Thêm ảnh bìa"}
          </button>
          {file && (
            <button
              type="button"
              onClick={() => onChange(null)}
              className="rounded-full bg-black/60 px-4 py-2 text-sm font-medium text-white backdrop-blur-sm transition hover:bg-black/80"
            >
              Bỏ chọn
            </button>
          )}
        </div>
      </div>
      <p className="mt-1 truncate text-xs text-fg-3">
        {file ? file.name : "Nên dùng ảnh ngang, khoảng 1500×400 · JPG, PNG, WEBP, GIF · tối đa 5MB"}
      </p>
      <input
        ref={inputRef}
        type="file"
        accept={AVATAR_TYPES.join(",")}
        onChange={handleSelect}
        className="hidden"
      />
    </div>
  );
}

export default BannerPicker;
