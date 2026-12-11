/**
 * Bộ soạn phụ đề dùng chung: video xem trước (có hiện phụ đề đang soạn) + danh sách dòng theo từng ngôn ngữ.
 * Dùng ở trang SubtitleEditor (video đã đăng, lưu lên server) và AddVideo (video chưa đăng, gửi kèm khi upload).
 * Component không tự lưu: state `rows` ({ vi: [row], en: [row] }) do trang cha giữ.
 */
import React, { useMemo, useRef, useState } from "react";
import {
  SUBTITLE_LANGS,
  activeCues,
  cuesToVtt,
  formatTimestamp,
  parseTimestamp,
  readSubtitleFile,
} from "../../utils/subtitle";

const DEFAULT_CUE_LENGTH = 2; // giây, độ dài dòng mới thêm

const inputClass =
  "w-full rounded-md border border-fg/10 bg-fg/[0.06] px-2 py-1.5 text-sm text-fg outline-none transition placeholder:text-fg-4 focus:border-red-400/60 focus:bg-fg/[0.09] disabled:opacity-60";

let nextKey = 1;
// Trong trang soạn, mốc thời gian giữ dạng chuỗi để gõ dở ("00:01:0") không bị nhảy giá trị
export const toRow = (cue) => ({ key: nextKey++, start: formatTimestamp(cue.start), end: formatTimestamp(cue.end), text: cue.text });

/** Dòng -> cue số. Lỗi thì trả { error } kèm số thứ tự dòng (bắt đầu từ 1) */
export function rowsToCues(rows) {
  const cues = [];
  for (let i = 0; i < rows.length; i++) {
    const r = rows[i];
    if (!r.text.trim()) continue;
    const start = parseTimestamp(r.start);
    const end = parseTimestamp(r.end);
    if (!Number.isFinite(start) || !Number.isFinite(end)) return { error: `Dòng ${i + 1}: mốc thời gian sai định dạng (vd. 00:01:02.500)` };
    if (end <= start) return { error: `Dòng ${i + 1}: thời gian kết thúc phải lớn hơn bắt đầu` };
    cues.push({ start, end, text: r.text.trim() });
  }
  return { cues };
}

const rowInvalid = (r) => {
  const start = parseTimestamp(r.start);
  const end = parseTimestamp(r.end);
  return !Number.isFinite(start) || !Number.isFinite(end) || end <= start;
};

export const snapshot = (rows) => JSON.stringify(rows.map(({ start, end, text }) => [start, end, text]));

/**
 * @param {string} src / poster   video xem trước (URL server hoặc object URL của file đang chọn)
 * @param {boolean} isShort       video dọc
 * @param {object} rows, setRows  { [lang]: row[] } và setter (nhận updater function)
 * @param {string} lang, setLang  ngôn ngữ đang soạn
 * @param {string[]} dirtyLangs   ngôn ngữ có thay đổi chưa lưu (hiện dấu chấm)
 * @param {object} status, setStatus  { type: "error" | "success", text } | null
 * @param {string} exportName     tên file khi tải .vtt (không gồm .lang.vtt)
 */
