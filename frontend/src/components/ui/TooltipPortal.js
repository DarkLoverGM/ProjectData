// TooltipPortal.js
import { useEffect, useState } from "react";
import { createPortal } from "react-dom";

export default function TooltipPortal({ x, y, children }) {
  // Chỉ mount khi thực sự hiện tooltip (TooltipWrapper quyết định), nhờ vậy
  // không còn hàng chục div rỗng bám vào <body> cho mỗi thẻ video.
  const [container] = useState(() => document.createElement("div"));

  useEffect(() => {
    document.body.appendChild(container);
    return () => {
      container.remove();
    };
  }, [container]);

  return createPortal(
    <div
      className="fixed bg-black text-white px-[10px] py-[6px] rounded text-sm whitespace-nowrap pointer-events-none z-[9999]"
      style={{ top: y, left: x }}
    >
      {children}
    </div>,
    container
  );
}
