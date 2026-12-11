/**
 * Phụ đề (CC): đọc file .srt / .vtt thành danh sách cue { start, end, text } (giây) và ngược lại.
 * Server lưu cue dạng JSON (server/services/SubtitleServices.js), không lưu file.
 */

// Thứ tự và tên hiển thị, giống SUBTITLE_LANGS phía server
export const SUBTITLE_LANGS = [
  { lang: "vi", label: "Tiếng Việt", short: "VI" },
  { lang: "en", label: "English", short: "EN" },
];

export const MAX_SUBTITLE_FILE_SIZE = 2 * 1024 * 1024;

/**
 * "01:02:03,456" | "01:02:03.456" | "02:03.4" | "75" -> giây. Sai định dạng -> NaN
 */
export function parseTimestamp(value) {
  const str = String(value ?? "").trim().replace(",", ".");
  if (!/^(\d+:){0,2}\d+(\.\d+)?$/.test(str)) return NaN;
  return str.split(":").reduce((total, part) => total * 60 + parseFloat(part), 0);
}

/** giây -> "00:01:02.345" (dạng WebVTT, cũng là dạng hiện trong trang soạn phụ đề) */
export function formatTimestamp(seconds) {
  const ms = Math.max(0, Math.round((Number(seconds) || 0) * 1000));
  const pad = (n, len = 2) => String(n).padStart(len, "0");
  const h = Math.floor(ms / 3600000);
  const m = Math.floor((ms % 3600000) / 60000);
  const s = Math.floor((ms % 60000) / 1000);
  return `${pad(h)}:${pad(m)}:${pad(s)}.${pad(ms % 1000, 3)}`;
}

/**
 * Đọc nội dung file .srt hoặc .vtt. Bỏ qua số thứ tự, header WEBVTT, NOTE/STYLE và tag định dạng (<i>, {\an8}...).
 * @returns {Array<{start: number, end: number, text: string}>}
 */
export function parseSubtitleFile(content) {
  const blocks = String(content)
    .replace(/^﻿/, "") // BOM của file lưu từ Notepad
    .replace(/\r\n?/g, "\n")
    .split(/\n{2,}/);

  const cues = [];
  for (const block of blocks) {
    const lines = block.split("\n").filter((l) => l.trim() !== "");
    const timeIndex = lines.findIndex((l) => l.includes("-->"));
    if (timeIndex === -1) continue; // WEBVTT, NOTE, STYLE, block hỏng

    // "00:00:01,000 --> 00:00:04,000 align:start" -> bỏ phần cài đặt vị trí phía sau
    const [rawStart, rawEnd] = lines[timeIndex].split("-->");
    const start = parseTimestamp(rawStart);
    const end = parseTimestamp((rawEnd || "").trim().split(/\s+/)[0]);
    const text = lines
      .slice(timeIndex + 1)
      .join("\n")
      .replace(/<[^>]+>/g, "")
      .replace(/\{\\[^}]*\}/g, "")
      .trim();

    if (Number.isFinite(start) && Number.isFinite(end) && end > start && text) {
      cues.push({ start, end, text });
    }
  }
  return cues.sort((a, b) => a.start - b.start);
}

/** Xuất file .vtt để người dùng tải về */
export function cuesToVtt(cues) {
  const body = cues
    .map((c) => `${formatTimestamp(c.start)} --> ${formatTimestamp(c.end)}\n${c.text}`)
    .join("\n\n");
  return `WEBVTT\n\n${body}\n`;
}

/** Đọc File (input type=file) thành cues. Lỗi -> throw Error có message tiếng Việt */
export async function readSubtitleFile(file) {
  if (!/\.(srt|vtt)$/i.test(file.name)) throw new Error("Phụ đề phải là file .srt hoặc .vtt");
  if (file.size > MAX_SUBTITLE_FILE_SIZE) throw new Error("File phụ đề tối đa 2MB");
  const cues = parseSubtitleFile(await file.text());
  if (!cues.length) throw new Error(`Không đọc được dòng phụ đề nào trong ${file.name}`);
  return cues;
}

/** Các dòng đang hiện tại thời điểm `time` (có thể chồng nhau nên trả về nhiều dòng) */
export function activeCues(cues, time) {
  return (cues || []).filter((c) => time >= c.start && time < c.end);
}

/**
 * Chỉ người đăng video (hoặc admin) mới được thêm / sửa phụ đề. Server kiểm tra lại khi lưu.
 * Thiếu id ở bất kỳ phía nào -> không cho (tránh String(undefined) === String(undefined)).
 */
export function canEditSubtitles(user, uploaderId) {
  if (!user) return false;
  if (user.role === "admin") return true;
  return user.id != null && uploaderId != null && String(user.id) === String(uploaderId);
}
