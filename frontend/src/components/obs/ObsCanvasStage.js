import React, { useRef, useState } from "react";
import { useObsStore } from "../../store/useObsStore";

const LOGICAL_W = 1280;
const LOGICAL_H = 720;

const HANDLES = [
  { id: "nw", cls: "-left-1.5 -top-1.5 cursor-nwse-resize" },
  { id: "ne", cls: "-right-1.5 -top-1.5 cursor-nesw-resize" },
  { id: "sw", cls: "-bottom-1.5 -left-1.5 cursor-nesw-resize" },
  { id: "se", cls: "-bottom-1.5 -right-1.5 cursor-nwse-resize" },
];

export default function ObsCanvasStage({ canvasRef, activeStream, viewerCount, likeCount, isRecording }) {
  const scenes = useObsStore((s) => s.scenes);
  const activeSceneId = useObsStore((s) => s.activeSceneId);
  const selectedSourceId = useObsStore((s) => s.selectedSourceId);
  const cleanPreview = useObsStore((s) => s.cleanPreview);
  const selectSource = useObsStore((s) => s.selectSource);
  const updateSource = useObsStore((s) => s.updateSource);
  const reorderSource = useObsStore((s) => s.reorderSource);
  const removeSource = useObsStore((s) => s.removeSource);

  const stageRef = useRef(null);
  const [snapGuide, setSnapGuide] = useState({ v: false, h: false });

  const activeScene = scenes.find((sc) => sc.id === activeSceneId) || scenes[0];
  const sources = activeScene?.sources || [];

  const getScale = () => {
    const rect = stageRef.current?.getBoundingClientRect();
    if (!rect || rect.width === 0) return { sx: 1, sy: 1 };
    return { sx: LOGICAL_W / rect.width, sy: LOGICAL_H / rect.height };
  };

  const beginDrag = (e, src) => {
    e.stopPropagation();
    selectSource(src.id);
    if (src.locked) return;

    const startX = e.clientX;
    const startY = e.clientY;
    const origX = src.x;
    const origY = src.y;
    const { sx, sy } = getScale();

    const onMove = (ev) => {
      let nx = Math.round(origX + (ev.clientX - startX) * sx);
      let ny = Math.round(origY + (ev.clientY - startY) * sy);

      // Gentle magnetic snap to canvas edges & center
      const cx = nx + src.w / 2;
      const cy = ny + src.h / 2;
      let snapV = false;
      let snapH = false;
      if (Math.abs(cx - LOGICAL_W / 2) < 14) {
        nx = Math.round((LOGICAL_W - src.w) / 2);
        snapV = true;
      }
      if (Math.abs(cy - LOGICAL_H / 2) < 14) {
        ny = Math.round((LOGICAL_H - src.h) / 2);
        snapH = true;
      }
      if (Math.abs(nx) < 10) nx = 0;
      if (Math.abs(ny) < 10) ny = 0;
      if (Math.abs(nx + src.w - LOGICAL_W) < 10) nx = LOGICAL_W - src.w;
      if (Math.abs(ny + src.h - LOGICAL_H) < 10) ny = LOGICAL_H - src.h;

      setSnapGuide({ v: snapV, h: snapH });
      updateSource(src.id, { x: nx, y: ny });
    };

    const onUp = () => {
      setSnapGuide({ v: false, h: false });
      window.removeEventListener("pointermove", onMove);
      window.removeEventListener("pointerup", onUp);
    };

    window.addEventListener("pointermove", onMove);
    window.addEventListener("pointerup", onUp);
  };

  const beginResize = (e, src, handle) => {
    e.stopPropagation();
    if (src.locked) return;

    const startX = e.clientX;
    const startY = e.clientY;
    const { x: ox, y: oy, w: ow, h: oh } = src;
    const { sx, sy } = getScale();

    const onMove = (ev) => {
      const dx = (ev.clientX - startX) * sx;
      const dy = (ev.clientY - startY) * sy;
      let x = ox;
      let y = oy;
      let w = ow;
      let h = oh;

      if (handle.includes("e")) w = Math.max(48, Math.round(ow + dx));
      if (handle.includes("s")) h = Math.max(32, Math.round(oh + dy));
      if (handle.includes("w")) {
        const nw = Math.max(48, Math.round(ow - dx));
        x = Math.round(ox + (ow - nw));
        w = nw;
      }
      if (handle.includes("n")) {
        const nh = Math.max(32, Math.round(oh - dy));
        y = Math.round(oy + (oh - nh));
        h = nh;
      }

      updateSource(src.id, { x, y, w, h });
    };

    const onUp = () => {
      window.removeEventListener("pointermove", onMove);
      window.removeEventListener("pointerup", onUp);
    };

    window.addEventListener("pointermove", onMove);
    window.addEventListener("pointerup", onUp);
  };

  return (
    <div
      ref={stageRef}
      onPointerDown={() => selectSource(null)}
      className="relative aspect-video w-full select-none overflow-hidden rounded-3xl border border-fg/15 bg-black shadow-2xl"
    >
      {/* Live OBS Compositor Canvas */}
      <canvas ref={canvasRef} className="h-full w-full object-contain" />

      {/* Snap-to-center guides */}
      {snapGuide.v && (
        <div className="pointer-events-none absolute inset-y-0 left-1/2 w-[1.5px] bg-rose-400/80 shadow" />
      )}
      {snapGuide.h && (
        <div className="pointer-events-none absolute inset-x-0 top-1/2 h-[1.5px] bg-rose-400/80 shadow" />
      )}

      {/* Interactive OBS Bounding Boxes */}
      {!cleanPreview &&
        sources.map((src) => {
          if (!src.visible) return null;
          const selected = src.id === selectedSourceId;
          const left = `${(src.x / LOGICAL_W) * 100}%`;
          const top = `${(src.y / LOGICAL_H) * 100}%`;
          const width = `${(src.w / LOGICAL_W) * 100}%`;
          const height = `${(src.h / LOGICAL_H) * 100}%`;

          return (
            <div
              key={src.id}
              onPointerDown={(e) => beginDrag(e, src)}
              style={{ left, top, width, height }}
              className={`absolute transition-shadow ${
                src.locked ? "cursor-default" : "cursor-move"
              } ${
                selected
                  ? "z-20 ring-2 ring-rose-500 shadow-[0_0_0_1px_rgba(255,255,255,0.6)]"
                  : "z-10 hover:ring-1 hover:ring-white/45"
              }`}
            >
              {selected && (
                <>
                  {/* Mini floating toolbar */}
                  <div
                    onPointerDown={(e) => e.stopPropagation()}
                    className="absolute -top-8 left-0 flex items-center gap-1 whitespace-nowrap rounded-lg bg-black/85 px-2 py-1 text-[10px] font-semibold text-white shadow-lg backdrop-blur-md"
                  >
                    <span className="max-w-[120px] truncate text-rose-300">{src.name}</span>
                    {!src.locked && (
                      <>
                        <button
                          type="button"
                          onClick={() => updateSource(src.id, { x: 0, y: 0, w: LOGICAL_W, h: LOGICAL_H })}
                          className="rounded px-1 hover:bg-white/20"
                          title="Khớp toàn khung (1280x720)"
                        >
                          <i className="fa-solid fa-maximize" />
                        </button>
                        <button
                          type="button"
                          onClick={() =>
                            updateSource(src.id, {
                              x: Math.round((LOGICAL_W - src.w) / 2),
                              y: Math.round((LOGICAL_H - src.h) / 2),
                            })
                          }
                          className="rounded px-1 hover:bg-white/20"
                          title="Căn giữa"
                        >
                          <i className="fa-solid fa-crosshairs" />
                        </button>
                        <button
                          type="button"
                          onClick={() => reorderSource(src.id, "up")}
                          className="rounded px-1 hover:bg-white/20"
                          title="Đưa lên trên"
                        >
                          <i className="fa-solid fa-arrow-up" />
                        </button>
                        <button
                          type="button"
                          onClick={() => reorderSource(src.id, "down")}
                          className="rounded px-1 hover:bg-white/20"
                          title="Đưa xuống dưới"
                        >
                          <i className="fa-solid fa-arrow-down" />
                        </button>
                      </>
                    )}
                    <button
                      type="button"
                      onClick={() => updateSource(src.id, { locked: !src.locked })}
                      className={`rounded px-1 hover:bg-white/20 ${src.locked ? "text-amber-400" : ""}`}
                      title={src.locked ? "Mở khoá" : "Khoá vị trí"}
                    >
                      <i className={`fa-solid ${src.locked ? "fa-lock" : "fa-lock-open"}`} />
                    </button>
                    <button
                      type="button"
                      onClick={() => removeSource(src.id)}
                      className="rounded px-1 text-red-400 hover:bg-red-500/30"
                      title="Xoá lớp"
                    >
                      <i className="fa-solid fa-trash" />
                    </button>
                  </div>

                  {/* Resize handles */}
                  {!src.locked &&
                    HANDLES.map((h) => (
                      <div
                        key={h.id}
                        onPointerDown={(e) => beginResize(e, src, h.id)}
                        className={`absolute h-3.5 w-3.5 rounded-full border-2 border-white bg-rose-500 shadow ${h.cls}`}
                      />
                    ))}
                </>
              )}
            </div>
          );
        })}

      {/* Top-right Status Badges */}
      <div className="pointer-events-none absolute right-3 top-3 z-30 flex items-center gap-1.5">
        {isRecording && (
          <span className="inline-flex items-center gap-1.5 rounded-full bg-red-600/95 px-2.5 py-1 text-[11px] font-bold text-white shadow">
            <span className="h-2 w-2 animate-pulse rounded-full bg-white" />
            REC
          </span>
        )}
        {activeStream && (
          <>
            <span className="inline-flex items-center gap-1.5 rounded-full bg-rose-600 px-2.5 py-1 text-[11px] font-extrabold text-white shadow">
              <span className="h-2 w-2 animate-ping rounded-full bg-white" />
              ON AIR
            </span>
            <span className="rounded-full bg-black/75 px-2.5 py-1 text-[11px] font-semibold text-white backdrop-blur-md">
              <i className="fa-solid fa-eye mr-1 text-rose-400" />
              {viewerCount}
            </span>
            <span className="rounded-full bg-black/75 px-2.5 py-1 text-[11px] font-semibold text-white backdrop-blur-md">
              <i className="fa-solid fa-heart mr-1 text-rose-400" />
              {likeCount}
            </span>
          </>
        )}
      </div>
    </div>
  );
}
