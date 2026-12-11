import React, { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { SUBTITLE_LANGS, canEditSubtitles } from "../utils/subtitle";
import SubtitleWorkbench, { rowsToCues, snapshot, toRow } from "../components/video/SubtitleWorkbench";

const API_URL = process.env.REACT_APP_API_URL || "";

export default function SubtitleEditor({ user }) {
  const { id } = useParams();

  const [video, setVideo] = useState(null);
  const [loadError, setLoadError] = useState("");
  const [loading, setLoading] = useState(true);
  const [lang, setLang] = useState(SUBTITLE_LANGS[0].lang);
  const [rows, setRows] = useState({}); // { vi: [row], en: [row] }
  const [saved, setSaved] = useState({}); // snapshot lần lưu cuối, để biết có thay đổi chưa lưu
  const [saving, setSaving] = useState(false);
  const [status, setStatus] = useState(null); // { type: "error" | "success", text }

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setLoadError("");
    Promise.all([
      fetch(`${API_URL}/api/videos/watch/_/${id}`, { credentials: "include" }).then((res) => (res.ok ? res.json() : Promise.reject(new Error("Video không tồn tại")))),
      fetch(`${API_URL}/api/videos/subtitles/${id}`).then((res) => (res.ok ? res.json() : { subtitles: [] })),
    ])
      .then(([videoData, subData]) => {
        if (cancelled) return;
        const loaded = {};
        for (const { lang: l } of SUBTITLE_LANGS) {
          const track = (subData.subtitles || []).find((t) => t.lang === l);
          loaded[l] = (track?.cues || []).map(toRow);
        }
        setVideo(videoData.video);
        setRows(loaded);
        setSaved(Object.fromEntries(Object.entries(loaded).map(([l, r]) => [l, snapshot(r)])));
      })
      .catch((err) => !cancelled && setLoadError(err.message || "Không tải được video"))
      .finally(() => !cancelled && setLoading(false));
    return () => { cancelled = true; };
  }, [id]);

  const currentRows = rows[lang] || [];
  const dirtyLangs = SUBTITLE_LANGS.filter(({ lang: l }) => rows[l] && snapshot(rows[l]) !== saved[l]).map((x) => x.lang);
  const isDirty = dirtyLangs.includes(lang);

  // Rời trang khi còn thay đổi chưa lưu -> trình duyệt hỏi lại
  useEffect(() => {
    if (!dirtyLangs.length) return;
    const onBeforeUnload = (e) => {
      e.preventDefault();
      e.returnValue = "";
    };
    window.addEventListener("beforeunload", onBeforeUnload);
    return () => window.removeEventListener("beforeunload", onBeforeUnload);
  }, [dirtyLangs.length]);

  const handleSave = async () => {
    const { cues, error } = rowsToCues(currentRows);
    if (error) return setStatus({ type: "error", text: error });
    setSaving(true);
    setStatus(null);
    try {
      const res = await fetch(`${API_URL}/api/videos/subtitles/${id}/${lang}`, {
        method: "PUT",
        credentials: "include",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ cues }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) throw new Error(data.message || data.error || "Lưu phụ đề thất bại");
      // Server sắp lại theo thời gian và bỏ dòng trống -> hiện đúng như đã lưu
      const savedRows = cues.sort((a, b) => a.start - b.start || a.end - b.end).map(toRow);
      setRows((prev) => ({ ...prev, [lang]: savedRows }));
      setSaved((prev) => ({ ...prev, [lang]: snapshot(savedRows) }));
      setStatus({ type: "success", text: data.message || "Đã lưu phụ đề" });
    } catch (err) {
      setStatus({ type: "error", text: err.message });
    } finally {
      setSaving(false);
    }
  };

  if (loading) {
    return (
      <div className="flex min-h-[60vh] flex-col items-center justify-center gap-3">
        <div className="h-11 w-11 animate-spin rounded-full border-4 border-fg/20 border-t-red-500"></div>
        <p className="text-sm text-fg-2">Đang tải...</p>
      </div>
    );
  }

  const isOwner = video && canEditSubtitles(user, video.uploader?.user_id);
  if (loadError || !isOwner) {
    return (
      <div className="flex min-h-[60vh] items-center justify-center">
        <div className="max-w-sm rounded-lg border border-fg/10 bg-fg/[0.06] p-8 text-center shadow-xl shadow-black/20">
          <span className="mx-auto flex h-14 w-14 items-center justify-center rounded-full bg-red-500/15 text-2xl text-red-400">
            <i className={`fa-solid ${loadError ? "fa-triangle-exclamation" : "fa-lock"}`}></i>
          </span>
          <h2 className="mt-4 text-lg font-semibold text-fg">
            {loadError || (user ? "Bạn không có quyền sửa phụ đề video này" : "Bạn cần đăng nhập")}
          </h2>
          <p className="mt-1 text-sm text-fg-3">Chỉ người đăng video mới được thêm và sửa phụ đề.</p>
          <Link
            to={user || loadError ? "/main" : "/login"}
            className="mt-5 inline-block rounded-full bg-red-500 px-6 py-2.5 text-sm font-semibold text-white shadow-lg shadow-red-500/20 transition hover:bg-red-600"
          >
            {user || loadError ? "Về trang chủ" : "Đăng nhập"}
          </Link>
        </div>
      </div>
    );
  }

  const langInfo = SUBTITLE_LANGS.find((l) => l.lang === lang);
  const watchUrl = video.video_group === "short" ? `/shorts/${video.id}` : `/watch/${video.info.slug}/${video.id}`;

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col gap-4 rounded-lg border border-fg/10 bg-fg/[0.05] p-5 shadow-xl shadow-black/20 sm:flex-row sm:items-center sm:justify-between">
        <div className="min-w-0">
          <p className="text-xs font-semibold uppercase tracking-[0.18em] text-red-600 dark-mode:text-red-300">Creator studio</p>
          <h1 className="mt-1 text-2xl font-bold text-fg">Phụ đề</h1>
          <Link to={watchUrl} className="mt-1 block truncate text-sm text-fg-3 transition hover:text-fg">
            <i className="fa-solid fa-film mr-1.5"></i>{video.info.title}
          </Link>
        </div>
        <button
          type="button"
          onClick={handleSave}
          disabled={saving || !isDirty}
          className="inline-flex items-center justify-center gap-2 rounded-full bg-red-500 px-6 py-3 text-sm font-semibold text-white shadow-lg shadow-red-500/20 transition hover:bg-red-600 disabled:cursor-not-allowed disabled:opacity-50"
        >
          <i className={`fa-solid ${saving ? "fa-spinner fa-spin" : "fa-floppy-disk"}`}></i>
          {saving ? "Đang lưu..." : isDirty ? `Lưu ${langInfo.label}` : "Đã lưu"}
        </button>
      </div>

      <SubtitleWorkbench
        src={video.media.src}
        poster={video.media.thumb}
        isShort={video.video_group === "short"}
        rows={rows}
        setRows={setRows}
        lang={lang}
        setLang={setLang}
        dirtyLangs={dirtyLangs}
        status={status}
        setStatus={setStatus}
        exportName={video.info?.slug || id}
      />
    </div>
  );
}
