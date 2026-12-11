import React, { useEffect, useRef, useState } from "react";
import UserAvatar from "./UserAvatar";

// Giống giới hạn ở server/utils/imageUpload.js
export const AVATAR_TYPES = ["image/jpeg", "image/png", "image/webp", "image/gif"];
export const MAX_AVATAR_SIZE = 2 * 1024 * 1024;

/**
 * Chọn ảnh avatar + xem trước. Trả file đã kiểm tra qua onChange(file | null),
 * lỗi định dạng/dung lượng qua onError(message).
 */
function AvatarPicker({ file, currentSrc, name, onChange, onError }) {
  const inputRef = useRef(null);
  const [preview, setPreview] = useState(null);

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
      onError?.("Avatar chỉ nhận ảnh JPG, PNG, WEBP hoặc GIF");
      return;
    }
    if (picked.size > MAX_AVATAR_SIZE) {
      e.target.value = "";
      onError?.("Avatar tối đa 2MB");
      return;
    }
    onChange(picked);
  };

  return (
    <div className="mt-4 flex items-center gap-4">
      <button
        type="button"
        onClick={() => inputRef.current?.click()}
        className="group relative shrink-0 rounded-full focus:outline-none focus-visible:ring-2 focus-visible:ring-red-400"
        title="Chọn ảnh đại diện"
        aria-label="Chọn ảnh đại diện"
      >
        <UserAvatar src={preview || currentSrc} name={name} size="h-20 w-20" text="text-2xl" />
        <span className="absolute inset-0 flex items-center justify-center rounded-full bg-black/50 text-white opacity-0 transition group-hover:opacity-100">
          <i className="fa-solid fa-camera"></i>
        </span>
      </button>
      <div className="min-w-0 flex-1 text-sm">
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            onClick={() => inputRef.current?.click()}
            className="rounded-full border border-fg/10 bg-fg/[0.08] px-3 py-1.5 font-medium text-fg-2 transition hover:bg-fg/[0.14] hover:text-fg"
          >
            <i className="fa-solid fa-image mr-1.5"></i>
            {file || currentSrc ? "Đổi ảnh" : "Chọn ảnh"}
          </button>
          {file && (
            <button
              type="button"
              onClick={() => onChange(null)}
              className="rounded-full px-3 py-1.5 font-medium text-fg-3 transition hover:text-fg"
            >
              Bỏ chọn
            </button>
          )}
        </div>
        <p className="mt-1.5 truncate text-xs text-fg-3">
          {file ? file.name : "JPG, PNG, WEBP, GIF · tối đa 2MB"}
        </p>
      </div>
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

export default AvatarPicker;
