import React, { useEffect, useRef, useState } from "react";
import { useNavigate, Link } from "react-router-dom";
import { useSelector, useDispatch } from "react-redux";
import { useForm, Controller } from "react-hook-form";
import FileUploadPreview from "../components/video/UpThumb";
import TagInput from "../components/tag/TagInput";
import VideoCardLong from "../components/video/VideoCardLong";
import VideoCard from "../components/video/VideoCard";
import Modal from "../components/ui/Modal";
import { showError, clearError, clearSuccess, showSuccess } from "../store/notificationSlice";
import { showSuccessAndWait } from "../store/notificationActions";
import SubtitleWorkbench, { rowsToCues, snapshot, toRow } from "../components/video/SubtitleWorkbench";
import useBodyLock from "../hooks/useBodyLock";
import { SUBTITLE_LANGS, readSubtitleFile } from "../utils/subtitle";
import { uploadWithProgress } from "../utils/upload";
import { useUiStore } from "../store/useUiStore";
import { motion } from "motion/react";

const MAX_VIDEO_SIZE = { short: 200 * 1024 * 1024, main: 2048 * 1024 * 1024 };
const MAX_VIDEO_LABEL = { short: "200MB", main: "2GB" };
const MAX_IMAGE_SIZE = 5 * 1024 * 1024;
const MAX_TITLE = 100;
const MAX_DESCRIPTION = 5000;
const API_URL = process.env.REACT_APP_API_URL || "";

const GROUPS = [
  { value: "main", label: "Video dài (16:9)", desc: "Trình phát Vortex Theater ngang", icon: "movie" },
  { value: "short", label: "V-Shorts (9:16)", desc: "Video dọc ngắn, cuộn nhanh", icon: "bolt" },
];

const COMPRESS_PRESETS = [
  { value: "balanced", label: "Cân bằng (720p)", desc: "Khuyên dùng · H.264 nét & nhẹ", icon: "auto_awesome" },
  { value: "compact", label: "Siêu gọn (480p)", desc: "Tiết kiệm tối đa dung lượng", icon: "compress" },
  { value: "high", label: "Chất lượng cao (1080p)", desc: "Độ nét cao · FastStart", icon: "hd" },
  { value: "none", label: "Giữ nguyên gốc", desc: "Không chạy nén nền", icon: "raw_on" },
];

const fmtFileSize = (bytes = 0) => {
  if (bytes >= 1024 * 1024 * 1024) return `${(bytes / (1024 * 1024 * 1024)).toFixed(2)} GB`;
  if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  if (bytes >= 1024) return `${Math.round(bytes / 1024)} KB`;
  return `${bytes} B`;
};

const fmtDuration = (sec = 0) => {
  const s = Math.max(0, Math.floor(sec));
  const hh = Math.floor(s / 3600);
  const mm = Math.floor((s % 3600) / 60);
  const ss = String(s % 60).padStart(2, "0");
  return hh ? `${hh}:${String(mm).padStart(2, "0")}:${ss}` : `${mm}:${ss}`;
};

const inputClass =
  "w-full rounded-2xl border border-outline-variant/30 bg-surface-container-highest/65 px-4 py-3 text-sm text-on-surface outline-none transition placeholder:text-outline focus:border-secondary/60 focus:bg-surface-container-highest disabled:opacity-60";