export default function SubtitleWorkbench({
  src,
  poster,
  isShort,
  rows,
  setRows,
  lang,
  setLang,
  dirtyLangs = [],
  status,
  setStatus,
  exportName = "subtitle",
}) {
  const videoRef = useRef(null);
  const importRef = useRef(null);
  const [currentTime, setCurrentTime] = useState(0);

  const currentRows = useMemo(() => rows[lang] || [], [rows, lang]);
  const langInfo = SUBTITLE_LANGS.find((l) => l.lang === lang);

  const previewCues = useMemo(() => {
    const { cues } = rowsToCues(currentRows.filter((r) => !rowInvalid(r)));
    return activeCues(cues, currentTime);
  }, [currentRows, currentTime]);

  const setLangRows = (updater) => {
    setStatus(null);
    setRows((prev) => ({ ...prev, [lang]: updater(prev[lang] || []) }));
  };

  const updateRow = (key, field, value) =>
    setLangRows((list) => list.map((r) => (r.key === key ? { ...r, [field]: value } : r)));

  const removeRow = (key) => setLangRows((list) => list.filter((r) => r.key !== key));

  const now = () => videoRef.current?.currentTime || 0;

  // Thêm dòng bắt đầu tại thời điểm đang xem, chèn đúng vị trí theo thời gian
  const addRowAtCurrentTime = () => {
    const start = now();
    const row = toRow({ start, end: start + DEFAULT_CUE_LENGTH, text: "" });
    setLangRows((list) => {
      const index = list.findIndex((r) => parseTimestamp(r.start) > start);
      return index === -1 ? [...list, row] : [...list.slice(0, index), row, ...list.slice(index)];
    });
    // Đợi render xong rồi focus ô nội dung của dòng mới
    setTimeout(() => document.getElementById(`cue-text-${row.key}`)?.focus(), 0);
  };

  const seekTo = (value) => {
    const t = parseTimestamp(value);
    if (videoRef.current && Number.isFinite(t)) videoRef.current.currentTime = t;
  };

  const sortRows = () =>
    setLangRows((list) => [...list].sort((a, b) => (parseTimestamp(a.start) || 0) - (parseTimestamp(b.start) || 0)));

  const handleImport = async (file) => {
    if (!file) return;
    try {
      const cues = await readSubtitleFile(file);
      if (currentRows.length && !window.confirm(`Thay ${currentRows.length} dòng hiện có bằng ${cues.length} dòng trong ${file.name}?`)) return;
      setLangRows(() => cues.map(toRow));
      setStatus({ type: "success", text: `Đã nhập ${cues.length} dòng từ ${file.name}.` });
    } catch (err) {
      setStatus({ type: "error", text: err.message });
    }
  };

  const handleExport = () => {
    const { cues, error } = rowsToCues(currentRows);
    if (error) return setStatus({ type: "error", text: error });
    const blob = new Blob([cuesToVtt(cues)], { type: "text/vtt" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = `${exportName}.${lang}.vtt`;
    a.click();
    URL.revokeObjectURL(url);
  };

  const handleClear = () => {
    if (currentRows.length && window.confirm("Xoá tất cả dòng phụ đề của ngôn ngữ này? (chưa mất cho tới khi bấm Lưu)")) {
      setLangRows(() => []);
    }
  };

  return (
    <div className="grid gap-6 lg:grid-cols-5">
      {/* Video xem trước: cột trái, dính khi cuộn danh sách dòng */}
      <div className="lg:col-span-2">
        <div className="space-y-3 lg:sticky lg:top-4">
          <div className="relative overflow-hidden rounded-lg bg-black shadow-xl shadow-black/30">
            <video
              ref={videoRef}
              src={src}
              poster={poster}
              controls
              className={`w-full ${isShort ? "mx-auto max-h-[60vh]" : "aspect-video"}`}
              onTimeUpdate={(e) => setCurrentTime(e.currentTarget.currentTime)}
              onSeeked={(e) => setCurrentTime(e.currentTarget.currentTime)}
            />
            {previewCues.length > 0 && (
              <div className="pointer-events-none absolute inset-x-0 bottom-12 flex flex-col items-center gap-1 px-[6%] text-center">
                {previewCues.map((cue, i) => (
                  <span key={i} className="whitespace-pre-line rounded bg-black/75 px-2 py-0.5 text-sm leading-snug text-white md:text-base">
                    {cue.text}
                  </span>
                ))}
              </div>
            )}
          </div>
          <div className="flex items-center justify-between gap-3 rounded-lg border border-fg/10 bg-fg/[0.05] p-3">
            <span className="font-mono text-sm text-fg-2">{formatTimestamp(currentTime)}</span>
            <button
              type="button"
              onClick={addRowAtCurrentTime}
              className="inline-flex items-center gap-2 rounded-full bg-red-500 px-4 py-2 text-xs font-semibold text-white transition hover:bg-red-600"
            >
              <i className="fa-solid fa-plus"></i> Thêm dòng tại đây
            </button>
          </div>
          <p className="text-xs text-fg-4">
            Mẹo: phát video, dừng ở chỗ có lời thoại rồi bấm "Thêm dòng tại đây". Nút <i className="fa-solid fa-clock"></i> cạnh mỗi mốc lấy đúng thời điểm đang xem.
          </p>
        </div>
      </div>

      {/* Danh sách dòng phụ đề */}
      <div className="space-y-4 lg:col-span-3">
        <div className="flex flex-wrap items-center gap-2">
          {SUBTITLE_LANGS.map(({ lang: l, label }) => (
            <button
              key={l}
              type="button"
              onClick={() => { setLang(l); setStatus(null); }}
              aria-pressed={lang === l}
              className={`rounded-full border px-4 py-1.5 text-sm font-semibold transition ${
                lang === l ? "border-red-400/70 bg-red-500/10 text-fg" : "border-fg/10 bg-fg/[0.03] text-fg-3 hover:bg-fg/[0.07]"
              }`}
            >
              {label}
              <span className="ml-1.5 text-xs font-normal text-fg-4">{(rows[l] || []).length}</span>
              {dirtyLangs.includes(l) && <span className="ml-1 text-red-400" title="Chưa lưu">•</span>}
            </button>
          ))}
          <div className="flex-grow" />
          <button type="button" onClick={() => importRef.current?.click()} className="rounded-full border border-fg/10 bg-fg/[0.06] px-3 py-1.5 text-xs font-semibold text-fg-2 transition hover:bg-fg/10 hover:text-fg">
            <i className="fa-solid fa-file-import mr-1"></i> Nhập .srt/.vtt
          </button>
          <input
            ref={importRef}
            type="file"
            accept=".srt,.vtt"
            className="hidden"
            onChange={(e) => {
              handleImport(e.target.files?.[0]);
              e.target.value = "";
            }}
          />
          <button type="button" onClick={handleExport} disabled={!currentRows.length} className="rounded-full border border-fg/10 bg-fg/[0.06] px-3 py-1.5 text-xs font-semibold text-fg-2 transition hover:bg-fg/10 hover:text-fg disabled:opacity-50">
            <i className="fa-solid fa-download mr-1"></i> Tải .vtt
          </button>
          <button type="button" onClick={sortRows} disabled={currentRows.length < 2} className="rounded-full border border-fg/10 bg-fg/[0.06] px-3 py-1.5 text-xs font-semibold text-fg-2 transition hover:bg-fg/10 hover:text-fg disabled:opacity-50">
            <i className="fa-solid fa-arrow-down-1-9 mr-1"></i> Sắp xếp
          </button>
          <button type="button" onClick={handleClear} disabled={!currentRows.length} className="rounded-full border border-fg/10 bg-fg/[0.06] px-3 py-1.5 text-xs font-semibold text-fg-2 transition hover:bg-red-500 hover:text-white disabled:opacity-50">
            <i className="fa-solid fa-trash mr-1"></i> Xoá hết
          </button>
        </div>

        {status && (
          <p className={`rounded-lg border px-3 py-2 text-sm ${
            status.type === "error" ? "border-red-400/40 bg-red-500/10 text-red-600 dark-mode:text-red-300" : "border-green-400/40 bg-green-500/10 text-green-700 dark-mode:text-green-300"
          }`}>
            {status.text}
          </p>
        )}

        {currentRows.length === 0 ? (
          <div className="rounded-lg border border-dashed border-fg/15 p-8 text-center text-sm text-fg-3">
            <i className="fa-solid fa-closed-captioning mb-2 block text-3xl text-fg-4"></i>
            Chưa có phụ đề {langInfo?.label}. Bấm "Thêm dòng tại đây" để tự soạn, hoặc nhập file .srt/.vtt.
          </div>
        ) : (
          <ol className="space-y-2">
            {currentRows.map((row, i) => {
              const start = parseTimestamp(row.start);
              const end = parseTimestamp(row.end);
              const playing = currentTime >= start && currentTime < end;
              const invalid = rowInvalid(row);
              return (
                <li
                  key={row.key}
                  className={`rounded-lg border p-3 transition ${
                    invalid ? "border-red-400/60 bg-red-500/5" : playing ? "border-red-400/40 bg-fg/[0.08]" : "border-fg/10 bg-fg/[0.03]"
                  }`}
                >
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="w-6 text-xs text-fg-4">{i + 1}</span>
                    {["start", "end"].map((field) => (
                      <div key={field} className="flex items-center gap-1">
                        <input
                          value={row[field]}
                          onChange={(e) => updateRow(row.key, field, e.target.value)}
                          aria-label={field === "start" ? "Bắt đầu" : "Kết thúc"}
                          className={`${inputClass} w-[118px] font-mono text-xs`}
                        />
                        <button
                          type="button"
                          onClick={() => updateRow(row.key, field, formatTimestamp(now()))}
                          title={`Đặt ${field === "start" ? "bắt đầu" : "kết thúc"} = thời điểm đang xem`}
                          className="flex h-7 w-7 items-center justify-center rounded-full text-fg-3 transition hover:bg-fg/10 hover:text-fg"
                        >
                          <i className="fa-solid fa-clock text-xs"></i>
                        </button>
                        {field === "start" && <span className="text-fg-4">→</span>}
                      </div>
                    ))}
                    <div className="flex-grow" />
                    <button
                      type="button"
                      onClick={() => seekTo(row.start)}
                      title="Xem từ dòng này"
                      className="flex h-7 w-7 items-center justify-center rounded-full text-fg-3 transition hover:bg-fg/10 hover:text-fg"
                    >
                      <i className="fa-solid fa-play text-xs"></i>
                    </button>
                    <button
                      type="button"
                      onClick={() => removeRow(row.key)}
                      title="Xoá dòng"
                      className="flex h-7 w-7 items-center justify-center rounded-full text-fg-3 transition hover:bg-red-500 hover:text-white"
                    >
                      <i className="fa-solid fa-xmark text-xs"></i>
                    </button>
                  </div>
                  <textarea
                    id={`cue-text-${row.key}`}
                    value={row.text}
                    onChange={(e) => updateRow(row.key, "text", e.target.value)}
                    placeholder="Nội dung phụ đề..."
                    maxLength={500}
                    rows={row.text.includes("\n") ? 2 : 1}
                    className={`${inputClass} mt-2 resize-y`}
                  />
                </li>
              );
            })}
          </ol>
        )}
      </div>
    </div>
  );
}
