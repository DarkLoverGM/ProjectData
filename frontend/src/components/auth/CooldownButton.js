import { useEffect, useReducer } from "react";

/**
 * Nút có thời gian chờ. `until` là mốc thời gian (ms) hết chờ, children(secondsLeft) để vẽ nhãn.
 * Bộ đếm nằm trong component này nên mỗi giây chỉ re-render nút, không re-render cả form.
 */
export default function CooldownButton({ until = 0, disabled, children, ...props }) {
  const [, tick] = useReducer((x) => x + 1, 0);
  const left = Math.max(0, Math.ceil((until - Date.now()) / 1000));

  useEffect(() => {
    if (until <= Date.now()) return;
    const timer = setInterval(() => {
      tick();
      if (until <= Date.now()) clearInterval(timer);
    }, 1000);
    return () => clearInterval(timer);
  }, [until]);

  return (
    <button type="button" disabled={disabled || left > 0} {...props}>
      {children(left)}
    </button>
  );
}
