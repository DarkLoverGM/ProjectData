import React, { useState, useEffect } from "react";

/* Avatar tròn, tự fallback về chữ cái đầu khi ảnh lỗi hoặc thiếu */
function UserAvatar({ src, name, size = "h-8 w-8", text = "text-xs", className = "" }) {
  const [broken, setBroken] = useState(false);
  const letter = (name || "?").trim().charAt(0).toUpperCase();

  // Đổi ảnh (vd. vừa upload avatar mới) thì thử tải lại
  useEffect(() => setBroken(false), [src]);

  if (!src || broken) {
    return (
      <div
        className={`${size} ${text} ${className} flex flex-shrink-0 items-center justify-center rounded-full border border-fg/10 bg-fg/[0.08] font-semibold text-fg-2`}
      >
        {letter}
      </div>
    );
  }

  return (
    <img
      src={src}
      alt={name || "Avatar"}
      onError={() => setBroken(true)}
      className={`${size} ${className} flex-shrink-0 rounded-full border border-fg/10 object-cover`}
    />
  );
}

export default UserAvatar;