const AddVideo = () => {
  const navigate = useNavigate();
  const dispatch = useDispatch();
  const addToast = useUiStore((s) => s.addToast);
  const { success, error } = useSelector((state) => state.notifications);
  const videoInputRef = useRef(null);
  const previewPlayerRef = useRef(null);

  const {
    register,
    control,
    handleSubmit,
    watch,
    getValues,
    setValue,
    formState: { isSubmitting: loading },
  } = useForm({
    defaultValues: { title: "", description: "", tags: [], group: "main", compress: "balanced" },
  });
  const formData = watch();

  const [videoFile, setVideoFile] = useState(null);
  const [thumbFile, setThumbFile] = useState(null);
  const [thumbUrl, setThumbUrl] = useState("");
  const [subtitles, setSubtitles] = useState({});
  const [editor, setEditor] = useState(null);
  const [videoUrl, setVideoUrl] = useState("");
  const [videoMeta, setVideoMeta] = useState(null); // { width, height, duration }
  const [progress, setProgress] = useState(0);
  const [dragActive, setDragActive] = useState(false);
  const [user, setUser] = useState(null);
  const [checking, setChecking] = useState(true);

  useEffect(() => {
    fetch(`${API_URL}/api/user/userinfo`, {
      method: "GET",
      credentials: "include",
    })
      .then((res) => (res.ok ? res.json() : null))
      .then((data) => setUser(data))
      .catch((err) => console.log("Can't Fetch:", err))
      .finally(() => setChecking(false));
  }, []);

  useEffect(() => {
    if (!thumbFile) {
      setThumbUrl("");
      return;
    }
    const url = URL.createObjectURL(thumbFile);
    setThumbUrl(url);
    return () => URL.revokeObjectURL(url);
  }, [thumbFile]);

  useEffect(() => {
    if (!videoFile) {
      setVideoUrl("");
      setVideoMeta(null);
      return;
    }
    const url = URL.createObjectURL(videoFile);
    setVideoUrl(url);
    return () => URL.revokeObjectURL(url);
  }, [videoFile]);

  const captureFrameAsThumbnail = () => {
    const vid = previewPlayerRef.current;
    if (!vid || !vid.videoWidth || !vid.videoHeight) {
      dispatch(showError("Chờ video tải khung hình rồi thử chụp lại."));
      return;
    }
    try {
      const canvas = document.createElement("canvas");
      const maxDim = 1280;
      const scale = Math.min(1, maxDim / Math.max(vid.videoWidth, vid.videoHeight));
      canvas.width = Math.max(2, Math.round(vid.videoWidth * scale));
      canvas.height = Math.max(2, Math.round(vid.videoHeight * scale));
      const ctx = canvas.getContext("2d");
      ctx.drawImage(vid, 0, 0, canvas.width, canvas.height);
      canvas.toBlob(
        (blob) => {
          if (!blob) return;
          const captured = new File([blob], `thumbnail-${Date.now()}.jpg`, { type: "image/jpeg" });
          setThumbFile(captured);
          addToast({
            title: "Đã chụp ảnh bìa từ video!",
            message: `Mốc ${fmtDuration(vid.currentTime)} (${canvas.width}×${canvas.height})`,
            type: "success",
          });
        },
        "image/jpeg",
        0.9
      );
    } catch {
      dispatch(showError("Không chụp được khung hình từ video này."));
    }
  };

  useBodyLock(!!editor);

  const handleFileChange = (name, file) => {
    if (!file) return;

    if (name === "video") {
      if (!file.type.startsWith("video/")) {
        dispatch(showError("File video không hợp lệ."));
        return;
      }
      if (file.size > MAX_VIDEO_SIZE[formData.group]) {
        dispatch(
          showError(
            `Video quá lớn: ${formData.group === "short" ? "V-Shorts" : "video dài"} tối đa ${MAX_VIDEO_LABEL[formData.group]}.`
          )
        );
        return;
      }
      setVideoFile(file);
      if (!getValues("title").trim()) {
        const suggested = file.name.replace(/\.[^.]+$/, "").replace(/[_-]+/g, " ").slice(0, MAX_TITLE);
        setValue("title", suggested, { shouldDirty: true });
      }
    } else if (name === "thumb") {
      if (!file.type.startsWith("image/")) {
        dispatch(showError("Thumbnail phải là file ảnh."));
        return;
      }
      if (file.size > MAX_IMAGE_SIZE) {
        dispatch(showError("Thumbnail quá lớn (tối đa 5MB)."));
        return;
      }
      setThumbFile(file);
    }
  };

  const handleDropVideo = (e) => {
    e.preventDefault();
    setDragActive(false);
    if (loading) return;
    const dropped = e.dataTransfer?.files?.[0];
    if (dropped) handleFileChange("video", dropped);
  };

  const handleSubtitleFile = async (lang, file) => {
    if (!file) return;
    try {
      const cues = await readSubtitleFile(file);
      setSubtitles((prev) => ({ ...prev, [lang]: { name: file.name, cues } }));
    } catch (err) {
      dispatch(showError(err.message));
    }
  };

  const removeSubtitle = (lang) => setSubtitles(({ [lang]: _removed, ...rest }) => rest);

  const openEditor = (lang) => {
    if (!videoFile) return dispatch(showError("Chọn video trước để soạn phụ đề theo thời gian của video."));
    const rows = Object.fromEntries(SUBTITLE_LANGS.map(({ lang: l }) => [l, (subtitles[l]?.cues || []).map(toRow)]));
    const initial = Object.fromEntries(Object.entries(rows).map(([l, r]) => [l, snapshot(r)]));
    setEditor({ rows, initial, lang, status: null });
  };

  const editorDirtyLangs = editor
    ? SUBTITLE_LANGS.map((x) => x.lang).filter((l) => snapshot(editor.rows[l] || []) !== editor.initial[l])
    : [];

  const editorSetter = (field) => (value) =>
    setEditor((prev) => prev && { ...prev, [field]: typeof value === "function" ? value(prev[field]) : value });

  const closeEditor = () => {
    if (editorDirtyLangs.length && !window.confirm("Bỏ các thay đổi phụ đề chưa áp dụng?")) return;
    setEditor(null);
  };

  const applyEditor = () => {
    const next = { ...subtitles };
    for (const { lang, label } of SUBTITLE_LANGS) {
      if (!editorDirtyLangs.includes(lang)) continue;
      const { cues, error: cueErr } = rowsToCues(editor.rows[lang] || []);
      if (cueErr) {
        setEditor((prev) => ({ ...prev, lang, status: { type: "error", text: `${label}: ${cueErr}` } }));
        return;
      }
      if (cues.length) {
        next[lang] = { name: "Tự soạn", cues: cues.sort((a, b) => a.start - b.start || a.end - b.end) };
      } else {
        delete next[lang];
      }
    }
    setSubtitles(next);
    setEditor(null);
  };

  const handleGroupChange = (group, onChange) => {
    if (videoFile && videoFile.size > MAX_VIDEO_SIZE[group]) {
      setVideoFile(null);
      dispatch(
        showError(
          `Video đã chọn vượt ${MAX_VIDEO_LABEL[group]} nên không dùng được cho V-Shorts. Vui lòng chọn video khác.`
        )
      );
    }
    onChange(group);
  };

  const checklist = [
    { label: "Tệp video đã sẵn sàng", done: !!videoFile },
    { label: "Ảnh bìa (Thumbnail) đã chọn", done: !!thumbFile },
    { label: "Đã nhập tiêu đề tác phẩm", done: !!formData.title.trim() },
  ];
  const ready = checklist.every((c) => c.done);
  const showMissing = () => dispatch(showError("Vui lòng chọn video, thumbnail và nhập tiêu đề."));

  const onSubmit = async (values) => {
    if (!ready) return showMissing();

    const formPayload = new FormData();
    formPayload.append("title", values.title.trim());
    formPayload.append("description", values.description.trim());
    formPayload.append("tags", JSON.stringify(values.tags));
    formPayload.append("group", values.group);
    formPayload.append("compress", values.compress || "balanced");
    formPayload.append("video", videoFile);
    formPayload.append("thumb", thumbFile);
    const subtitleCues = Object.fromEntries(Object.entries(subtitles).map(([lang, s]) => [lang, s.cues]));
    if (Object.keys(subtitleCues).length) formPayload.append("subtitles", JSON.stringify(subtitleCues));
    try {
      setProgress(0);
      const session = await fetch(`${API_URL}/api/user/userinfo`, { credentials: "include" });
      if (!session.ok) throw new Error("Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại.");
      const { ok, data } = await uploadWithProgress(`${API_URL}/api/video/upload`, formPayload, setProgress);
      if (ok) {
        await showSuccessAndWait(
          data.subtitleErrors?.length
            ? `Đã tải video lên, nhưng phụ đề lỗi (${data.subtitleErrors.join("; ")}). Bạn có thể sửa ở trang phụ đề.`
            : "Xuất bản video thành công!",
          showSuccess
        );
        const video = data.video;
        if (!video) navigate("/main");
        else navigate(video.video_group === "short" ? `/shorts/${video.id}` : `/watch/${video.info?.slug}/${video.id}`);
      } else {
        throw new Error(data.message || data.error || "Tải video lên thất bại.");
      }
    } catch (err) {
      dispatch(showError(err.message));
    }
  };

  if (checking) {
    return (
      <div className="flex min-h-[60vh] flex-col items-center justify-center gap-3">
        <div className="h-10 w-10 animate-spin rounded-full border-4 border-outline-variant/30 border-t-primary-container" />
        <p className="font-mono text-xs text-outline">Đang khởi tạo Vortex Studio...</p>
      </div>
    );
  }

  const isShort = formData.group === "short";
  const selectedPreset = COMPRESS_PRESETS.find((p) => p.value === formData.compress) || COMPRESS_PRESETS[0];
  const subCount = Object.keys(subtitles).length;

  const previewVideo = {
    id: "preview",
    info: { title: formData.title || "Tiêu đề tác phẩm của bạn", uploadedAt: new Date() },
    tags: formData.tags.map((name) => ({ name })),
    media: { thumb: thumbUrl },
    uploader: { name: user?.username, avatar: user?.avatar },
    stats: { view: 0 },
  };

  return (
    <>
      {user ? (
        <form onSubmit={handleSubmit(onSubmit, showMissing)} noValidate className="space-y-6">
          {/* Studio Top Title Strip */}
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-2.5">
              <span className="h-2.5 w-2.5 rounded-full bg-secondary shadow-[0_0_10px_rgba(76,215,246,0.85)]" />
              <h1 className="text-lg font-extrabold tracking-tight text-on-surface sm:text-xl">
                Studio Tải Lên &amp; Sáng Tạo
              </h1>
            </div>
            <div className="flex items-center gap-2">
              <Link
                to="/studio"
                className="inline-flex items-center gap-1.5 rounded-full border border-outline-variant/30 bg-surface-container-low px-4 py-2 text-xs font-semibold text-on-surface-variant transition hover:border-primary/40 hover:text-on-surface"
              >
                <span className="material-symbols-outlined text-[16px]">auto_awesome_mosaic</span>
                Quản lý Studio
              </Link>
              <Link
                to="/live/studio"
                className="inline-flex items-center gap-1.5 rounded-full border border-tertiary-container/35 bg-tertiary-container/10 px-4 py-2 text-xs font-bold text-tertiary transition hover:bg-tertiary-container hover:text-white"
              >
                <span className="material-symbols-outlined text-[16px]">podcasts</span>
                Phát LIVE (OBS)
              </Link>
            </div>
          </div>

          {/* 1. QUANTUM DROPZONE + PLAYABLE VIDEO PREVIEW */}
          <section
            onDragOver={(e) => {
              e.preventDefault();
              if (!loading) setDragActive(true);
            }}
            onDragLeave={() => setDragActive(false)}
            onDrop={handleDropVideo}
            className={`relative overflow-hidden rounded-3xl border-2 border-dashed transition-all ${
              videoFile ? "p-5 sm:p-6" : "p-8 text-center sm:p-11"
            } ${
              dragActive
                ? "border-secondary bg-secondary/10 shadow-[0_0_40px_rgba(76,215,246,0.18)]"
                : videoFile
                ? "border-primary/45 bg-surface-container-low/90"
                : "border-outline-variant/40 bg-surface-container-low/80 hover:border-secondary/50"
            }`}
          >
            <input
              ref={videoInputRef}
              type="file"
              accept="video/*"
              disabled={loading}
              className="hidden"
              onChange={(e) => {
                handleFileChange("video", e.target.files?.[0]);
                e.target.value = "";
              }}
            />

            {videoFile && videoUrl ? (
              <div className="grid grid-cols-1 items-center gap-6 lg:grid-cols-12">
                {/* Playable Video Preview */}
                <div className="lg:col-span-7">
                  <div className="relative overflow-hidden rounded-2xl border border-outline-variant/30 bg-black shadow-2xl">
                    <video
                      ref={previewPlayerRef}
                      key={videoUrl}
                      src={videoUrl}
                      poster={thumbUrl || undefined}
                      controls
                      playsInline
                      preload="metadata"
                      onLoadedMetadata={(e) => {
                        const el = e.currentTarget;
                        setVideoMeta({
                          width: el.videoWidth || 0,
                          height: el.videoHeight || 0,
                          duration: el.duration || 0,
                        });
                      }}
                      className={`mx-auto w-full object-contain ${
                        isShort ? "aspect-[9/16] max-h-[420px]" : "aspect-video max-h-[380px]"
                      }`}
                    />
                  </div>
                </div>

                {/* Video Info + Quick Verify Actions */}
                <div className="flex flex-col justify-between space-y-4 lg:col-span-5">
                  <div>
                    <div className="inline-flex items-center gap-1.5 rounded-full border border-secondary/35 bg-secondary/15 px-3 py-1 font-mono text-[11px] font-bold uppercase tracking-wider text-secondary">
                      <span className="material-symbols-outlined text-[15px]">play_circle</span>
                      Xem trước trước khi đăng
                    </div>
                    <h2 className="mt-3 break-all text-lg font-extrabold text-on-surface sm:text-xl">
                      {videoFile.name}
                    </h2>
                    <div className="mt-3 flex flex-wrap gap-2 font-mono text-xs">
                      <span className="rounded-xl border border-outline-variant/25 bg-surface-container px-3 py-1.5 text-on-surface">
                        {fmtFileSize(videoFile.size)}
                      </span>
                      {videoMeta?.width > 0 && (
                        <span className="rounded-xl border border-outline-variant/25 bg-surface-container px-3 py-1.5 text-secondary">
                          {videoMeta.width}×{videoMeta.height}
                        </span>
                      )}
                      {videoMeta?.duration > 0 && (
                        <span className="rounded-xl border border-outline-variant/25 bg-surface-container px-3 py-1.5 text-primary">
                          {fmtDuration(videoMeta.duration)}
                        </span>
                      )}
                    </div>

                    {/* Smart orientation hint */}
                    {videoMeta?.width > 0 &&
                      videoMeta?.height > 0 &&
                      ((videoMeta.height > videoMeta.width && !isShort) ||
                        (videoMeta.width > videoMeta.height && isShort)) && (
                        <div className="mt-3 flex items-start gap-2 rounded-2xl border border-amber-400/35 bg-amber-500/10 p-3 text-xs text-amber-200">
                          <span className="material-symbols-outlined mt-0.5 text-[16px] text-amber-400">info</span>
                          <div className="flex-1">
                            <p>
                              Video này có khung hình{" "}
                              <strong>{videoMeta.height > videoMeta.width ? "dọc (9:16)" : "ngang (16:9)"}</strong>, trong khi bạn đang chọn{" "}
                              <strong>{isShort ? "V-Shorts" : "Video dài"}</strong>.
                            </p>
                            <button
                              type="button"
                              disabled={loading}
                              onClick={() =>
                                handleGroupChange(videoMeta.height > videoMeta.width ? "short" : "main", (val) =>
                                  setValue("group", val)
                                )
                              }
                              className="mt-1.5 font-bold text-secondary underline hover:brightness-125"
                            >
                              Chuyển sang {videoMeta.height > videoMeta.width ? "V-Shorts (9:16)" : "Video dài (16:9)"}
                            </button>
                          </div>
                        </div>
                      )}
                  </div>

                  <div className="flex flex-wrap gap-2.5 pt-1">
                    <button
                      type="button"
                      disabled={loading}
                      onClick={captureFrameAsThumbnail}
                      className="inline-flex items-center gap-1.5 rounded-full border border-secondary/45 bg-secondary/15 px-4 py-2 text-xs font-bold text-secondary transition hover:bg-secondary hover:text-on-secondary disabled:opacity-60"
                      title="Tua tới đoạn bạn thích rồi bấm để chụp làm ảnh bìa"
                    >
                      <span className="material-symbols-outlined text-[16px]">photo_camera</span>
                      Chụp khung hình làm ảnh bìa
                    </button>

                    <button
                      type="button"
                      disabled={loading}
                      onClick={() => videoInputRef.current?.click()}
                      className="inline-flex items-center gap-1.5 rounded-full bg-primary-container px-4 py-2 text-xs font-bold text-on-primary-container shadow-md transition hover:brightness-110 disabled:opacity-60"
                    >
                      <span className="material-symbols-outlined text-[16px]">swap_horiz</span>
                      Đổi video khác
                    </button>

                    {!loading && (
                      <button
                        type="button"
                        onClick={() => setVideoFile(null)}
                        className="inline-flex items-center gap-1.5 rounded-full border border-outline-variant/35 bg-surface-container-high px-4 py-2 text-xs font-semibold text-on-surface-variant transition hover:border-tertiary-container/50 hover:text-tertiary-container"
                      >
                        <span className="material-symbols-outlined text-[16px]">delete</span>
                        Gỡ tệp
                      </button>
                    )}
                  </div>
                </div>
              </div>
            ) : (
              <div className="mx-auto flex max-w-xl flex-col items-center">
                <span className="mb-4 flex h-14 w-14 items-center justify-center rounded-2xl border border-secondary/35 bg-surface-container-high text-secondary">
                  <span className="material-symbols-outlined text-[30px]">cloud_upload</span>
                </span>

                <h2 className="text-xl font-extrabold text-on-surface sm:text-2xl">
                  Kéo thả tệp video của bạn vào đây
                </h2>

                <p className="mt-2 text-xs leading-relaxed text-on-surface-variant sm:text-sm">
                  Hỗ trợ định dạng{" "}
                  <span className="font-semibold text-secondary">MP4, WebM, MOV &amp; MKV</span> (tối đa{" "}
                  <span className="font-mono font-semibold text-on-surface">
                    {MAX_VIDEO_LABEL[formData.group]}
                  </span>
                  ). Xem trước trực tiếp &amp; nén nền thông minh bằng FFmpeg + HLS ABR.
                </p>

                <div className="mt-6 flex flex-wrap items-center justify-center gap-3">
                  <button
                    type="button"
                    disabled={loading}
                    onClick={() => videoInputRef.current?.click()}
                    className="inline-flex items-center gap-2 rounded-full bg-primary-container px-6 py-2.5 text-sm font-bold text-on-primary-container shadow-lg shadow-primary-container/30 transition hover:brightness-110 disabled:opacity-60"
                  >
                    <span className="material-symbols-outlined text-[19px]">folder_open</span>
                    Tải lên từ máy tính
                  </button>
                </div>
              </div>
            )}
          </section>

          {/* 2. LIVE UPLOAD & PROCESSING STATUS BAR */}
          {(videoFile || loading) && (
            <section className="rounded-3xl border border-outline-variant/25 bg-surface-container-low/85 p-5 shadow-xl">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div className="flex min-w-0 items-center gap-3">
                  <span className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl border border-primary/35 bg-primary-container/15 text-primary">
                    <span className="material-symbols-outlined text-[22px]">movie_filter</span>
                  </span>
                  <div className="min-w-0">
                    <p className="truncate text-sm font-bold text-on-surface">{videoFile?.name}</p>
                    <p className="font-mono text-xs text-outline">
                      <span className="font-bold text-secondary">
                        {loading ? `${progress}%` : ready ? "Sẵn sàng" : "Chờ hoàn tất thông tin"}
                      </span>
                      {" • "}
                      {fmtFileSize(videoFile?.size || 0)}
                      {" • "}
                      {isShort ? "V-Shorts 9:16" : "Video dài 16:9"}
                    </p>
                  </div>
                </div>
              </div>

              {/* Gradient Progress Bar */}
              <div className="mt-4 h-2 w-full overflow-hidden rounded-full bg-surface-container-highest">
                <div
                  className="h-full rounded-full bg-gradient-to-r from-primary-container via-secondary to-tertiary-container transition-all duration-300"
                  style={{ width: `${loading ? progress : ready ? 100 : 35}%` }}
                />
              </div>

              {/* 3 Processing Status Chips */}
              <div className="mt-4 grid gap-3 sm:grid-cols-3">
                <div className="flex items-center justify-between rounded-2xl border border-outline-variant/20 bg-surface-container/75 px-4 py-3">
                  <div className="flex items-center gap-2.5">
                    <span className="material-symbols-outlined text-[19px] text-secondary">compress</span>
                    <div>
                      <p className="text-xs font-bold text-on-surface">Nén nền FFmpeg</p>
                      <p className="font-mono text-[11px] text-secondary">{selectedPreset.label}</p>
                    </div>
                  </div>
                  <span className="material-symbols-outlined text-[18px] text-secondary">check_circle</span>
                </div>

                <div className="flex items-center justify-between rounded-2xl border border-outline-variant/20 bg-surface-container/75 px-4 py-3">
                  <div className="flex items-center gap-2.5">
                    <span className="material-symbols-outlined text-[19px] text-primary">closed_caption</span>
                    <div>
                      <p className="text-xs font-bold text-on-surface">Phụ đề đa ngôn ngữ</p>
                      <p className="font-mono text-[11px] text-primary">
                        {subCount > 0 ? `${subCount} bản phụ đề` : "Tùy chọn (.srt/.vtt)"}
                      </p>
                    </div>
                  </div>
                  <span className="material-symbols-outlined text-[18px] text-primary">
                    {subCount > 0 ? "check_circle" : "pending"}
                  </span>
                </div>

                <div className="flex items-center justify-between rounded-2xl border border-outline-variant/20 bg-surface-container/75 px-4 py-3">
                  <div className="flex items-center gap-2.5">
                    <span className="material-symbols-outlined text-[19px] text-tertiary">image</span>
                    <div>
                      <p className="text-xs font-bold text-on-surface">Ảnh bìa Thumbnail</p>
                      <p className="font-mono text-[11px] text-tertiary">
                        {thumbFile ? "Đã sẵn sàng" : "Chưa chọn ảnh"}
                      </p>
                    </div>
                  </div>
                  <span className="material-symbols-outlined text-[18px] text-tertiary">
                    {thumbFile ? "check_circle" : "radio_button_unchecked"}
                  </span>
                </div>
              </div>
            </section>
          )}

          {/* 3. 12-COL PUBLISHING SUITE (8-COL METADATA + 4-COL BROADCAST & PREVIEW) */}
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
            {/* LEFT 8 COLS */}
            <div className="space-y-6 lg:col-span-8">
              {/* Metadata Card */}
              <section className="rounded-3xl border border-outline-variant/25 bg-surface-container-low/85 p-5 shadow-xl sm:p-6">
                <div className="mb-5 flex items-center justify-between gap-2">
                  <div className="flex items-center gap-2.5">
                    <span className="material-symbols-outlined text-[22px] text-primary">edit_note</span>
                    <h2 className="text-lg font-extrabold text-on-surface">Thông Tin Video &amp; Bối Cảnh</h2>
                  </div>
                  <span className="font-mono text-[11px] text-outline">Bắt buộc (*)</span>
                </div>

                <div className="space-y-5">
                  <div>
                    <div className="mb-2 flex items-baseline justify-between">
                      <label
                        htmlFor="title"
                        className="font-mono text-[11px] font-bold uppercase tracking-wider text-on-surface-variant"
                      >
                        Tiêu đề tác phẩm *
                      </label>
                      <span
                        className={`font-mono text-[11px] ${
                          formData.title.length >= MAX_TITLE ? "text-tertiary-container" : "text-outline"
                        }`}
                      >
                        {formData.title.length} / {MAX_TITLE} KÝ TỰ
                      </span>
                    </div>
                    <input
                      id="title"
                      type="text"
                      maxLength={MAX_TITLE}
                      disabled={loading}
                      placeholder="VD: VORTEX CHRONICLES — Hành Trình Không Gian 4K"
                      className={inputClass}
                      {...register("title", { validate: (v) => !!v.trim() })}
                    />
                  </div>

                  <div>
                    <div className="mb-2 flex items-baseline justify-between">
                      <label
                        htmlFor="description"
                        className="font-mono text-[11px] font-bold uppercase tracking-wider text-on-surface-variant"
                      >
                        Mô tả video
                      </label>
                      <span className="font-mono text-[11px] text-outline">
                        {formData.description.length} / {MAX_DESCRIPTION}
                      </span>
                    </div>
                    <textarea
                      id="description"
                      {...register("description")}
                      maxLength={MAX_DESCRIPTION}
                      disabled={loading}
                      placeholder="Giới thiệu bối cảnh, công nghệ quay dựng hoặc lời nhắn gửi đến khán giả..."
                      className={`${inputClass} resize-y`}
                      rows="5"
                    />
                  </div>

                  {/* Thumbnail Picker */}
                  <div>
                    <p className="mb-2 font-mono text-[11px] font-bold uppercase tracking-wider text-secondary">
                      Ảnh bìa (Thumbnail) *
                    </p>
                    <FileUploadPreview
                      name="thumb"
                      label="Chọn ảnh bìa đại diện *"
                      hint={isShort ? "Ảnh dọc · tối đa 5MB" : "JPG, PNG, WebP · 16:9 · tối đa 5MB"}
                      accept="image/*"
                      icon="fa-image"
                      file={thumbFile}
                      vertical={isShort}
                      disabled={loading}
                      onFileSelect={(file) => handleFileChange("thumb", file)}
                    />
                  </div>

                  {/* Tags */}
                  <div>
                    <label
                      htmlFor="tags"
                      className="mb-2 block font-mono text-[11px] font-bold uppercase tracking-wider text-on-surface-variant"
                    >
                      Thẻ khám phá (#Tag)
                    </label>
                    <Controller
                      name="tags"
                      control={control}
                      render={({ field }) => <TagInput value={field.value} disabled={loading} onChange={field.onChange} />}
                    />
                  </div>
                </div>
              </section>

              {/* Subtitles Card */}
              <section className="rounded-3xl border border-outline-variant/25 bg-surface-container-low/85 p-5 shadow-xl sm:p-6">
                <div className="mb-4">
                  <div className="flex items-center gap-2">
                    <span className="material-symbols-outlined text-[21px] text-secondary">closed_caption</span>
                    <h2 className="text-base font-extrabold text-on-surface">Phụ đề &amp; Bản dịch</h2>
                  </div>
                  <p className="mt-1 text-xs text-on-surface-variant">
                    Tự soạn theo dòng thời gian video hoặc nạp tệp <code className="text-secondary">.srt</code> /{" "}
                    <code className="text-secondary">.vtt</code>.
                  </p>
                </div>

                <div className="space-y-3">
                  {SUBTITLE_LANGS.map(({ lang, label, short }) => {
                    const sub = subtitles[lang];
                    return (
                      <div
                        key={lang}
                        className="flex flex-wrap items-center gap-3 rounded-2xl border border-outline-variant/25 bg-surface-container/70 p-3.5"
                      >
                        <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-surface-container-highest font-mono text-xs font-bold text-primary">
                          {short}
                        </span>
                        <div className="min-w-0 flex-1">
                          <p className="text-sm font-bold text-on-surface">{label}</p>
                          <p className="truncate font-mono text-[11px] text-outline">
                            {sub ? `${sub.name} · ${sub.cues.length} dòng` : "Chưa đính kèm"}
                          </p>
                        </div>
                        {sub && (
                          <button
                            type="button"
                            disabled={loading}
                            onClick={() => removeSubtitle(lang)}
                            title="Bỏ phụ đề này"
                            className="flex h-8 w-8 items-center justify-center rounded-full text-outline transition hover:bg-surface-container-highest hover:text-tertiary-container"
                          >
                            <span className="material-symbols-outlined text-[18px]">close</span>
                          </button>
                        )}
                        <button
                          type="button"
                          disabled={loading}
                          onClick={() => openEditor(lang)}
                          className="inline-flex items-center gap-1 rounded-full border border-outline-variant/35 bg-surface-container-high px-3.5 py-1.5 text-xs font-semibold text-on-surface transition hover:border-primary/50 hover:text-primary disabled:opacity-60"
                        >
                          <span className="material-symbols-outlined text-[15px]">edit</span>
                          {sub ? "Sửa" : "Soạn"}
                        </button>
                        <label
                          className={`inline-flex cursor-pointer items-center gap-1 rounded-full border border-outline-variant/35 bg-surface-container-high px-3.5 py-1.5 text-xs font-semibold text-on-surface transition hover:border-secondary/50 hover:text-secondary ${
                            loading ? "pointer-events-none opacity-60" : ""
                          }`}
                        >
                          <span className="material-symbols-outlined text-[15px]">upload_file</span>
                          {sub ? "Đổi file" : "Chọn file"}
                          <input
                            type="file"
                            accept=".srt,.vtt"
                            className="hidden"
                            disabled={loading}
                            onChange={(e) => {
                              handleSubtitleFile(lang, e.target.files?.[0]);
                              e.target.value = "";
                            }}
                          />
                        </label>
                      </div>
                    );
                  })}
                </div>
              </section>
            </div>

            {/* RIGHT 4 COLS: Format + FFmpeg Compression + Live Card Preview + Publish CTA */}
            <div className="space-y-6 lg:col-span-4">
              {/* Broadcast & Compression Settings */}
              <section className="rounded-3xl border border-outline-variant/25 bg-surface-container-low/85 p-5 shadow-xl sm:p-6">
                <div className="mb-4 flex items-center gap-2">
                  <span className="material-symbols-outlined text-[21px] text-secondary">tune</span>
                  <h2 className="text-base font-extrabold text-on-surface">Chế Độ Phát Sóng &amp; Nén</h2>
                </div>

                {/* Video Format */}
                <div className="space-y-2">
                  <p className="font-mono text-[10px] font-bold uppercase tracking-wider text-outline">
                    Định dạng nội dung
                  </p>
                  <Controller
                    name="group"
                    control={control}
                    render={({ field }) => (
                      <div className="grid gap-2.5">
                        {GROUPS.map((g) => {
                          const active = field.value === g.value;
                          return (
                            <button
                              key={g.value}
                              type="button"
                              disabled={loading}
                              onClick={() => handleGroupChange(g.value, field.onChange)}
                              className={`flex items-center gap-3 rounded-2xl border p-3 text-left transition ${
                                active
                                  ? "border-primary/60 bg-primary-container/15"
                                  : "border-outline-variant/25 bg-surface-container/60 hover:border-outline-variant/50"
                              }`}
                            >
                              <span
                                className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-xl ${
                                  active
                                    ? "bg-primary-container text-on-primary-container"
                                    : "bg-surface-container-high text-on-surface-variant"
                                }`}
                              >
                                <span className="material-symbols-outlined text-[19px]">{g.icon}</span>
                              </span>
                              <div>
                                <span className="block text-xs font-bold text-on-surface">{g.label}</span>
                                <span className="block text-[11px] text-on-surface-variant">{g.desc}</span>
                              </div>
                            </button>
                          );
                        })}
                      </div>
                    )}
                  />
                </div>

                {/* FFmpeg Compression Presets */}
                <div className="mt-5 space-y-2">
                  <p className="font-mono text-[10px] font-bold uppercase tracking-wider text-outline">
                    Nén nền FFmpeg (H.264 FastStart)
                  </p>
                  <Controller
                    name="compress"
                    control={control}
                    render={({ field }) => (
                      <div className="grid gap-2">
                        {COMPRESS_PRESETS.map((p) => {
                          const active = field.value === p.value;
                          return (
                            <button
                              key={p.value}
                              type="button"
                              disabled={loading}
                              onClick={() => field.onChange(p.value)}
                              className={`flex items-center gap-3 rounded-2xl border p-2.5 text-left transition ${
                                active
                                  ? "border-secondary/60 bg-secondary/12"
                                  : "border-outline-variant/20 bg-surface-container/60 hover:border-outline-variant/45"
                              }`}
                            >
                              <span
                                className={`flex h-8 w-8 shrink-0 items-center justify-center rounded-xl ${
                                  active
                                    ? "bg-secondary text-on-secondary"
                                    : "bg-surface-container-high text-on-surface-variant"
                                }`}
                              >
                                <span className="material-symbols-outlined text-[17px]">{p.icon}</span>
                              </span>
                              <div className="min-w-0">
                                <span className="block truncate text-xs font-bold text-on-surface">{p.label}</span>
                                <span className="block truncate text-[11px] text-on-surface-variant">{p.desc}</span>
                              </div>
                            </button>
                          );
                        })}
                      </div>
                    )}
                  />
                </div>
              </section>

              {/* Live Preview + Checklist + Primary Gradient CTA */}
              <section className="space-y-4 rounded-3xl border border-outline-variant/25 bg-surface-container-low/85 p-5 shadow-xl sm:p-6">
                <p className="font-mono text-[10px] font-bold uppercase tracking-wider text-outline">
                  Xem trước hiển thị
                </p>

                <div inert className="pointer-events-none select-none">
                  {isShort ? (
                    <div className="mx-auto w-[180px]">
                      <VideoCard video={previewVideo} disableReveal />
                    </div>
                  ) : (
                    <VideoCardLong video={previewVideo} disableReveal />
                  )}
                </div>

                <ul className="space-y-2 border-t border-outline-variant/20 pt-4">
                  {checklist.map((c) => (
                    <li
                      key={c.label}
                      className={`flex items-center gap-2 text-xs font-medium ${
                        c.done ? "text-on-surface" : "text-outline"
                      }`}
                    >
                      <motion.span
                        key={c.done ? "done" : "todo"}
                        initial={{ scale: 0.4, opacity: 0 }}
                        animate={{ scale: 1, opacity: 1 }}
                        transition={{ type: "spring", stiffness: 500, damping: 20 }}
                        className={`material-symbols-outlined text-[18px] ${
                          c.done ? "filled text-secondary" : "text-outline"
                        }`}
                      >
                        {c.done ? "check_circle" : "radio_button_unchecked"}
                      </motion.span>
                      {c.label}
                    </li>
                  ))}
                </ul>

                <button
                  type="submit"
                  disabled={loading || !ready}
                  className="inline-flex w-full items-center justify-center gap-2 rounded-full bg-gradient-to-r from-primary-container via-secondary to-primary-container px-6 py-3.5 text-sm font-extrabold text-on-primary-container shadow-xl shadow-primary-container/30 transition hover:brightness-110 disabled:cursor-not-allowed disabled:opacity-45"
                >
                  <span className={`material-symbols-outlined text-[20px] ${loading ? "animate-spin" : ""}`}>
                    {loading ? "progress_activity" : "rocket_launch"}
                  </span>
                  {loading ? `Đang tải lên ${progress}%` : "Xuất Bản Tác Phẩm Ngay"}
                </button>
              </section>
            </div>
          </div>
        </form>
      ) : (
        <div className="flex min-h-[60vh] items-center justify-center">
          <div className="max-w-sm rounded-3xl border border-outline-variant/25 bg-surface-container-low/90 p-8 text-center shadow-2xl">
            <span className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-primary-container/20 text-primary">
              <span className="material-symbols-outlined text-[28px]">lock</span>
            </span>
            <h2 className="mt-4 text-lg font-extrabold text-on-surface">Đăng nhập để vào Vortex Studio</h2>
            <p className="mt-1.5 text-xs leading-relaxed text-on-surface-variant">
              Đăng nhập để tải video lên, cấu hình nén nền FFmpeg và quản lý kênh của bạn.
            </p>
            <Link
              to="/login"
              className="mt-5 inline-flex items-center gap-2 rounded-full bg-primary-container px-6 py-2.5 text-sm font-bold text-on-primary-container shadow-lg shadow-primary-container/25 transition hover:brightness-110"
            >
              Đăng nhập ngay
            </Link>
          </div>
        </div>
      )}

      {/* Subtitle Workbench Modal (outside <form>) */}
      {editor && (
        <div
          className="fixed inset-0 z-[9000] overflow-y-auto bg-black/75 p-3 backdrop-blur-md sm:p-6"
          role="dialog"
          aria-modal="true"
          aria-label="Soạn phụ đề"
        >
          <div className="mx-auto max-w-6xl space-y-5 rounded-3xl border border-outline-variant/30 bg-surface-container-low p-5 shadow-2xl">
            <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
              <div className="min-w-0">
                <h2 className="text-lg font-extrabold text-on-surface">Biên tập phụ đề VORTEX</h2>
                <p className="truncate font-mono text-xs text-outline">
                  {videoFile?.name} · phụ đề sẽ được đính kèm khi xuất bản
                </p>
              </div>
              <div className="flex gap-2">
                <button
                  type="button"
                  onClick={closeEditor}
                  className="rounded-full border border-outline-variant/35 bg-surface-container-high px-5 py-2 text-xs font-bold text-on-surface-variant transition hover:text-on-surface"
                >
                  Huỷ
                </button>
                <button
                  type="button"
                  onClick={applyEditor}
                  className="inline-flex items-center gap-1.5 rounded-full bg-primary-container px-5 py-2 text-xs font-bold text-on-primary-container shadow-lg shadow-primary-container/25 transition hover:brightness-110"
                >
                  <span className="material-symbols-outlined text-[16px]">check</span>
                  Áp dụng
                </button>
              </div>
            </div>
            <SubtitleWorkbench
              src={videoUrl}
              poster={thumbUrl || undefined}
              isShort={isShort}
              rows={editor.rows}
              setRows={editorSetter("rows")}
              lang={editor.lang}
              setLang={editorSetter("lang")}
              dirtyLangs={editorDirtyLangs}
              status={editor.status}
              setStatus={editorSetter("status")}
              exportName={(formData.title || videoFile?.name || "subtitle").replace(/[\\/:*?"<>|]+/g, "").trim() || "subtitle"}
            />
          </div>
        </div>
      )}

      {success && (
        <Modal modal={true} header={success} footer="Xác nhận" notify={() => dispatch(clearSuccess())} />
      )}
      {error && (
        <Modal modal={true} header={error} footer="Xác nhận" notify={() => dispatch(clearError())} />
      )}
    </>
  );
};

export default AddVideo;
