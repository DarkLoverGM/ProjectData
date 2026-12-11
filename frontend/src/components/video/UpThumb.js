import React, { useEffect, useRef, useState } from "react";

const formatSize = (bytes) => {
  if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  return `${Math.max(1, Math.round(bytes / 1024))} KB`;
};

/**
 * Ô chọn file dạng kéo-thả, có preview.
 * File do component cha giữ (prop `file`) để cha có thể từ chối file không hợp lệ.
 * `vertical` = khung 9:16 (Short), mặc định 16:9.
 */
const FileUploadPreview = ({ name, label, hint, accept, icon, file, onFileSelect, disabled, vertical = false }) => {
  const inputRef = useRef(null);
  const [dragging, setDragging] = useState(false);
  const [previewUrl, setPreviewUrl] = useState("");

  useEffect(() => {
    if (!file) {
      setPreviewUrl("");
      return;
    }
    const url = URL.createObjectURL(file);
    setPreviewUrl(url);
    return () => URL.revokeObjectURL(url);
  }, [file]);

  const pick = (selected) => {
    if (selected && !disabled) onFileSelect(selected);
  };

  const handleDrop = (e) => {
    e.preventDefault();
    setDragging(false);
    pick(e.dataTransfer.files?.[0]);
  };

  const isImage = file?.type.startsWith("image/");
  const isVideo = file?.type.startsWith("video/");

  return (
    <div>
      <div className="mb-2 flex flex-wrap items-baseline justify-between gap-x-2">
        <label htmlFor={name} className="whitespace-nowrap text-sm font-semibold text-fg-2">{label}</label>
        {hint && <span className="text-xs text-fg-4">{hint}</span>}
      </div>

      <input
        ref={inputRef}
        id={name}
        name={name}
        type="file"
        accept={accept}
        className="hidden"
        disabled={disabled}
        onChange={(e) => {
          pick(e.target.files[0]);
          e.target.value = "";
        }}
      />

      {!file ? (
        <label
          htmlFor={name}
          onDragOver={(e) => {
            e.preventDefault();
            setDragging(true);
          }}
          onDragLeave={() => setDragging(false)}
          onDrop={handleDrop}
          className={`flex h-40 w-full cursor-pointer flex-col items-center justify-center gap-2 rounded-lg border-2 border-dashed p-4 text-center transition ${
            dragging
              ? "border-red-400 bg-red-500/10"
              : "border-fg/15 bg-fg/[0.03] hover:border-red-400/60 hover:bg-fg/[0.06]"
          }`}
        >
          <span className="flex h-12 w-12 items-center justify-center rounded-full bg-red-500/15 text-xl text-red-400">
            <i className={`fa-solid ${icon}`}></i>
          </span>
          <span className="text-sm font-semibold text-fg">Kéo thả file vào đây</span>
          <span className="rounded-full border border-fg/10 px-2 py-0.5 text-[11px] text-fg-3">
            <i className={`fa-solid ${vertical ? "fa-mobile-screen" : "fa-tv"} mr-1`}></i>
            Khung {vertical ? "dọc 9:16" : "ngang 16:9"}
          </span>
          <span className="text-xs text-fg-3">
            hoặc <span className="font-semibold text-red-400">chọn từ máy</span>
          </span>
        </label>
      ) : (
        <div className="overflow-hidden rounded-lg border border-fg/10 bg-black/30">
          <div className={vertical ? "flex justify-center bg-black/40 p-2" : ""}>
            <div
              className={`overflow-hidden bg-black transition-all duration-300 ${
                vertical ? "aspect-[9/16] w-full max-w-[220px] rounded-md" : "aspect-video w-full"
              }`}
            >
              {isImage && <img src={previewUrl} alt="preview" className="h-full w-full object-cover" />}
              {isVideo && <video src={previewUrl} controls className="h-full w-full object-contain" />}
              {!isImage && !isVideo && (
                <p className="flex h-full items-center justify-center text-sm text-red-400">File không được hỗ trợ</p>
              )}
            </div>
          </div>
          {/* Khung dọc thường hẹp: xếp nút xuống dòng dưới tên file */}
          <div className={`flex gap-3 border-t border-fg/10 p-3 ${vertical ? "flex-col" : "items-center"}`}>
            <div className="flex min-w-0 flex-1 items-center gap-3">
              <i className={`fa-solid ${icon} text-fg-3`}></i>
              <div className="min-w-0 flex-1">
                <p className="truncate text-sm text-fg" title={file.name}>{file.name}</p>
                <p className="text-xs text-fg-4">{formatSize(file.size)}</p>
              </div>
            </div>
            <button
              type="button"
              disabled={disabled}
              onClick={() => inputRef.current?.click()}
              className="shrink-0 rounded-full border border-fg/10 bg-fg/[0.06] px-3 py-1.5 text-xs font-semibold text-fg-2 transition hover:bg-fg/[0.12] disabled:opacity-50"
            >
              Đổi file
            </button>
          </div>
        </div>
      )}
    </div>
  );
};

export default FileUploadPreview;
