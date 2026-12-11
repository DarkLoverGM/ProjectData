import React, { useEffect, useRef, useState } from "react";

const API_URL = process.env.REACT_APP_API_URL || "";
// Giống giới hạn ở server/services/TagServices.js
export const MAX_TAGS = 10;
export const MAX_TAG_LENGTH = 30;

/** "Hành Động" -> "hanh-dong", dùng để so trùng giống server */
export function slugifyTag(name) {
  return String(name || "")
    .normalize("NFD")
    .replace(/[̀-ͯ]/g, "")
    .replace(/đ/g, "d")
    .replace(/Đ/g, "D")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "");
}

const cleanName = (text) => text.replace(/^#+/, "").replace(/\s+/g, " ").trim().slice(0, MAX_TAG_LENGTH);

/**
 * Ô nhập tag dạng chip. Enter hoặc dấu phẩy để thêm, Backspace khi ô trống để xoá tag cuối.
 * `value` là mảng tên tag.
 */
export default function TagInput({ value, onChange, disabled }) {
  const [text, setText] = useState("");
  const [suggestions, setSuggestions] = useState([]);
  const [popular, setPopular] = useState([]);
  const [highlight, setHighlight] = useState(-1);
  const [focused, setFocused] = useState(false);
  const inputRef = useRef(null);

  const full = value.length >= MAX_TAGS;
  const hasTag = (name) => value.some((t) => slugifyTag(t) === slugifyTag(name));

  useEffect(() => {
    fetch(`${API_URL}/api/tag?limit=12`)
      .then((res) => (res.ok ? res.json() : { tags: [] }))
      .then((data) => setPopular(data.tags || []))
      .catch(() => setPopular([]));
  }, []);

  // Gợi ý theo chữ đang gõ, chờ 200ms sau lần gõ cuối
  useEffect(() => {
    const keyword = cleanName(text);
    if (!slugifyTag(keyword)) {
      setSuggestions([]);
      return;
    }
    const controller = new AbortController();
    const timer = setTimeout(() => {
      fetch(`${API_URL}/api/tag/suggest?q=${encodeURIComponent(keyword)}`, { signal: controller.signal })
        .then((res) => (res.ok ? res.json() : { tags: [] }))
        .then((data) => {
          setSuggestions(data.tags || []);
          setHighlight(-1);
        })
        .catch(() => {});
    }, 200);
    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [text]);

  const addTag = (raw) => {
    const name = cleanName(raw);
    if (!slugifyTag(name) || hasTag(name) || full) {
      setText("");
      return;
    }
    onChange([...value, name]);
    setText("");
    setSuggestions([]);
  };

  const removeTag = (index) => onChange(value.filter((_, i) => i !== index));

  const visibleSuggestions = suggestions.filter((s) => !hasTag(s.name));

  const handleKeyDown = (e) => {
    if (e.key === "ArrowDown" && visibleSuggestions.length) {
      e.preventDefault();
      setHighlight((h) => (h + 1) % visibleSuggestions.length);
    } else if (e.key === "ArrowUp" && visibleSuggestions.length) {
      e.preventDefault();
      setHighlight((h) => (h <= 0 ? visibleSuggestions.length - 1 : h - 1));
    } else if (e.key === "Enter" || e.key === ",") {
      // Enter trong form sẽ submit, nên luôn chặn lại ở đây
      e.preventDefault();
      if (highlight >= 0 && visibleSuggestions[highlight]) addTag(visibleSuggestions[highlight].name);
      else if (text.trim()) addTag(text);
    } else if (e.key === "Backspace" && !text && value.length) {
      removeTag(value.length - 1);
    } else if (e.key === "Escape") {
      setSuggestions([]);
    }
  };

  // Dán "a, b, c" thì tách thành nhiều tag
  const handlePaste = (e) => {
    const pasted = e.clipboardData.getData("text");
    if (!pasted.includes(",")) return;
    e.preventDefault();
    const next = [...value];
    for (const part of pasted.split(",")) {
      const name = cleanName(part);
      if (next.length >= MAX_TAGS) break;
      if (slugifyTag(name) && !next.some((t) => slugifyTag(t) === slugifyTag(name))) next.push(name);
    }
    onChange(next);
  };

  const quickTags = popular.filter((t) => !hasTag(t.name)).slice(0, 8);

  return (
    <div>
      <div className="relative">
        <div
          onClick={() => inputRef.current?.focus()}
          className={`flex min-h-[48px] flex-wrap items-center gap-2 rounded-lg border bg-fg/[0.06] p-2 transition ${
            focused ? "border-red-400/60 bg-fg/[0.09]" : "border-fg/10"
          } ${disabled ? "opacity-60" : "cursor-text"}`}
        >
          {value.map((tag, index) => (
            <span
              key={tag}
              className="inline-flex items-center gap-1 rounded-full bg-red-500/15 py-1 pl-3 pr-1 text-sm text-red-700 dark-mode:text-red-100 ring-1 ring-red-400/30"
            >
              #{tag}
              <button
                type="button"
                disabled={disabled}
                onClick={(e) => {
                  e.stopPropagation();
                  removeTag(index);
                }}
                title={`Bỏ tag ${tag}`}
                className="flex h-5 w-5 items-center justify-center rounded-full text-red-700 dark-mode:text-red-200 transition hover:bg-red-500/30 hover:text-fg dark-mode:hover:text-fg"
              >
                <i className="fa-solid fa-xmark text-[10px]"></i>
              </button>
            </span>
          ))}
          <input
            ref={inputRef}
            id="tags"
            type="text"
            value={text}
            disabled={disabled || full}
            maxLength={MAX_TAG_LENGTH + 1}
            onChange={(e) => {
              // Gõ dấu phẩy trên mobile không kích hoạt keydown đúng, xử lý ở đây
              const v = e.target.value;
              if (v.includes(",")) addTag(v.replace(/,/g, ""));
              else setText(v);
            }}
            onKeyDown={handleKeyDown}
            onPaste={handlePaste}
            onFocus={() => setFocused(true)}
            onBlur={() => {
              setFocused(false);
              // Rời ô mà còn chữ thì thêm luôn (bấm gợi ý dùng mousedown nên không bị blur)
              if (text.trim()) addTag(text);
              setSuggestions([]);
            }}
            placeholder={full ? `Tối đa ${MAX_TAGS} tag` : value.length ? "Thêm tag..." : "vd: hành động, game, hài hước"}
            className="min-w-[140px] flex-1 bg-transparent px-1 py-1 text-sm text-fg outline-none placeholder:text-fg-4"
          />
        </div>

        {focused && visibleSuggestions.length > 0 && (
          <ul className="absolute left-0 right-0 top-full z-20 mt-1 overflow-hidden rounded-lg border border-fg/10 bg-surface-3 py-1 shadow-2xl shadow-black/40">
            {visibleSuggestions.map((s, i) => (
              <li key={s.slug}>
                <button
                  type="button"
                  // mousedown chạy trước blur nên chọn được gợi ý
                  onMouseDown={(e) => {
                    e.preventDefault();
                    addTag(s.name);
                  }}
                  className={`flex w-full items-center justify-between px-3 py-2 text-left text-sm transition ${
                    i === highlight ? "bg-fg/10 text-fg" : "text-fg-2 hover:bg-fg/[0.06]"
                  }`}
                >
                  <span>#{s.name}</span>
                  <span className="text-xs text-fg-4">{s.count} video</span>
                </button>
              </li>
            ))}
          </ul>
        )}
      </div>

      <div className="mt-2 flex items-center justify-between text-xs text-fg-4">
        <span>Enter hoặc dấu phẩy để thêm tag</span>
        <span className={full ? "text-red-400" : ""}>
          {value.length}/{MAX_TAGS}
        </span>
      </div>

      {!full && quickTags.length > 0 && (
        <div className="mt-3">
          <p className="mb-2 text-xs text-fg-3">Tag phổ biến</p>
          <div className="flex flex-wrap gap-2">
            {quickTags.map((t) => (
              <button
                key={t.slug}
                type="button"
                disabled={disabled}
                onClick={() => addTag(t.name)}
                className="rounded-full border border-fg/10 bg-fg/[0.04] px-3 py-1 text-xs text-fg-2 transition hover:bg-fg/[0.1] hover:text-fg"
              >
                + {t.name}
              </button>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
