import { useCallback, useEffect, useRef, useState } from "react";
import TooltipPortal from "./TooltipPortal";

export default function TooltipWrapper({ children, tooltip }) {
  const [pos, setPos] = useState({ x: 0, y: 0 });
  const [show, setShow] = useState(false);
  const frameRef = useRef(null);
  const pendingRef = useRef(null);
  const OFFSET = 12;

  // mousemove bắn ~60-120 lần/giây. Gọi setState mỗi lần sẽ render lại cả thẻ
  // video bên dưới, nên gom lại 1 lần mỗi khung hình bằng requestAnimationFrame.
  const handleMouseMove = useCallback((e) => {
    pendingRef.current = {
      x: e.clientX + OFFSET,
      y: e.clientY + OFFSET,
    };
    if (frameRef.current !== null) return;
    frameRef.current = requestAnimationFrame(() => {
      frameRef.current = null;
      if (pendingRef.current) setPos(pendingRef.current);
    });
  }, []);

  useEffect(() => {
    return () => {
      if (frameRef.current !== null) cancelAnimationFrame(frameRef.current);
    };
  }, []);

  const handleMouseLeave = useCallback(() => {
    setShow(false);
    if (frameRef.current !== null) {
      cancelAnimationFrame(frameRef.current);
      frameRef.current = null;
    }
  }, []);

  return (
    <div
      className="w-full custom overflow-hidden block"
      onMouseEnter={(e) => {
        setPos({ x: e.clientX + OFFSET, y: e.clientY + OFFSET });
        setShow(true);
      }}
      onMouseLeave={handleMouseLeave}
      onMouseMove={show ? handleMouseMove : undefined}
    >
      {children}

      {show && (
        <TooltipPortal x={pos.x} y={pos.y}>
          {tooltip}
        </TooltipPortal>
      )}
    </div>
  );
}
