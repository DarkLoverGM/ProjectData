import React from "react";
import { useObsStore } from "../../store/useObsStore";

export default function ObsPropertiesPanel({
  onEnableCamera,
  onEnableScreen,
  onTestSuperChat,
  hasCamera,
  hasScreen,
}) {
  const scenes = useObsStore((s) => s.scenes);
  const activeSceneId = useObsStore((s) => s.activeSceneId);
  const selectedSourceId = useObsStore((s) => s.selectedSourceId);
  const updateSource = useObsStore((s) => s.updateSource);

  const activeScene = scenes.find((sc) => sc.id === activeSceneId) || scenes[0];
  const src = activeScene?.sources?.find((x) => x.id === selectedSourceId);

  if (!src) {
    return (
      <div className="rounded-2xl border border-fg/10 bg-surface-1 p-4 text-center shadow-lg">
        <i className="fa-solid fa-wand-magic-sparkles text-lg text-fg-4" />
        <p className="mt-1.5 text-xs font-medium text-fg-3">
          Chọn một lớp nguồn trên khung preview hoặc danh sách Sources để tuỳ chỉnh thuộc tính.
        </p>
      </div>
    );
  }

  const handleImageFile = (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      if (typeof reader.result === "string") {
        updateSource(src.id, { src: reader.result });
      }
    };
    reader.readAsDataURL(file);
  };

  return (
    <div className="space-y-3 rounded-2xl border border-fg/10 bg-surface-1 p-3.5 shadow-lg">
      <div className="flex items-center justify-between gap-2">
        <h3 className="flex items-center gap-1.5 text-xs font-extrabold uppercase tracking-wider text-fg-2">
          <i className="fa-solid fa-sliders text-rose-500" />
          Thuộc tính lớp
        </h3>
        <span className="rounded-md bg-fg/10 px-2 py-0.5 text-[10px] font-bold uppercase text-fg-2">
          {src.type}
        </span>
      </div>

      {/* Layer name */}
      <div>
        <label className="mb-1 block text-[11px] font-semibold text-fg-3">Tên lớp</label>
        <input
          type="text"
          value={src.name}
          onChange={(e) => updateSource(src.id, { name: e.target.value })}
          className="h-8 w-full rounded-lg border border-fg/10 bg-surface-3 px-2.5 text-xs text-fg outline-none focus:border-rose-500"
        />
      </div>

      {/* Type-specific controls */}
      {src.type === "camera" && (
        <div className="space-y-2.5 border-t border-fg/10 pt-2.5">
          <button
            type="button"
            onClick={onEnableCamera}
            className="flex w-full items-center justify-center gap-1.5 rounded-xl bg-rose-500/15 py-2 text-xs font-bold text-rose-500 ring-1 ring-rose-500/35 transition hover:bg-rose-500 hover:text-white"
          >
            <i className="fa-solid fa-video" />
            {hasCamera ? "Kết nối lại Camera & Mic" : "Bật Camera & Mic"}
          </button>

          <div className="grid grid-cols-2 gap-2">
            <div>
              <label className="mb-1 block text-[11px] text-fg-3">Khung hình</label>
              <select
                value={src.shape || "rect"}
                onChange={(e) => updateSource(src.id, { shape: e.target.value })}
                className="h-8 w-full rounded-lg border border-fg/10 bg-surface-3 px-2 text-xs text-fg"
              >
                <option value="rect">Chữ nhật bo góc</option>
                <option value="circle">Hình tròn (PiP)</option>
              </select>
            </div>
            <div>
              <label className="mb-1 block text-[11px] text-fg-3">Bo góc ({src.borderRadius ?? 16}px)</label>
              <input
                type="range"
                min="0"
                max="80"
                value={src.borderRadius ?? 16}
                onChange={(e) => updateSource(src.id, { borderRadius: Number(e.target.value) })}
                className="mt-2 w-full accent-rose-500"
              />
            </div>
          </div>

          <div className="grid grid-cols-2 gap-2">
            <div>
              <label className="mb-1 block text-[11px] text-fg-3">Màu viền</label>
              <input
                type="color"
                value={src.borderColor || "#f43f5e"}
                onChange={(e) => updateSource(src.id, { borderColor: e.target.value })}
                className="h-8 w-full cursor-pointer rounded-lg border border-fg/10 bg-surface-3 p-0.5"
              />
            </div>
            <div>
              <label className="mb-1 block text-[11px] text-fg-3">Viền ({src.borderWidth ?? 4}px)</label>
              <input
                type="range"
                min="0"
                max="14"
                value={src.borderWidth ?? 4}
                onChange={(e) => updateSource(src.id, { borderWidth: Number(e.target.value) })}
                className="mt-2 w-full accent-rose-500"
              />
            </div>
          </div>

          <label className="inline-flex cursor-pointer items-center gap-2 text-xs text-fg-2">
            <input
              type="checkbox"
              checked={Boolean(src.mirror)}
              onChange={(e) => updateSource(src.id, { mirror: e.target.checked })}
              className="accent-rose-500"
            />
            Lật gương ngang (Mirror)
          </label>
        </div>
      )}

      {src.type === "screen" && (
        <div className="space-y-2.5 border-t border-fg/10 pt-2.5">
          <button
            type="button"
            onClick={onEnableScreen}
            className="flex w-full items-center justify-center gap-1.5 rounded-xl bg-blue-500/15 py-2 text-xs font-bold text-blue-500 ring-1 ring-blue-500/35 transition hover:bg-blue-500 hover:text-white"
          >
            <i className="fa-solid fa-desktop" />
            {hasScreen ? "Đổi cửa sổ chia sẻ" : "Chọn màn hình / cửa sổ"}
          </button>
          <div className="grid grid-cols-2 gap-2">
            <div>
              <label className="mb-1 block text-[11px] text-fg-3">Chế độ khớp</label>
              <select
                value={src.fit || "contain"}
                onChange={(e) => updateSource(src.id, { fit: e.target.value })}
                className="h-8 w-full rounded-lg border border-fg/10 bg-surface-3 px-2 text-xs text-fg"
              >
                <option value="contain">Giữ tỷ lệ (Contain)</option>
                <option value="cover">Lấp đầy (Cover)</option>
              </select>
            </div>
            <div>
              <label className="mb-1 block text-[11px] text-fg-3">Bo góc ({src.borderRadius || 0}px)</label>
              <input
                type="range"
                min="0"
                max="40"
                value={src.borderRadius || 0}
                onChange={(e) => updateSource(src.id, { borderRadius: Number(e.target.value) })}
                className="mt-2 w-full accent-rose-500"
              />
            </div>
          </div>
        </div>
      )}

      {src.type === "text" && (
        <div className="space-y-2.5 border-t border-fg/10 pt-2.5">
          <div>
            <label className="mb-1 block text-[11px] text-fg-3">Nội dung chữ</label>
            <textarea
              rows={2}
              value={src.text || ""}
              onChange={(e) => updateSource(src.id, { text: e.target.value })}
              className="w-full rounded-lg border border-fg/10 bg-surface-3 p-2 text-xs text-fg outline-none focus:border-rose-500"
            />
          </div>
          <div className="grid grid-cols-3 gap-2">
            <div>
              <label className="mb-1 block text-[11px] text-fg-3">Cỡ ({src.fontSize || 24})</label>
              <input
                type="number"
                min="12"
                max="96"
                value={src.fontSize || 24}
                onChange={(e) => updateSource(src.id, { fontSize: Number(e.target.value) })}
                className="h-8 w-full rounded-lg border border-fg/10 bg-surface-3 px-2 text-xs text-fg"
              />
            </div>
            <div>
              <label className="mb-1 block text-[11px] text-fg-3">Màu chữ</label>
              <input
                type="color"
                value={src.color || "#ffffff"}
                onChange={(e) => updateSource(src.id, { color: e.target.value })}
                className="h-8 w-full cursor-pointer rounded-lg border border-fg/10 bg-surface-3 p-0.5"
              />
            </div>
            <div>
              <label className="mb-1 block text-[11px] text-fg-3">Màu nền</label>
              <input
                type="color"
                value={src.bgColor || "#0f172a"}
                onChange={(e) => updateSource(src.id, { bgColor: e.target.value })}
                className="h-8 w-full cursor-pointer rounded-lg border border-fg/10 bg-surface-3 p-0.5"
              />
            </div>
          </div>
          <div className="grid grid-cols-2 gap-2">
            <div>
              <label className="mb-1 block text-[11px] text-fg-3">
                Độ đậm nền ({Math.round((src.bgOpacity ?? 0.75) * 100)}%)
              </label>
              <input
                type="range"
                min="0"
                max="1"
                step="0.05"
                value={src.bgOpacity ?? 0.75}
                onChange={(e) => updateSource(src.id, { bgOpacity: parseFloat(e.target.value) })}
                className="w-full accent-rose-500"
              />
            </div>
            <div>
              <label className="mb-1 block text-[11px] text-fg-3">Căn lề</label>
              <select
                value={src.align || "left"}
                onChange={(e) => updateSource(src.id, { align: e.target.value })}
                className="h-8 w-full rounded-lg border border-fg/10 bg-surface-3 px-2 text-xs text-fg"
              >
                <option value="left">Trái</option>
                <option value="center">Giữa</option>
                <option value="right">Phải</option>
              </select>
            </div>
          </div>
          <div className="flex flex-wrap gap-3 text-xs text-fg-2">
            <label className="inline-flex cursor-pointer items-center gap-1.5">
              <input
                type="checkbox"
                checked={Boolean(src.bold)}
                onChange={(e) => updateSource(src.id, { bold: e.target.checked })}
                className="accent-rose-500"
              />
              In đậm
            </label>
            <label className="inline-flex cursor-pointer items-center gap-1.5">
              <input
                type="checkbox"
                checked={Boolean(src.scrolling)}
                onChange={(e) => updateSource(src.id, { scrolling: e.target.checked })}
                className="accent-rose-500"
              />
              Chạy chữ (Ticker)
            </label>
          </div>
        </div>
      )}

      {src.type === "image" && (
        <div className="space-y-2.5 border-t border-fg/10 pt-2.5">
          <label className="flex w-full cursor-pointer items-center justify-center gap-1.5 rounded-xl bg-fg/10 py-2 text-xs font-bold text-fg transition hover:bg-fg/15">
            <i className="fa-solid fa-upload" />
            Tải ảnh Logo / Overlay (PNG/JPG)
            <input type="file" accept="image/*" onChange={handleImageFile} className="hidden" />
          </label>
          <div>
            <label className="mb-1 block text-[11px] text-fg-3">Hoặc URL ảnh</label>
            <input
              type="text"
              value={src.src?.startsWith("data:") ? "(Ảnh đã tải từ máy)" : src.src || ""}
              onChange={(e) => updateSource(src.id, { src: e.target.value })}
              className="h-8 w-full rounded-lg border border-fg/10 bg-surface-3 px-2.5 text-xs text-fg"
            />
          </div>
          <div>
            <label className="mb-1 block text-[11px] text-fg-3">Bo góc ({src.borderRadius || 0}px)</label>
            <input
              type="range"
              min="0"
              max="60"
              value={src.borderRadius || 0}
              onChange={(e) => updateSource(src.id, { borderRadius: Number(e.target.value) })}
              className="w-full accent-rose-500"
            />
          </div>
        </div>
      )}

      {src.type === "color" && (
        <div className="space-y-2.5 border-t border-fg/10 pt-2.5">
          <div className="grid grid-cols-2 gap-2">
            <div>
              <label className="mb-1 block text-[11px] text-fg-3">Màu 1</label>
              <input
                type="color"
                value={src.color1 || "#0b0f19"}
                onChange={(e) => updateSource(src.id, { color1: e.target.value })}
                className="h-8 w-full cursor-pointer rounded-lg border border-fg/10 bg-surface-3 p-0.5"
              />
            </div>
            <div>
              <label className="mb-1 block text-[11px] text-fg-3">Màu 2 (Gradient)</label>
              <input
                type="color"
                value={src.color2 || "#1e1b4b"}
                onChange={(e) => updateSource(src.id, { color2: e.target.value })}
                className="h-8 w-full cursor-pointer rounded-lg border border-fg/10 bg-surface-3 p-0.5"
              />
            </div>
          </div>
          <label className="inline-flex cursor-pointer items-center gap-2 text-xs text-fg-2">
            <input
              type="checkbox"
              checked={Boolean(src.gradient)}
              onChange={(e) => updateSource(src.id, { gradient: e.target.checked })}
              className="accent-rose-500"
            />
            Chuyển sắc Gradient
          </label>
        </div>
      )}

      {src.type === "widget" && (
        <div className="space-y-2 border-t border-fg/10 pt-2.5">
          <p className="text-[11px] text-fg-3">
            Hiển thị trạng thái LIVE, số người xem, lượt tim và đồng hồ thời gian thực trên stream. Super Chat mới sẽ tự động bật Alert!
          </p>
          <button
            type="button"
            onClick={onTestSuperChat}
            className="flex w-full items-center justify-center gap-1.5 rounded-xl bg-amber-500/15 py-2 text-xs font-bold text-amber-500 ring-1 ring-amber-500/35 transition hover:bg-amber-500 hover:text-white"
          >
            <i className="fa-solid fa-gem" />
            Thử hiện Super Chat Alert
          </button>
        </div>
      )}

      {/* Transform coordinates + Opacity */}
      <div className="space-y-2 border-t border-fg/10 pt-2.5">
        <div className="grid grid-cols-4 gap-1.5">
          {[
            ["X", "x"],
            ["Y", "y"],
            ["W", "w"],
            ["H", "h"],
          ].map(([lbl, key]) => (
            <div key={key}>
              <label className="block text-[10px] font-semibold text-fg-3">{lbl}</label>
              <input
                type="number"
                value={Math.round(src[key] || 0)}
                onChange={(e) => updateSource(src.id, { [key]: Number(e.target.value) })}
                className="h-7 w-full rounded-md border border-fg/10 bg-surface-3 px-1.5 text-[11px] text-fg"
              />
            </div>
          ))}
        </div>
        <div>
          <label className="mb-1 block text-[11px] text-fg-3">
            Độ mờ (Opacity): {Math.round((src.opacity ?? 1) * 100)}%
          </label>
          <input
            type="range"
            min="0.1"
            max="1"
            step="0.05"
            value={src.opacity ?? 1}
            onChange={(e) => updateSource(src.id, { opacity: parseFloat(e.target.value) })}
            className="w-full accent-rose-500"
          />
        </div>
      </div>
    </div>
  );
}
