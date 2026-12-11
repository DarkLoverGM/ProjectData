import React, { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { useForm, Controller } from "react-hook-form";
import FileUploadPreview from "../components/video/UpThumb";
import TagInput from "../components/tag/TagInput";
import { uploadWithProgress } from "../utils/upload";
import { refreshSession } from "../utils/authFetch";
import { onUserRealtime } from "../utils/userRealtime";
import { AnimatePresence, motion } from "motion/react";
import { listItem, swap } from "../utils/motion";

/*
 * Studio: chỗ người đăng quản lý video của mình (API: server/controllers/StudioController.js).
 * - Xem mọi video kể cả đang bị chặn / ẩn, kèm số liệu
 * - Sửa tiêu đề, mô tả, tag, thumbnail, chế độ hiển thị (công khai / không công khai / riêng tư)
 * - Thay file video nhưng giữ nguyên id -> giữ lượt xem, like, bình luận
 * - Trao đổi với admin về từng video (lý do bị chặn, xin duyệt lại)
 * URL: /studio?video=<id>&tab=details|media|messages (thông báo từ admin trỏ thẳng tới đây)
 */
const API_URL = process.env.REACT_APP_API_URL || "";

// Giống giới hạn ở server/utils/videoUpload.js
const MAX_VIDEO_SIZE = { short: 200 * 1024 * 1024, main: 2048 * 1024 * 1024 };
const MAX_VIDEO_LABEL = { short: "200MB", main: "2GB" };
const MAX_IMAGE_SIZE = 5 * 1024 * 1024;
const MAX_TITLE = 100;
const MAX_DESCRIPTION = 5000;
const MAX_MESSAGE = 1000;

const STATES = {
  public: { label: "Công khai", icon: "fa-earth-asia", cls: "border-emerald-400/30 bg-emerald-500/15 text-emerald-700 dark-mode:text-emerald-300" },
  unlisted: { label: "Không công khai", icon: "fa-link", cls: "border-sky-400/30 bg-sky-500/15 text-sky-700 dark-mode:text-sky-300" },
  private: { label: "Riêng tư", icon: "fa-lock", cls: "border-fg/15 bg-fg/[0.08] text-fg-2" },
  blocked: { label: "Bị chặn", icon: "fa-ban", cls: "border-red-400/30 bg-red-500/15 text-red-700 dark-mode:text-red-300" },
  resubmitted: { label: "Chờ duyệt lại", icon: "fa-hourglass-half", cls: "border-amber-400/30 bg-amber-500/15 text-amber-700 dark-mode:text-amber-300" },
  hidden: { label: "Đã ẩn", icon: "fa-eye-slash", cls: "border-fg/15 bg-fg/[0.08] text-fg-2" },
};

const FILTERS = [
  { value: "all", label: "Tất cả" },
  { value: "public", label: "Công khai" },
  { value: "attention", label: "Cần xử lý" },
  { value: "hidden", label: "Ẩn / riêng tư" },
];
const needsAttention = (v) => v.state === "blocked" || v.state === "resubmitted";
const isHidden = (v) => ["hidden", "unlisted", "private"].includes(v.state);
// Người đăng xem được trên trang (riêng tư thì chỉ chính họ)
const watchable = (v) => ["public", "unlisted", "private"].includes(v.state);

// Giống Video.VISIBILITIES ở server-java
const VISIBILITY = [
  { value: "public", label: "Công khai", icon: "fa-earth-asia", hint: "Hiện ở trang chủ, tìm kiếm và kênh của bạn." },
  { value: "unlisted", label: "Không công khai", icon: "fa-link", hint: "Ẩn khỏi mọi danh sách, ai có link vẫn xem được." },
  { value: "private", label: "Riêng tư", icon: "fa-lock", hint: "Chỉ bạn xem được." },
];

const TABS = [
  { value: "details", label: "Chi tiết", icon: "fa-pen" },
  { value: "media", label: "Thay video", icon: "fa-arrows-rotate" },
  { value: "messages", label: "Trao đổi với admin", icon: "fa-comments" },
];

const inputClass =
  "w-full rounded-lg border border-fg/10 bg-fg/[0.06] p-3 text-fg outline-none transition placeholder:text-fg-4 focus:border-red-400/60 focus:bg-fg/[0.09] disabled:opacity-60";

const fmtNum = (n) => Number(n || 0).toLocaleString("vi-VN");
const fmtBytes = (b) => {
  const n = Number(b) || 0;
  if (n >= 1024 * 1024) return `${(n / (1024 * 1024)).toFixed(1)} MB`;
  if (n >= 1024) return `${Math.round(n / 1024)} KB`;
  return `${n} B`;
};
const fmtDate = (d) => (d ? new Date(d).toLocaleDateString("vi-VN") : "—");
const fmtDateTime = (d) => (d ? new Date(d).toLocaleString("vi-VN") : "");
const fmtClock = (sec) => {
  const s = Math.max(0, Math.floor(sec));
  const hh = Math.floor(s / 3600);
  const mm = Math.floor((s % 3600) / 60);
  const ss = String(s % 60).padStart(2, "0");
  return hh ? `${hh}:${String(mm).padStart(2, "0")}:${ss}` : `${mm}:${ss}`;
};
const watchUrl = (v) => (v.video_group === "short" ? `/shorts/${v.id}` : `/watch/${v.slug}/${v.id}`);

async function api(path, { method = "GET", body } = {}) {
  const res = await fetch(`${API_URL}${path}`, {
    method,
    credentials: "include",
    headers: body ? { "Content-Type": "application/json" } : undefined,
    body: body ? JSON.stringify(body) : undefined,
  });
  const data = await res.json().catch(() => ({}));
  return { ok: res.ok, status: res.status, data };
}

// XHR không đi qua authFetch: token hết hạn thì tự refresh rồi gửi lại 1 lần
async function upload(path, formData, onProgress, method) {
  let r = await uploadWithProgress(`${API_URL}${path}`, formData, onProgress, method);
  if (r.status === 401 && ["TOKEN_EXPIRED", "TOKEN_INVALID"].includes(r.data?.code) && (await refreshSession())) {
    onProgress(0);
    r = await uploadWithProgress(`${API_URL}${path}`, formData, onProgress, method);
  }
  return r;
}

const StateBadge = ({ state }) => {
  const s = STATES[state] || STATES.hidden;
  return (
    <span className={`inline-flex items-center gap-1 whitespace-nowrap rounded-full border px-2 py-0.5 text-[11px] font-semibold ${s.cls}`}>
      <i className={`fa-solid ${s.icon} text-[10px]`}></i>
      {s.label}
    </span>
  );
};

const CompressionBadge = ({ compression }) => {
  if (!compression || !compression.status || compression.status === "none") return null;
  const st = compression.status;
  const map = {
    queued: { label: "Chờ nén", icon: "fa-clock", cls: "border-sky-400/30 bg-sky-500/15 text-sky-600 dark-mode:text-sky-300" },
    processing: { label: "Đang nén...", icon: "fa-spinner fa-spin", cls: "border-amber-400/30 bg-amber-500/15 text-amber-600 dark-mode:text-amber-300" },
    done: {
      label: `Đã nén${compression.savedPercent > 0 ? ` -${compression.savedPercent}%` : ""}${compression.hlsQualities?.length ? ` · HLS ${compression.hlsQualities.join("/")}` : ""}`,
      icon: "fa-minimize",
      cls: "border-emerald-400/30 bg-emerald-500/15 text-emerald-600 dark-mode:text-emerald-300",
    },
    skipped: { label: "Bản gốc tối ưu", icon: "fa-check", cls: "border-fg/15 bg-fg/[0.08] text-fg-2" },
    failed: { label: "Nén lỗi", icon: "fa-triangle-exclamation", cls: "border-red-400/30 bg-red-500/15 text-red-600 dark-mode:text-red-300" },
  };
  const cfg = map[st];
  if (!cfg) return null;
  return (
    <span className={`inline-flex items-center gap-1 whitespace-nowrap rounded-full border px-2 py-0.5 text-[11px] font-semibold ${cfg.cls}`}>
      <i className={`fa-solid ${cfg.icon} text-[10px]`}></i>
      {cfg.label}
    </span>
  );
};

const StatCard = ({ icon, label, value, tone }) => (
  <div className={`rounded-lg border p-4 ${tone === "bad" ? "border-red-400/30 bg-red-500/10" : "border-fg/10 bg-fg/[0.05]"}`}>
    <p className="flex items-center gap-2 text-xs text-fg-3">
      <i className={`fa-solid ${icon}`}></i>
      {label}
    </p>
    <p className={`mt-1 text-2xl font-bold ${tone === "bad" ? "text-red-600 dark-mode:text-red-300" : "text-fg"}`}>{value}</p>
  </div>
);

const Notice = ({ status }) =>
  status ? (
    <p
      className={`rounded-lg border px-3 py-2 text-sm ${
        status.error
          ? "border-red-400/30 bg-red-500/10 text-red-700 dark-mode:text-red-300"
          : "border-emerald-400/30 bg-emerald-500/10 text-emerald-700 dark-mode:text-emerald-300"
      }`}
    >
      {status.text}
    </p>
  ) : null;

const ProgressBar = ({ value }) => (
  <div className="h-2 w-full overflow-hidden rounded-full bg-fg/10">
    <div className="h-full bg-red-500 transition-all" style={{ width: `${value}%` }} />
  </div>
);

/* ---------------- Danh sách video ---------------- */

function VideoRow({ video, active, onOpen }) {
  return (
    <button
      type="button"
      onClick={onOpen}
      className={`flex w-full items-center gap-3 rounded-lg border p-2.5 text-left transition sm:gap-4 ${
        active ? "border-red-400/50 bg-red-500/10" : "border-fg/10 bg-fg/[0.04] hover:bg-fg/[0.08]"
      }`}
    >
      <div className={`relative shrink-0 overflow-hidden rounded-md bg-black ${video.video_group === "short" ? "h-20 w-12" : "h-16 w-28 sm:h-20 sm:w-36"}`}>
        {video.thumbnail && <img src={video.thumbnail} alt="" loading="lazy" className="h-full w-full object-cover" />}
        {video.state !== "public" && <div className="absolute inset-0 bg-black/40" />}
      </div>
      <div className="min-w-0 flex-1">
        <p className="truncate text-sm font-semibold text-fg" title={video.title}>{video.title || "(không tên)"}</p>
        <div className="mt-1 flex flex-wrap items-center gap-1.5">
          <StateBadge state={video.state} />
          {video.video_group === "short" && (
            <span className="rounded-full border border-fg/10 px-2 py-0.5 text-[11px] text-fg-3">Short</span>
          )}
          {video.appealPending && (
            <span className="rounded-full border border-blue-400/30 bg-blue-500/10 px-2 py-0.5 text-[11px] text-blue-700 dark-mode:text-blue-300">
              <i className="fa-regular fa-clock mr-1"></i>Chờ admin trả lời
            </span>
          )}
        </div>
        <p className="mt-1.5 flex flex-wrap gap-x-3 gap-y-0.5 text-xs text-fg-3">
          <span><i className="fa-solid fa-eye mr-1"></i>{fmtNum(video.stats.view)}</span>
          <span><i className="fa-solid fa-thumbs-up mr-1"></i>{fmtNum(video.stats.likes)}</span>
          <span><i className="fa-solid fa-comment mr-1"></i>{fmtNum(video.stats.comments)}</span>
          <span className="hidden sm:inline">{fmtDate(video.uploadAt)}</span>
          {video.messages > 0 && <span><i className="fa-solid fa-comments mr-1"></i>{video.messages} tin</span>}
        </p>
      </div>
      <i className="fa-solid fa-chevron-right shrink-0 text-fg-4"></i>
    </button>
  );
}

/* ---------------- Tab: Chi tiết ---------------- */

const formValues = (v) => ({
  title: v.title,
  description: v.description,
  tags: v.tags,
  membersOnly: !!v.members_only,
  visibility: v.visibility || "public",
});

function DetailsTab({ video, onSaved }) {
  const { register, control, handleSubmit, watch, reset, formState: { isDirty, isSubmitting: saving } } = useForm({
    defaultValues: formValues(video),
  });
  const [thumbFile, setThumbFile] = useState(null);
  const [progress, setProgress] = useState(0);
  const [status, setStatus] = useState(null);
  const [title, description, visibility] = watch(["title", "description", "visibility"]); // bộ đếm ký tự + ô đang chọn

  const dirty = !!thumbFile || isDirty;

  const pickThumb = (file) => {
    if (!file.type.startsWith("image/")) return setStatus({ error: true, text: "Thumbnail phải là file ảnh." });
    if (file.size > MAX_IMAGE_SIZE) return setStatus({ error: true, text: "Thumbnail tối đa 5MB." });
    setStatus(null);
    setThumbFile(file);
  };

  const save = async (values) => {
    const fd = new FormData();
    fd.append("title", values.title.trim());
    fd.append("description", values.description);
    fd.append("tags", JSON.stringify(values.tags));
    fd.append("visibility", values.visibility);
    if (video.video_group !== "short") fd.append("membersOnly", String(values.membersOnly));
    if (thumbFile) fd.append("thumb", thumbFile);
    setStatus(null);
    try {
      const { ok, data } = await upload(`/api/studio/videos/${video.id}`, fd, setProgress, "PATCH");
      if (!ok) return setStatus({ error: true, text: data.message || "Lưu thất bại." });
      setThumbFile(null);
      reset(formValues(data.video));
      setStatus({ text: "Đã lưu thay đổi." });
      onSaved(data.video);
    } catch (err) {
      setStatus({ error: true, text: err.message });
    } finally {
      setProgress(0);
    }
  };

  const invalid = (errors) => setStatus({ error: true, text: errors.title.message });

  return (
    <form onSubmit={handleSubmit(save, invalid)} noValidate className="space-y-4">
      <label className="block space-y-1.5">
        <span className="flex justify-between text-sm font-medium text-fg">
          Tiêu đề <span className="text-xs text-fg-4">{title.length}/{MAX_TITLE}</span>
        </span>
        <input
          className={inputClass}
          maxLength={MAX_TITLE}
          disabled={saving}
          {...register("title", { validate: (v) => !!v.trim() || "Tiêu đề không được để trống." })}
        />
      </label>
      <label className="block space-y-1.5">
        <span className="flex justify-between text-sm font-medium text-fg">
          Mô tả <span className="text-xs text-fg-4">{description.length}/{MAX_DESCRIPTION}</span>
        </span>
        <textarea
          className={`${inputClass} min-h-[120px] resize-y`}
          maxLength={MAX_DESCRIPTION}
          disabled={saving}
          {...register("description")}
        />
      </label>
      <div className="space-y-1.5">
        <span className="text-sm font-medium text-fg">Tag</span>
        <Controller
          name="tags"
          control={control}
          render={({ field }) => <TagInput value={field.value} onChange={field.onChange} disabled={saving} />}
        />
      </div>
      <fieldset className="space-y-1.5">
        <legend className="mb-1.5 text-sm font-medium text-fg">Chế độ hiển thị</legend>
        <div className="grid gap-2 sm:grid-cols-3">
          {VISIBILITY.map((o) => (
            <label
              key={o.value}
              className={`flex cursor-pointer items-start gap-2.5 rounded-lg border p-3 transition ${
                visibility === o.value ? "border-red-400/60 bg-red-500/10" : "border-fg/10 bg-fg/[0.04] hover:bg-fg/[0.08]"
              }`}
            >
              <input type="radio" value={o.value} className="mt-1 h-4 w-4 accent-red-500" disabled={saving} {...register("visibility")} />
              <span>
                <span className="flex items-center gap-1.5 text-sm font-medium text-fg">
                  <i className={`fa-solid ${o.icon} text-xs text-fg-3`}></i>{o.label}
                </span>
                <span className="block text-xs text-fg-3">{o.hint}</span>
              </span>
            </label>
          ))}
        </div>
        {(video.state === "hidden" || video.state === "blocked" || video.state === "resubmitted") && (
          <p className="text-xs text-fg-3">Video đang bị admin ẩn / chặn: chế độ này chỉ có tác dụng khi video được hiện lại.</p>
        )}
      </fieldset>
      {video.video_group !== "short" && (
        <label className="flex cursor-pointer items-start gap-3 rounded-lg border border-amber-400/30 bg-amber-500/[0.07] p-3">
          <input type="checkbox" className="mt-1 h-4 w-4 accent-amber-500" disabled={saving} {...register("membersOnly")} />
          <span>
            <span className="flex items-center gap-1.5 text-sm font-medium text-fg">
              <i className="fa-solid fa-crown text-amber-500"></i>Chỉ dành cho hội viên
            </span>
            <span className="block text-xs text-fg-3">
              Chỉ hội viên kênh mới xem được, người khác thấy lời mời tham gia. Cần có ít nhất 1 gói ở{" "}
              <Link to="/studio/monetization" className="font-semibold underline">Kiếm tiền</Link>.
            </span>
          </span>
        </label>
      )}
      <div className="grid gap-3 sm:grid-cols-2">
        <div className="space-y-1.5">
          <span className="text-sm font-medium text-fg">Thumbnail hiện tại</span>
          <div className="aspect-video overflow-hidden rounded-lg border border-fg/10 bg-black">
            {video.thumbnail && <img src={video.thumbnail} alt="" className="h-full w-full object-cover" />}
          </div>
        </div>
        <FileUploadPreview
          name="studio-thumb"
          label="Thumbnail mới (tuỳ chọn)"
          hint="JPG, PNG, WebP · tối đa 5MB"
          accept="image/*"
          icon="fa-image"
          file={thumbFile}
          onFileSelect={pickThumb}
          disabled={saving}
        />
      </div>
      {saving && thumbFile && <ProgressBar value={progress} />}
      <Notice status={status} />
      <div className="flex flex-wrap items-center gap-2">
        <button
          type="submit"
          disabled={!dirty || saving}
          className="rounded-full bg-red-500 px-5 py-2 text-sm font-semibold text-white transition hover:bg-red-600 disabled:opacity-50"
        >
          {saving ? "Đang lưu..." : "Lưu thay đổi"}
        </button>
        <Link
          to={`/subtitles/${video.id}`}
          className="rounded-full border border-fg/10 bg-fg/[0.06] px-4 py-2 text-sm font-semibold text-fg-2 transition hover:bg-fg/[0.12]"
        >
          <i className="fa-solid fa-closed-captioning mr-1.5"></i>Sửa phụ đề
        </Link>
      </div>
      {video.state === "blocked" && (
        <p className="text-xs text-fg-3">
          Video đang bị chặn. Sửa xong (nếu lỗi nằm ở tiêu đề / thumbnail), hãy vào tab <strong>Trao đổi với admin</strong> để gửi yêu cầu duyệt lại.
        </p>
      )}
    </form>
  );
}

/* ---------------- Tab: Thay video ---------------- */

function MediaTab({ video, onSaved }) {
  const [videoFile, setVideoFile] = useState(null);
  const [thumbFile, setThumbFile] = useState(null);
  const [saving, setSaving] = useState(false);
  const [progress, setProgress] = useState(0);
  const [status, setStatus] = useState(null);
  const group = video.video_group === "short" ? "short" : "main";
  const blocked = video.state === "blocked" || video.state === "resubmitted";

  const pickVideo = (file) => {
    if (!file.type.startsWith("video/")) return setStatus({ error: true, text: "File video không hợp lệ." });
    if (file.size > MAX_VIDEO_SIZE[group]) return setStatus({ error: true, text: `Video tối đa ${MAX_VIDEO_LABEL[group]}.` });
    setStatus(null);
    setVideoFile(file);
  };
  const pickThumb = (file) => {
    if (!file.type.startsWith("image/")) return setStatus({ error: true, text: "Thumbnail phải là file ảnh." });
    if (file.size > MAX_IMAGE_SIZE) return setStatus({ error: true, text: "Thumbnail tối đa 5MB." });
    setStatus(null);
    setThumbFile(file);
  };

  const submit = async () => {
    if (!videoFile) return;
    if (!window.confirm("Thay file video? File cũ sẽ bị xoá, lượt xem / like / bình luận được giữ nguyên.")) return;
    const fd = new FormData();
    fd.append("video", videoFile);
    if (thumbFile) fd.append("thumb", thumbFile);
    setSaving(true);
    setStatus(null);
    try {
      const { ok, data } = await upload(`/api/studio/videos/${video.id}/media`, fd, setProgress);
      if (!ok) return setStatus({ error: true, text: data.message || "Thay video thất bại." });
      setVideoFile(null);
      setThumbFile(null);
      setStatus({
        text: blocked
          ? "Đã thay video và gửi yêu cầu duyệt lại. Video sẽ hiện lại khi admin duyệt."
          : "Đã thay video. Admin sẽ xem lại nội dung mới.",
      });
      onSaved(data.video);
    } catch (err) {
      setStatus({ error: true, text: err.message });
    } finally {
      setSaving(false);
      setProgress(0);
    }
  };

  return (
    <div className="space-y-4">
      <div className="grid gap-3 rounded-lg border border-fg/10 bg-fg/[0.04] p-4 text-sm sm:grid-cols-2">
        <div>
          <p className="mb-1 font-semibold text-emerald-700 dark-mode:text-emerald-300">
            <i className="fa-solid fa-check mr-1.5"></i>Giữ nguyên
          </p>
          <ul className="space-y-0.5 text-fg-2">
            <li>{fmtNum(video.stats.view)} lượt xem, {fmtNum(video.stats.likes)} lượt thích</li>
            <li>{fmtNum(video.stats.comments)} bình luận</li>
            <li>Link video, tiêu đề, mô tả, tag</li>
            <li>Video trong thư viện của người xem</li>
          </ul>
        </div>
        <div>
          <p className="mb-1 font-semibold text-amber-700 dark-mode:text-amber-300">
            <i className="fa-solid fa-triangle-exclamation mr-1.5"></i>Lưu ý
          </p>
          <ul className="space-y-0.5 text-fg-2">
            <li>File cũ bị xoá, không khôi phục được</li>
            <li>{blocked ? "Video vẫn ẩn cho tới khi admin duyệt lại" : "Admin sẽ duyệt lại nội dung mới"}</li>
            <li>Mốc bỏ qua OP/ED bị xoá; kiểm tra lại phụ đề nếu thời lượng khác</li>
          </ul>
        </div>
      </div>

      <div className="grid gap-3 sm:grid-cols-2">
        <FileUploadPreview
          name="studio-video"
          label="File video mới"
          hint={`${group === "short" ? "Short" : "Video dài"} · tối đa ${MAX_VIDEO_LABEL[group]}`}
          accept="video/*"
          icon="fa-film"
          file={videoFile}
          onFileSelect={pickVideo}
          disabled={saving}
          vertical={group === "short"}
        />
        <FileUploadPreview
          name="studio-media-thumb"
          label="Thumbnail mới (tuỳ chọn)"
          hint="Bỏ trống để giữ thumbnail cũ"
          accept="image/*"
          icon="fa-image"
          file={thumbFile}
          onFileSelect={pickThumb}
          disabled={saving}
        />
      </div>
      {saving && (
        <div className="space-y-1">
          <ProgressBar value={progress} />
          <p className="text-xs text-fg-3">Đang tải lên {progress}%</p>
        </div>
      )}
      <Notice status={status} />
      <button
        type="button"
        onClick={submit}
        disabled={!videoFile || saving}
        className="rounded-full bg-red-500 px-5 py-2 text-sm font-semibold text-white transition hover:bg-red-600 disabled:opacity-50"
      >
        <i className="fa-solid fa-arrows-rotate mr-1.5"></i>
        {blocked ? "Thay video & gửi duyệt lại" : "Thay video"}
      </button>

      {/* Nén video hiện tại bằng media-service (FFmpeg) */}
      <CompressPanel video={video} onCompressed={() => onSaved()} />
    </div>
  );
}

function CompressPanel({ video, onCompressed }) {
  const [preset, setPreset] = useState("balanced");
  const [busy, setBusy] = useState(false);
  const [msg, setMsg] = useState(null);
  const c = video.compression;
  const inProgress = c?.status === "queued" || c?.status === "processing";

  const trigger = async () => {
    setBusy(true);
    setMsg(null);
    const { ok, data } = await api(`/api/studio/videos/${video.id}/compress`, {
      method: "POST",
      body: { preset },
    }).catch(() => ({ ok: false, data: {} }));
    setBusy(false);
    if (!ok) return setMsg({ error: true, text: data.message || "Không thể đưa video vào hàng đợi nén." });
    setMsg({ text: "Đã đưa video vào hàng đợi nén FFmpeg! Trang sẽ tự cập nhật khi hoàn tất." });
    onCompressed();
  };

  return (
    <div className="mt-4 rounded-xl border border-fg/10 bg-fg/[0.04] p-4 space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <p className="text-sm font-bold text-fg">
            <i className="fa-solid fa-minimize mr-1.5 text-emerald-500"></i>
            Tối ưu Nén &amp; Tạo HLS Adaptive Bitrate (FFmpeg H.264)
          </p>
          <p className="text-xs text-fg-3">
            Giảm dung lượng MP4 FastStart đồng thời tách luồng HLS đa độ phân giải (360p / 720p / 1080p) tự động đổi nét theo mạng.
          </p>
        </div>
        <CompressionBadge compression={c} />
      </div>

      {c && (c.originalSize || c.compressedSize) && (
        <div className="flex flex-wrap gap-3 rounded-lg bg-surface-2 px-3 py-2 text-xs text-fg-2">
          {c.originalSize > 0 && <span>Gốc: <strong>{fmtBytes(c.originalSize)}</strong></span>}
          {c.compressedSize > 0 && <span>Sau nén: <strong className="text-emerald-500">{fmtBytes(c.compressedSize)}</strong></span>}
          {c.width > 0 && c.height > 0 && <span>{c.width}×{c.height}</span>}
          {c.codec && <span className="uppercase">{c.codec}</span>}
          {c.hlsQualities?.length > 0 && (
            <span className="font-mono font-bold text-cyan-400">
              HLS ABR: {c.hlsQualities.join(" / ")}
            </span>
          )}
        </div>
      )}

      <div className="flex flex-wrap items-center gap-2">
        <select
          value={preset}
          onChange={(e) => setPreset(e.target.value)}
          disabled={busy || inProgress}
          className="h-9 rounded-lg border border-fg/10 bg-surface-3 px-3 text-xs font-semibold text-fg"
        >
          <option value="balanced">Cân bằng (720p · CRF 27)</option>
          <option value="compact">Siêu gọn (480p · CRF 30)</option>
          <option value="high">Chất lượng cao (1080p · CRF 23)</option>
        </select>
        <button
          type="button"
          onClick={trigger}
          disabled={busy || inProgress}
          className="rounded-full bg-emerald-600 px-4 py-2 text-xs font-bold text-white transition hover:bg-emerald-700 disabled:opacity-50"
        >
          <i className={`fa-solid mr-1.5 ${busy || inProgress ? "fa-spinner fa-spin" : "fa-bolt"}`}></i>
          {inProgress ? "Đang xử lý nén & HLS..." : "Nén & Tạo HLS ABR"}
        </button>
      </div>
      <Notice status={msg} />
    </div>
  );
}

/* ---------------- Tab: Trao đổi với admin ---------------- */

function MessagesTab({ video, onSent }) {
  const { register, handleSubmit, watch, reset, formState: { isSubmitting: sending } } = useForm({
    defaultValues: { content: "", resubmit: false },
  });
  const text = watch("content");
  const [status, setStatus] = useState(null);
  const endRef = useRef(null);

  useEffect(() => {
    endRef.current?.scrollIntoView({ block: "nearest" });
  }, [video.messages.length]);

  const send = async ({ content, resubmit }) => {
    setStatus(null);
    const { ok, data } = await api(`/api/studio/videos/${video.id}/messages`, {
      method: "POST",
      body: { content, resubmit },
    }).catch(() => ({ ok: false, data: {} }));
    if (!ok) return setStatus({ error: true, text: data.message || "Gửi thất bại." });
    reset();
    onSent();
  };

  return (
    <div className="space-y-3">
      <div className="max-h-[360px] space-y-2 overflow-y-auto rounded-lg border border-fg/10 bg-fg/[0.03] p-3">
        {video.messages.length === 0 ? (
          <p className="py-6 text-center text-sm text-fg-3">
            <i className="fa-regular fa-comments mb-2 block text-2xl text-fg-4"></i>
            Chưa có trao đổi nào. Bạn có thể hỏi admin về video này, giải thích hoặc xin duyệt lại.
          </p>
        ) : (
          video.messages.map((m) =>
            m.role === "system" ? (
              <p key={m.id} className="mx-auto max-w-[90%] text-center text-[11px] text-fg-3">
                <i className="fa-solid fa-circle-info mr-1"></i>
                {m.content} · {fmtDateTime(m.created_at)}
              </p>
            ) : (
              <div key={m.id} className={`flex ${m.role === "creator" ? "justify-end" : "justify-start"}`}>
                <div
                  className={`max-w-[85%] rounded-2xl px-3 py-2 text-sm ${
                    m.role === "creator"
                      ? "rounded-br-sm bg-red-500 text-white"
                      : "rounded-bl-sm border border-blue-400/30 bg-blue-500/10 text-fg"
                  }`}
                >
                  <p className={`mb-0.5 text-[11px] font-semibold ${m.role === "creator" ? "text-white/80" : "text-blue-700 dark-mode:text-blue-300"}`}>
                    {m.role === "creator" ? "Bạn" : <><i className="fa-solid fa-shield-halved mr-1"></i>Quản trị viên</>}
                  </p>
                  <p className="whitespace-pre-wrap break-words">{m.content}</p>
                  <p className={`mt-1 text-[10px] ${m.role === "creator" ? "text-white/70" : "text-fg-4"}`}>{fmtDateTime(m.created_at)}</p>
                </div>
              </div>
            )
          )
        )}
        <div ref={endRef} />
      </div>

      {video.appealPending && (
        <p className="text-xs text-blue-700 dark-mode:text-blue-300">
          <i className="fa-regular fa-clock mr-1"></i>Admin chưa trả lời. Bạn sẽ nhận thông báo khi có phản hồi.
        </p>
      )}

      <form onSubmit={handleSubmit(send)} className="space-y-2">
        <textarea
          className={`${inputClass} min-h-[80px] resize-y`}
          placeholder={
            video.state === "blocked"
              ? "Giải thích với admin hoặc cho biết bạn đã sửa gì..."
              : "Nhắn cho admin về video này..."
          }
          maxLength={MAX_MESSAGE}
          disabled={sending}
          {...register("content", { validate: (v) => !!v.trim() })}
        />
        <div className="flex flex-wrap items-center justify-between gap-2">
          {video.state === "blocked" ? (
            <label className="flex items-center gap-2 text-sm text-fg-2">
              <input type="checkbox" {...register("resubmit")} className="accent-red-500" />
              Tôi đã sửa video, xin duyệt lại
            </label>
          ) : (
            <span className="text-xs text-fg-4">{text.length}/{MAX_MESSAGE}</span>
          )}
          <button
            type="submit"
            disabled={!text.trim() || sending}
            className="rounded-full bg-red-500 px-5 py-2 text-sm font-semibold text-white transition hover:bg-red-600 disabled:opacity-50"
          >
            <i className="fa-solid fa-paper-plane mr-1.5"></i>
            {sending ? "Đang gửi..." : "Gửi"}
          </button>
        </div>
        <Notice status={status} />
      </form>
    </div>
  );
}

/* ---------------- Khung quản lý 1 video ---------------- */

function VideoPanel({ videoId, initialTab, onClose, onChanged }) {
  const [video, setVideo] = useState(null);
  const [error, setError] = useState("");
  const [tab, setTab] = useState(initialTab || "details");
  const playerRef = useRef(null);

  const load = useCallback(async () => {
    const { ok, data } = await api(`/api/studio/videos/${videoId}`).catch(() => ({ ok: false, data: {} }));
    if (!ok) return setError(data.message || "Không tải được video.");
    setVideo(data);
  }, [videoId]);

  useEffect(() => {
    setVideo(null);
    setError("");
    load();
  }, [load]);

  // Admin trả lời / chặn / hiện lại video đang mở -> tải lại ngay (tin nhắn hiện luôn trong tab Trao đổi)
  useEffect(
    () =>
      onUserRealtime((ev) => {
        if ((ev.type === "studio:video" && ev.videoId === videoId) || ev.type === "realtime:reconnected") load();
      }),
    [videoId, load]
  );

  // Đổi video thì về tab Chi tiết, trừ khi link chỉ định tab (vd. thông báo -> tab Trao đổi)
  useEffect(() => {
    setTab(initialTab || "details");
  }, [initialTab, videoId]);

  const changed = (updated) => {
    if (updated) setVideo(updated);
    else load();
    onChanged();
  };

  const seek = (t) => {
    const p = playerRef.current;
    if (!p) return;
    p.currentTime = t;
    p.scrollIntoView({ block: "nearest", behavior: "smooth" });
  };

  if (error) {
    return (
      <div className="rounded-lg border border-fg/10 bg-fg/[0.05] p-6 text-center text-sm text-fg-3">
        {error}
        <button type="button" onClick={onClose} className="mt-3 block w-full text-red-500 hover:underline">Đóng</button>
      </div>
    );
  }
  if (!video) return <div className="h-64 animate-pulse rounded-lg bg-fg/[0.06]" />;

  const m = video.moderation;
  const blocked = video.state === "blocked" || video.state === "resubmitted";
  const msgCount = video.messages.filter((x) => x.role !== "system").length;

  return (
    <section className="rounded-lg border border-fg/10 bg-surface-1 p-4 shadow-xl shadow-black/20 sm:p-5">
      <header className="mb-4 flex items-start gap-3">
        <div className="min-w-0 flex-1">
          <h2 className="break-words text-lg font-bold text-fg">{video.title}</h2>
          <div className="mt-1 flex flex-wrap items-center gap-2 text-xs text-fg-3">
            <StateBadge state={video.state} />
            <CompressionBadge compression={video.compression} />
            <span>Đăng {fmtDate(video.uploadAt)}</span>
            {video.media_updated_at && <span>· Thay file {fmtDate(video.media_updated_at)}</span>}
            {watchable(video) && (
              <Link to={watchUrl(video)} className="text-red-600 hover:underline dark-mode:text-red-300">
                Xem trên trang <i className="fa-solid fa-arrow-up-right-from-square text-[10px]"></i>
              </Link>
            )}
          </div>
        </div>
        <button
          type="button"
          onClick={onClose}
          title="Đóng"
          className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full border border-fg/10 bg-fg/[0.06] text-fg-2 transition hover:bg-fg/[0.12]"
        >
          <i className="fa-solid fa-xmark"></i>
        </button>
      </header>

      {blocked && m && (
        <div
          className={`mb-4 rounded-lg border p-4 text-sm ${
            video.state === "blocked" ? "border-red-400/30 bg-red-500/10" : "border-amber-400/30 bg-amber-500/10"
          }`}
        >
          <p className={`font-semibold ${video.state === "blocked" ? "text-red-700 dark-mode:text-red-300" : "text-amber-700 dark-mode:text-amber-300"}`}>
            {video.state === "blocked"
              ? <><i className="fa-solid fa-ban mr-1.5"></i>Video bị chặn ngày {fmtDate(m.at)}</>
              : <><i className="fa-solid fa-hourglass-half mr-1.5"></i>Đã gửi duyệt lại, đang chờ admin xem</>}
          </p>
          <p className="mt-2 text-fg-2">{video.state === "blocked" ? "Vi phạm" : "Lần trước vi phạm"}:</p>
          <div className="mt-1 flex flex-wrap gap-1.5">
            {m.rules.map((r) => (
              <span key={r.id} className="rounded-full border border-fg/15 bg-fg/[0.06] px-2 py-0.5 text-xs text-fg">{r.label}</span>
            ))}
          </div>
          {m.note && <p className="mt-2 whitespace-pre-wrap text-fg-2"><strong className="text-fg">Ghi chú của admin:</strong> {m.note}</p>}
          {m.at_time != null && (
            <button type="button" onClick={() => seek(m.at_time)} className="mt-2 text-xs font-semibold text-red-600 hover:underline dark-mode:text-red-300">
              <i className="fa-solid fa-play mr-1"></i>Mốc vi phạm: {fmtClock(m.at_time)}
            </button>
          )}
          {video.state === "blocked" && (
            <p className="mt-3 text-xs text-fg-3">
              Bạn có thể <button type="button" className="font-semibold underline" onClick={() => setTab("media")}>thay bằng video khác</button>{" "}
              (giữ nguyên lượt xem, like, bình luận) hoặc{" "}
              <button type="button" className="font-semibold underline" onClick={() => setTab("messages")}>phản hồi admin</button>.
            </p>
          )}
        </div>
      )}

      <div className={`mb-4 overflow-hidden rounded-lg bg-black ${video.video_group === "short" ? "mx-auto aspect-[9/16] max-h-[360px]" : "aspect-video"}`}>
        <video ref={playerRef} key={video.src} src={video.src} poster={video.thumbnail} controls preload="metadata" className="h-full w-full object-contain" />
      </div>

      <div className="mb-3 grid grid-cols-3 gap-2 text-center">
        <div className="rounded-lg bg-fg/[0.05] p-2"><p className="text-lg font-bold text-fg">{fmtNum(video.stats.view)}</p><p className="text-[11px] text-fg-3">Lượt xem</p></div>
        <div className="rounded-lg bg-fg/[0.05] p-2"><p className="text-lg font-bold text-fg">{fmtNum(video.stats.likes)}</p><p className="text-[11px] text-fg-3">Lượt thích</p></div>
        <div className="rounded-lg bg-fg/[0.05] p-2"><p className="text-lg font-bold text-fg">{fmtNum(video.stats.comments)}</p><p className="text-[11px] text-fg-3">Bình luận</p></div>
      </div>

      <div role="tablist" className="mb-4 flex gap-1 overflow-x-auto border-b border-fg/10">
        {TABS.map((t) => (
          <button
            key={t.value}
            role="tab"
            type="button"
            aria-selected={tab === t.value}
            onClick={() => setTab(t.value)}
            className={`relative -mb-px flex shrink-0 items-center gap-1.5 px-3 py-2 text-sm font-medium transition ${
              tab === t.value ? "text-fg" : "text-fg-3 hover:text-fg"
            }`}
          >
            {tab === t.value && (
              <motion.span layoutId="studio-tab" className="absolute inset-x-0 bottom-0 h-0.5 bg-red-500" />
            )}
            <i className={`fa-solid ${t.icon} text-xs`}></i>
            {t.label}
            {t.value === "messages" && msgCount > 0 && (
              <span className="rounded-full bg-fg/10 px-1.5 text-[10px]">{msgCount}</span>
            )}
          </button>
        ))}
      </div>

      <AnimatePresence mode="wait" initial={false}>
        <motion.div key={tab} {...swap}>
          {tab === "details" && <DetailsTab key={video.id} video={video} onSaved={changed} />}
          {tab === "media" && <MediaTab key={video.id} video={video} onSaved={changed} />}
          {tab === "messages" && <MessagesTab video={video} onSent={() => changed()} />}
        </motion.div>
      </AnimatePresence>
    </section>
  );
}

/* ---------------- Trang Studio ---------------- */

export default function Studio() {
  const [params, setParams] = useSearchParams();
  const [data, setData] = useState(null);
  const [authError, setAuthError] = useState(false);
  const [loadError, setLoadError] = useState("");
  const [filter, setFilter] = useState("all");
  const [search, setSearch] = useState("");
  const selectedId = params.get("video");
  const initialTab = params.get("tab");

  const load = useCallback(async () => {
    try {
      const { ok, status, data: body } = await api("/api/studio/videos");
      if (status === 401 || status === 403) return setAuthError(true);
      if (!ok) return setLoadError(body.message || "Không tải được danh sách video.");
      setLoadError("");
      setData(body);
    } catch {
      setLoadError("Không kết nối được tới máy chủ.");
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  // Sự kiện từ admin qua /ws/user: cập nhật danh sách + báo nhỏ. Chỉ kết nối khi đã tải được Studio (đã đăng nhập)
  const [live, setLive] = useState(null);
  const authorized = !!data;
  useEffect(() => {
    if (!authorized) return;
    return onUserRealtime((ev) => {
      if (ev.type === "realtime:reconnected") return load();
      if (ev.type !== "studio:video") return;
      load();
      setLive({ videoId: ev.videoId, title: ev.title, content: ev.content });
    });
  }, [authorized, load]);
  useEffect(() => {
    if (!live) return;
    const t = setTimeout(() => setLive(null), 15000);
    return () => clearTimeout(t);
  }, [live]);

  const shown = useMemo(() => {
    const items = data?.items || [];
    const q = search.trim().toLowerCase();
    return items.filter((v) => {
      if (filter === "public" && v.state !== "public") return false;
      if (filter === "attention" && !needsAttention(v)) return false;
      if (filter === "hidden" && !isHidden(v)) return false;
      return !q || v.title.toLowerCase().includes(q);
    });
  }, [data, filter, search]);

  const open = (id) => setParams({ video: id });
  const close = () => setParams({});

  if (authError) {
    return (
      <div className="mx-auto max-w-md rounded-lg border border-fg/10 bg-fg/[0.05] p-8 text-center">
        <i className="fa-solid fa-clapperboard mb-3 text-3xl text-red-500"></i>
        <h1 className="text-lg font-bold text-fg">Studio</h1>
        <p className="mt-1 text-sm text-fg-3">Đăng nhập để quản lý video của bạn.</p>
        <Link to="/login" className="mt-4 inline-block rounded-full bg-red-500 px-5 py-2 text-sm font-semibold text-white hover:bg-red-600">
          Đăng nhập
        </Link>
      </div>
    );
  }

  const summary = data?.summary;
  const attention = (data?.items || []).filter(needsAttention).length;

  return (
    <div className="space-y-5">
      <header className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="flex items-center gap-2 text-2xl font-bold text-fg">
            <i className="fa-solid fa-clapperboard text-red-500"></i>Studio
          </h1>
          <p className="mt-0.5 text-sm text-fg-3">Quản lý video, xem phản hồi kiểm duyệt và trao đổi với admin.</p>
        </div>
        <div className="flex flex-wrap gap-2">
          <Link
            to="/studio/monetization"
            className="inline-flex items-center gap-2 rounded-full border border-fg/10 bg-fg/[0.06] px-4 py-2 text-sm font-semibold text-fg-2 transition hover:bg-fg/[0.12] hover:text-fg"
          >
            <i className="fa-solid fa-sack-dollar text-amber-500"></i>Kiếm tiền
          </Link>
          <Link
            to="/upload"
            className="inline-flex items-center gap-2 rounded-full bg-red-500 px-4 py-2 text-sm font-semibold text-white shadow-lg shadow-red-500/20 transition hover:bg-red-600"
          >
            <i className="fa-solid fa-upload"></i>Đăng video
          </Link>
        </div>
      </header>

      {summary && (
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-5">
          <StatCard icon="fa-film" label="Video" value={fmtNum(summary.videos)} />
          <StatCard icon="fa-eye" label="Lượt xem" value={fmtNum(summary.views)} />
          <StatCard icon="fa-thumbs-up" label="Lượt thích" value={fmtNum(summary.likes)} />
          <StatCard icon="fa-comment" label="Bình luận" value={fmtNum(summary.comments)} />
          <StatCard icon="fa-ban" label="Bị chặn" value={fmtNum(summary.blocked)} tone={summary.blocked ? "bad" : undefined} />
        </div>
      )}

      {loadError && <Notice status={{ error: true, text: loadError }} />}

      <AnimatePresence>
        {live && (
          <motion.div
            initial={{ opacity: 0, y: -6 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -6 }}
            role="status"
            className="flex flex-wrap items-center gap-3 rounded-lg border border-blue-400/30 bg-blue-500/10 px-4 py-3 text-sm text-fg"
          >
            <i className="fa-solid fa-shield-halved text-blue-500"></i>
            <div className="min-w-0 flex-1">
              <p className="font-semibold">{live.title}</p>
              <p className="truncate text-fg-2">{live.content}</p>
            </div>
            {!(selectedId === live.videoId && initialTab === "messages") && (
              <button
                type="button"
                onClick={() => {
                  setParams({ video: live.videoId, tab: "messages" });
                  setLive(null);
                }}
                className="rounded-full bg-blue-500 px-4 py-1.5 text-xs font-semibold text-white transition hover:bg-blue-600"
              >
                Xem trao đổi
              </button>
            )}
            <button type="button" onClick={() => setLive(null)} className="text-fg-3 hover:text-fg" aria-label="Đóng">
              <i className="fa-solid fa-xmark"></i>
            </button>
          </motion.div>
        )}
      </AnimatePresence>

      <div className={`grid gap-5 ${selectedId ? "lg:grid-cols-[minmax(0,1fr)_minmax(0,1.15fr)]" : ""}`}>
        {/* Đang mở 1 video thì trên màn hình nhỏ chỉ hiện khung quản lý */}
        <div className={`space-y-3 ${selectedId ? "hidden lg:block" : ""}`}>
          <div className="flex flex-wrap items-center gap-2">
            {FILTERS.map((f) => (
              <button
                key={f.value}
                type="button"
                onClick={() => setFilter(f.value)}
                className={`rounded-full px-3 py-1.5 text-sm font-medium transition ${
                  filter === f.value ? "bg-red-500 text-white" : "border border-fg/10 bg-fg/[0.06] text-fg-2 hover:bg-fg/[0.12]"
                }`}
              >
                {f.label}
                {f.value === "attention" && attention > 0 && (
                  <span className={`ml-1.5 rounded-full px-1.5 text-[11px] ${filter === f.value ? "bg-white/25" : "bg-red-500 text-white"}`}>
                    {attention}
                  </span>
                )}
              </button>
            ))}
            <input
              type="search"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Tìm theo tiêu đề..."
              className="ml-auto h-9 w-full rounded-full border border-fg/10 bg-fg/[0.06] px-4 text-sm text-fg outline-none placeholder:text-fg-4 focus:border-red-400/60 sm:w-56"
            />
          </div>

          {!data && !loadError ? (
            <div className="space-y-2">
              {[0, 1, 2].map((i) => <div key={i} className="h-24 animate-pulse rounded-lg bg-fg/[0.06]" />)}
            </div>
          ) : shown.length === 0 ? (
            <div className="rounded-lg border border-dashed border-fg/15 p-8 text-center text-sm text-fg-3">
              {data?.items.length ? "Không có video nào khớp bộ lọc." : (
                <>
                  Bạn chưa đăng video nào.{" "}
                  <Link to="/upload" className="font-semibold text-red-600 hover:underline dark-mode:text-red-300">Đăng video đầu tiên</Link>
                </>
              )}
            </div>
          ) : (
            <div className="space-y-2">
              {shown.map((v, i) => (
                <motion.div key={v.id} {...listItem(i)}>
                  <VideoRow video={v} active={v.id === selectedId} onOpen={() => open(v.id)} />
                </motion.div>
              ))}
            </div>
          )}
        </div>

        {selectedId && (
          <motion.div key={selectedId} {...swap} className="lg:sticky lg:top-20 lg:self-start">
            <VideoPanel videoId={selectedId} initialTab={initialTab} onClose={close} onChanged={load} />
          </motion.div>
        )}
      </div>
    </div>
  );
}
