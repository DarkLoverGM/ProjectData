import React, { useEffect, useRef, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { AnimatePresence, motion } from "motion/react";
import {
  useCreateLiveMutation,
  useEndLiveMutation,
  useMyLiveStreamsQuery,
} from "../hooks/queries/usePlatformQueries";
import { useAuthStore } from "../store/useAuthStore";
import { useLiveStore } from "../store/useLiveStore";
import { useUiStore } from "../store/useUiStore";
import { useObsStore } from "../store/useObsStore";
import { ObsEngine } from "../utils/obsEngine";
import { createLiveSocket } from "../utils/liveRealtime";
import ObsCanvasStage from "../components/obs/ObsCanvasStage";
import ObsAudioMixer from "../components/obs/ObsAudioMixer";
import ObsPropertiesPanel from "../components/obs/ObsPropertiesPanel";
import LiveChat from "../components/live/LiveChat";
import { springSnappy, swap } from "../utils/motion";

const CATEGORIES = ["Gaming", "Âm nhạc", "Trò chuyện", "Công nghệ", "Học tập", "Giải trí", "Thể thao"];
const ICE_CONFIG = { iceServers: [{ urls: "stun:stun.l.google.com:19302" }] };

const SOURCE_TYPES = [
  { type: "screen", label: "Màn hình", icon: "fa-desktop" },
  { type: "camera", label: "Webcam", icon: "fa-video" },
  { type: "text", label: "Chữ / Ticker", icon: "fa-font" },
  { type: "image", label: "Ảnh / Logo", icon: "fa-image" },
  { type: "widget", label: "Live HUD", icon: "fa-gauge-high" },
  { type: "color", label: "Nền màu", icon: "fa-palette" },
];

const SOURCE_ICON = {
  screen: "fa-desktop text-blue-400",
  camera: "fa-video text-rose-400",
  text: "fa-font text-amber-400",
  image: "fa-image text-emerald-400",
  widget: "fa-gauge-high text-purple-400",
  color: "fa-palette text-cyan-400",
};

export default function LiveStudio() {
  const navigate = useNavigate();
  const user = useAuthStore((s) => s.user);
  const authReady = useAuthStore((s) => s.authReady);
  const addToast = useUiStore((s) => s.addToast);

  // OBS Store (persisted scenes/layers/mixer)
  const scenes = useObsStore((s) => s.scenes);
  const activeSceneId = useObsStore((s) => s.activeSceneId);
  const selectedSourceId = useObsStore((s) => s.selectedSourceId);
  const resolution = useObsStore((s) => s.resolution);
  const fps = useObsStore((s) => s.fps);
  const transition = useObsStore((s) => s.transition);
  const cleanPreview = useObsStore((s) => s.cleanPreview);
  const setActiveScene = useObsStore((s) => s.setActiveScene);
  const addScene = useObsStore((s) => s.addScene);
  const deleteScene = useObsStore((s) => s.deleteScene);
  const selectSource = useObsStore((s) => s.selectSource);
  const addSource = useObsStore((s) => s.addSource);
  const updateSource = useObsStore((s) => s.updateSource);
  const removeSource = useObsStore((s) => s.removeSource);
  const reorderSource = useObsStore((s) => s.reorderSource);
  const setResolution = useObsStore((s) => s.setResolution);
  const setFps = useObsStore((s) => s.setFps);
  const setTransition = useObsStore((s) => s.setTransition);
  const setCleanPreview = useObsStore((s) => s.setCleanPreview);
  const resetPresets = useObsStore((s) => s.resetPresets);

  // Queries & Mutations
  const createLive = useCreateLiveMutation();
  const endLive = useEndLiveMutation();
  const { data: myStreams = [] } = useMyLiveStreamsQuery(Boolean(user));

  // Live Room Store
  const initRoom = useLiveStore((s) => s.initRoom);
  const setViewerCount = useLiveStore((s) => s.setViewerCount);
  const setLikeCount = useLiveStore((s) => s.setLikeCount);
  const appendMessage = useLiveStore((s) => s.appendMessage);
  const removeMessage = useLiveStore((s) => s.removeMessage);
  const setPinnedMessage = useLiveStore((s) => s.setPinnedMessage);
  const pushReaction = useLiveStore((s) => s.pushReaction);
  const resetRoom = useLiveStore((s) => s.resetRoom);
  const viewerCount = useLiveStore((s) => s.viewerCount);
  const likeCount = useLiveStore((s) => s.likeCount);

  // Studio UI & Stream form state
  const [rightTab, setRightTab] = useState("inspector"); // inspector | chat | history
  const [showAddSource, setShowAddSource] = useState(false);
  const [broadcastMode, setBroadcastMode] = useState("OBS"); // OBS | URL
  const [title, setTitle] = useState("");
  const [description, setDescription] = useState("");
  const [category, setCategory] = useState("Gaming");
  const [tagsText, setTagsText] = useState("live, obs, gaming");
  const [externalUrl, setExternalUrl] = useState("/video/VideoTrailer.mp4");
  const [chatEnabled, setChatEnabled] = useState(true);

  // Runtime engine state
  const [activeStream, setActiveStream] = useState(null);
  const [streamKey, setStreamKey] = useState("");
  const [hasCamera, setHasCamera] = useState(false);
  const [hasScreen, setHasScreen] = useState(false);
  const [hasScreenAudio, setHasScreenAudio] = useState(false);
  const [isRecording, setIsRecording] = useState(false);

  const canvasRef = useRef(null);
  const engineRef = useRef(null);
  const wsRef = useRef(null);
  const peersRef = useRef(new Map());

  const activeScene = scenes.find((sc) => sc.id === activeSceneId) || scenes[0];
  const sourcesTopFirst = [...(activeScene?.sources || [])].reverse();

  // Mount Web-OBS Compositor Engine
  useEffect(() => {
    const engine = new ObsEngine();
    const peers = peersRef.current;
    engineRef.current = engine;
    if (canvasRef.current) {
      engine.attachCanvas(canvasRef.current, () => useObsStore.getState());
    }
    return () => {
      peers.forEach((pc) => pc.close());
      peers.clear();
      wsRef.current?.close();
      engine.destroy();
      engineRef.current = null;
      resetRoom();
    };
  }, [resetRoom]);

  // Update worker FPS when user changes FPS setting
  useEffect(() => {
    engineRef.current?.updateFps();
  }, [fps]);

  // Keep Canvas Live HUD in sync with viewer count / like count / live status
  useEffect(() => {
    engineRef.current?.setHudData({
      isLive: Boolean(activeStream),
      viewerCount,
      likeCount,
      startedAt: activeStream?.startedAt || null,
    });
  }, [activeStream, viewerCount, likeCount]);

  const handleToggleCamera = async () => {
    const engine = engineRef.current;
    if (!engine) return;
    if (hasCamera) {
      engine.stopCamera();
      setHasCamera(false);
      addToast({ title: "Đã tắt Camera & Mic", type: "info" });
      return;
    }
    try {
      await engine.enableCamera({ withMic: true });
      setHasCamera(true);
      addToast({ title: "Đã bật Camera & Micro", message: "Webcam đã sẵn sàng trên các cảnh OBS.", type: "success" });
    } catch {
      addToast({
        title: "Không truy cập được Camera/Mic",
        message: "Hãy cấp quyền Camera trong trình duyệt hoặc dùng nguồn Chia sẻ màn hình.",
        type: "error",
      });
    }
  };

  const handleToggleScreen = async () => {
    const engine = engineRef.current;
    if (!engine) return;
    if (hasScreen) {
      engine.stopScreen();
      setHasScreen(false);
      setHasScreenAudio(false);
      addToast({ title: "Đã dừng chia sẻ màn hình", type: "info" });
      return;
    }
    try {
      const stream = await engine.enableScreen(() => {
        setHasScreen(false);
        setHasScreenAudio(false);
      });
      setHasScreen(true);
      setHasScreenAudio(stream.getAudioTracks().length > 0);
      addToast({ title: "Đã kết nối nguồn Màn hình", message: "Bạn có thể kéo thả và phóng to/thu nhỏ trực tiếp trên canvas.", type: "success" });
    } catch {
      addToast({ title: "Đã huỷ chọn màn hình", type: "info" });
    }
  };

  const handleToggleRecording = () => {
    const engine = engineRef.current;
    if (!engine) return;
    if (isRecording) {
      engine.stopRecording();
      setIsRecording(false);
      addToast({ title: "Đã dừng ghi hình", message: "File video .webm đang được tải về máy.", type: "success" });
      return;
    }
    const ok = engine.startRecording(() => setIsRecording(false));
    if (ok) {
      setIsRecording(true);
      addToast({ title: "Đang ghi hình cục bộ (.webm)", message: "Mọi chuyển cảnh & overlay đều được lưu lại.", type: "live" });
    }
  };

  const handleTestSuperChat = () => {
    engineRef.current?.triggerSuperChatAlert({
      username: user?.username || "Khán giả VIP",
      amount: 200_000,
      content: "Web-OBS quá đỉnh! Kéo thả Webcam PiP & chuyển cảnh cực mượt 🔥",
      color: "#e11d48",
    });
  };

  const handleAddSource = (type) => {
    addSource(type);
    setShowAddSource(false);
    setRightTab("inspector");
    if (type === "camera" && !hasCamera) handleToggleCamera();
    if (type === "screen" && !hasScreen) handleToggleScreen();
  };

  const handleAddScene = () => {
    const name = window.prompt("Nhập tên cảnh mới (VD: Phỏng vấn, Chơi game, Nghỉ giải lao):");
    if (name && name.trim()) addScene(name.trim());
  };

  const connectBroadcasterSocket = (streamId) => {
    wsRef.current?.close();
    peersRef.current.forEach((pc) => pc.close());
    peersRef.current.clear();

    const socket = createLiveSocket({
      streamId,
      role: "broadcaster",
      onMessage: async (msg) => {
        switch (msg.type) {
          case "viewer:count":
            setViewerCount(msg.viewerCount);
            break;
          case "live:like":
            setLikeCount(msg.likeCount);
            break;
          case "live:reaction":
            pushReaction(msg.emoji || "❤️");
            break;
          case "chat:new":
            appendMessage(msg.message);
            if (msg.message?.type === "SUPER_CHAT") {
              engineRef.current?.triggerSuperChatAlert(msg.message);
            }
            break;
          case "chat:pinned":
            setPinnedMessage(msg.message);
            break;
          case "chat:deleted":
            removeMessage(msg.messageId);
            break;
          case "webrtc:watcher": {
            const composed = engineRef.current?.getOutputStream();
            if (!composed || !msg.viewerId) return;
            try {
              peersRef.current.get(msg.viewerId)?.close();
              const pc = new RTCPeerConnection(ICE_CONFIG);
              peersRef.current.set(msg.viewerId, pc);
              composed.getTracks().forEach((track) => pc.addTrack(track, composed));
              pc.onicecandidate = (event) => {
                if (event.candidate) {
                  socket.send({
                    type: "webrtc:ice",
                    targetId: msg.viewerId,
                    candidate: event.candidate,
                  });
                }
              };
              const offer = await pc.createOffer();
              await pc.setLocalDescription(offer);
              socket.send({ type: "webrtc:offer", targetId: msg.viewerId, sdp: offer });
            } catch (err) {
              console.error("Web-OBS WebRTC offer error:", err);
            }
            break;
          }
          case "webrtc:answer": {
            const pc = peersRef.current.get(msg.viewerId);
            if (pc && msg.sdp) {
              try {
                await pc.setRemoteDescription(new RTCSessionDescription(msg.sdp));
              } catch (err) {
                console.error("Set remote answer error:", err);
              }
            }
            break;
          }
          case "webrtc:ice": {
            const pc = peersRef.current.get(msg.viewerId);
            if (pc && msg.candidate) {
              try {
                await pc.addIceCandidate(new RTCIceCandidate(msg.candidate));
              } catch {
                // ignore
              }
            }
            break;
          }
          case "webrtc:disconnect": {
            peersRef.current.get(msg.viewerId)?.close();
            peersRef.current.delete(msg.viewerId);
            break;
          }
          default:
            break;
        }
      },
    });
    wsRef.current = socket;
  };

  const handleGoLive = async (e) => {
    e?.preventDefault();
    const resolvedTitle = title.trim() || `🔴 LIVE cùng ${user?.username || "Creator"} — ${activeScene?.name || "Studio"}`;

    const tags = tagsText
      .split(",")
      .map((s) => s.trim())
      .filter(Boolean);

    const isObs = broadcastMode === "OBS";
    if (isObs) {
      // Ensure Canvas + Audio output stream is initialized before viewers join
      engineRef.current?.getOutputStream();
    }

    try {
      const res = await createLive.mutateAsync({
        title: resolvedTitle,
        description: description.trim(),
        category,
        tags,
        streamMode: isObs ? "WEBRTC" : "HLS",
        streamUrl: isObs ? "" : externalUrl.trim() || "/video/VideoTrailer.mp4",
        chatEnabled,
      });

      setActiveStream(res.stream);
      setStreamKey(res.streamKey || "");
      initRoom(res);
      connectBroadcasterSocket(res.stream.id);
      setRightTab("chat");
      addToast({
        title: "Web-OBS đã lên sóng!",
        message: "Mọi chuyển cảnh & overlay trên canvas đang được phát trực tiếp tới khán giả.",
        type: "live",
      });
    } catch (err) {
      addToast({ title: "Không thể bắt đầu LIVE", message: err.message, type: "error" });
    }
  };

  const handleStopLive = async () => {
    if (!activeStream) return;
    try {
      await endLive.mutateAsync(activeStream.id);
      peersRef.current.forEach((pc) => pc.close());
      peersRef.current.clear();
      wsRef.current?.close();
      if (isRecording) {
        engineRef.current?.stopRecording();
        setIsRecording(false);
      }
      addToast({ title: "Đã kết thúc phiên phát trực tiếp", type: "success" });
      navigate(`/live/${activeStream.id}`);
    } catch (err) {
      addToast({ title: "Lỗi", message: err.message, type: "error" });
    }
  };

  if (authReady && !user) {
    return (
      <div className="mx-auto max-w-lg rounded-3xl border border-fg/10 bg-surface-1 p-10 text-center shadow-xl">
        <i className="fa-solid fa-lock text-3xl text-rose-500" />
        <h2 className="mt-3 text-xl font-bold text-fg">Đăng nhập để mở Web-OBS Live Studio</h2>
        <p className="mt-1 text-sm text-fg-3">
          Bạn cần tài khoản để tuỳ chỉnh Scene/Layer kiểu OBS và phát trực tiếp.
        </p>
        <Link to="/login" className="mt-5 inline-block rounded-full bg-rose-500 px-6 py-2.5 text-sm font-bold text-white">
          Đăng nhập ngay
        </Link>
      </div>
    );
  }

  return (
    <div className="space-y-4">
      {/* Top OBS Studio Control Bar */}
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-fg/10 bg-surface-1 px-4 py-3 shadow-lg">
        <div className="flex items-center gap-3">
          <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-gradient-to-br from-rose-500 to-red-600 text-white shadow-md">
            <i className="fa-solid fa-tower-broadcast" />
          </div>
          <div>
            <div className="flex items-center gap-2">
              <h1 className="text-base font-extrabold text-fg sm:text-lg">Web-OBS Live Studio</h1>
              <span className="rounded-md bg-rose-500/15 px-2 py-0.5 text-[10px] font-bold uppercase text-rose-500">
                Canvas Compositor
              </span>
            </div>
            <p className="text-[11px] text-fg-3">
              Kéo thả trực tiếp trên màn hình · Chuyển cảnh không ngắt luồng · Trộn âm thanh realtime
            </p>
          </div>
        </div>

        {/* Output settings & Primary actions */}
        <div className="flex flex-wrap items-center gap-2">
          <select
            value={resolution}
            onChange={(e) => setResolution(e.target.value)}
            disabled={Boolean(activeStream)}
            className="h-8 rounded-lg border border-fg/10 bg-surface-3 px-2 text-xs font-semibold text-fg"
            title="Độ phân giải đầu ra"
          >
            <option value="1280x720">720p HD</option>
            <option value="1920x1080">1080p FHD</option>
          </select>

          <select
            value={fps}
            onChange={(e) => setFps(Number(e.target.value))}
            className="h-8 rounded-lg border border-fg/10 bg-surface-3 px-2 text-xs font-semibold text-fg"
            title="Khung hình/giây"
          >
            <option value={24}>24 FPS</option>
            <option value={30}>30 FPS</option>
            <option value={60}>60 FPS</option>
          </select>

          <select
            value={transition}
            onChange={(e) => setTransition(e.target.value)}
            className="h-8 rounded-lg border border-fg/10 bg-surface-3 px-2 text-xs font-semibold text-fg"
            title="Hiệu ứng chuyển cảnh"
          >
            <option value="fade">Chuyển cảnh: Fade</option>
            <option value="cut">Chuyển cảnh: Cut</option>
          </select>

          <button
            type="button"
            onClick={handleToggleRecording}
            className={`inline-flex h-8 items-center gap-1.5 rounded-lg px-3 text-xs font-bold transition ${
              isRecording
                ? "bg-red-600 text-white shadow"
                : "border border-fg/15 bg-surface-2 text-fg-2 hover:bg-fg/10"
            }`}
            title="Ghi lại luồng Canvas thành file .webm"
          >
            <i className={`fa-solid ${isRecording ? "fa-stop" : "fa-circle text-red-500"}`} />
            {isRecording ? "Dừng REC" : "Ghi hình"}
          </button>

          {activeStream ? (
            <button
              type="button"
              onClick={handleStopLive}
              disabled={endLive.isPending}
              className="inline-flex h-9 items-center gap-2 rounded-full bg-red-600 px-5 text-xs font-extrabold text-white shadow-lg shadow-red-600/30 transition hover:bg-red-700"
            >
              <i className="fa-solid fa-stop" />
              Kết thúc LIVE
            </button>
          ) : (
            <motion.button
              type="button"
              whileHover={{ scale: 1.02 }}
              whileTap={{ scale: 0.96 }}
              onClick={handleGoLive}
              disabled={createLive.isPending}
              className="inline-flex h-9 items-center gap-2 rounded-full bg-gradient-to-r from-rose-500 to-red-600 px-5 text-xs font-extrabold text-white shadow-lg shadow-rose-500/30 transition hover:brightness-110 disabled:opacity-60"
            >
              <i className="fa-solid fa-tower-broadcast" />
              {createLive.isPending ? "Đang lên sóng..." : "Bắt đầu phát LIVE"}
            </motion.button>
          )}
        </div>
      </div>

      {/* Main OBS Workspace Grid */}
      <div className="grid gap-4 lg:grid-cols-12">
        {/* LEFT + CENTER (8 cols): Interactive Canvas + 3 OBS Docks + Stream Metadata */}
        <div className="space-y-4 lg:col-span-8">
          {/* Interactive OBS Stage */}
          <ObsCanvasStage
            canvasRef={canvasRef}
            activeStream={activeStream}
            viewerCount={viewerCount}
            likeCount={likeCount}
            isRecording={isRecording}
          />

          {/* Quick Hardware Capture & Stage Toolbar */}
          <div className="flex flex-wrap items-center justify-between gap-2 rounded-2xl border border-fg/10 bg-surface-1 px-3.5 py-2.5 shadow">
            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                onClick={handleToggleCamera}
                className={`inline-flex items-center gap-1.5 rounded-xl px-3 py-1.5 text-xs font-bold transition ${
                  hasCamera
                    ? "bg-emerald-500/15 text-emerald-500 ring-1 ring-emerald-500/40"
                    : "bg-fg/[0.07] text-fg-2 hover:bg-fg/15"
                }`}
              >
                <i className={`fa-solid ${hasCamera ? "fa-video" : "fa-video-slash"}`} />
                {hasCamera ? "Camera & Mic: BẬT" : "Bật Camera & Mic"}
              </button>

              <button
                type="button"
                onClick={handleToggleScreen}
                className={`inline-flex items-center gap-1.5 rounded-xl px-3 py-1.5 text-xs font-bold transition ${
                  hasScreen
                    ? "bg-blue-500/15 text-blue-500 ring-1 ring-blue-500/40"
                    : "bg-fg/[0.07] text-fg-2 hover:bg-fg/15"
                }`}
              >
                <i className="fa-solid fa-desktop" />
                {hasScreen ? "Màn hình: ĐANG CHIA SẺ" : "Bật màn hình"}
              </button>

              <button
                type="button"
                onClick={handleTestSuperChat}
                className="inline-flex items-center gap-1.5 rounded-xl bg-amber-500/15 px-3 py-1.5 text-xs font-bold text-amber-500 ring-1 ring-amber-500/35 transition hover:bg-amber-500 hover:text-white"
              >
                <i className="fa-solid fa-gem" />
                Test Alert
              </button>
            </div>

            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => setCleanPreview(!cleanPreview)}
                className={`rounded-xl px-3 py-1.5 text-xs font-semibold transition ${
                  cleanPreview
                    ? "bg-rose-500 text-white"
                    : "bg-fg/[0.07] text-fg-2 hover:bg-fg/15"
                }`}
              >
                <i className={`fa-solid mr-1.5 ${cleanPreview ? "fa-eye" : "fa-vector-square"}`} />
                {cleanPreview ? "Đang xem sạch" : "Ẩn khung sửa"}
              </button>
              <button
                type="button"
                onClick={() => {
                  if (window.confirm("Đặt lại 3 cảnh OBS mặc định?")) resetPresets();
                }}
                className="rounded-xl bg-fg/[0.07] px-2.5 py-1.5 text-xs text-fg-3 transition hover:bg-fg/15 hover:text-fg"
                title="Đặt lại preset mặc định"
              >
                <i className="fa-solid fa-rotate-left" />
              </button>
            </div>
          </div>

          {/* 3-Column Classic OBS Docks: Scenes | Sources | Audio Mixer */}
          <div className="grid gap-3 md:grid-cols-3">
            {/* DOCK 1: SCENES */}
            <div className="flex flex-col rounded-2xl border border-fg/10 bg-surface-1 p-3.5 shadow-lg">
              <div className="mb-2.5 flex items-center justify-between">
                <h3 className="flex items-center gap-1.5 text-xs font-extrabold uppercase tracking-wider text-fg-2">
                  <i className="fa-solid fa-clapperboard text-rose-500" />
                  Scenes ({scenes.length})
                </h3>
                <button
                  type="button"
                  onClick={handleAddScene}
                  className="flex h-6 w-6 items-center justify-center rounded-lg bg-rose-500/15 text-xs text-rose-500 transition hover:bg-rose-500 hover:text-white"
                  title="Thêm cảnh mới"
                >
                  <i className="fa-solid fa-plus" />
                </button>
              </div>
              <div className="flex-1 space-y-1.5 overflow-y-auto max-h-[250px]">
                {scenes.map((sc) => {
                  const active = sc.id === activeSceneId;
                  return (
                    <div
                      key={sc.id}
                      onClick={() => setActiveScene(sc.id)}
                      className={`group relative flex cursor-pointer items-center justify-between gap-2 rounded-xl px-3 py-2 text-xs font-semibold transition ${
                        active
                          ? "bg-rose-500 text-white shadow-md shadow-rose-500/20"
                          : "bg-surface-2 text-fg-2 hover:bg-fg/10 hover:text-fg"
                      }`}
                    >
                      <span className="flex min-w-0 items-center gap-2">
                        <i className={`fa-solid ${active ? "fa-circle-play" : "fa-film opacity-60"}`} />
                        <span className="truncate">{sc.name}</span>
                      </span>
                      {scenes.length > 1 && (
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            deleteScene(sc.id);
                          }}
                          className={`rounded p-1 text-[10px] opacity-0 transition group-hover:opacity-100 ${
                            active ? "hover:bg-black/25" : "hover:text-red-500"
                          }`}
                          title="Xoá cảnh"
                        >
                          <i className="fa-solid fa-trash" />
                        </button>
                      )}
                    </div>
                  );
                })}
              </div>
            </div>

            {/* DOCK 2: SOURCES / LAYERS */}
            <div className="relative flex flex-col rounded-2xl border border-fg/10 bg-surface-1 p-3.5 shadow-lg">
              <div className="mb-2.5 flex items-center justify-between">
                <h3 className="flex items-center gap-1.5 text-xs font-extrabold uppercase tracking-wider text-fg-2">
                  <i className="fa-solid fa-layer-group text-rose-500" />
                  Sources ({sourcesTopFirst.length})
                </h3>
                <div className="relative">
                  <button
                    type="button"
                    onClick={() => setShowAddSource((v) => !v)}
                    className="inline-flex h-6 items-center gap-1 rounded-lg bg-rose-500/15 px-2 text-[11px] font-bold text-rose-500 transition hover:bg-rose-500 hover:text-white"
                  >
                    <i className="fa-solid fa-plus" />
                    Thêm
                  </button>
                  <AnimatePresence>
                    {showAddSource && (
                      <motion.div
                        initial={{ opacity: 0, y: -6, scale: 0.96 }}
                        animate={{ opacity: 1, y: 0, scale: 1 }}
                        exit={{ opacity: 0, y: -6, scale: 0.96 }}
                        className="absolute right-0 top-8 z-40 w-44 rounded-xl border border-fg/15 bg-surface-2 p-1.5 shadow-2xl"
                      >
                        {SOURCE_TYPES.map((st) => (
                          <button
                            key={st.type}
                            type="button"
                            onClick={() => handleAddSource(st.type)}
                            className="flex w-full items-center gap-2 rounded-lg px-2.5 py-1.5 text-left text-xs font-medium text-fg-2 transition hover:bg-rose-500 hover:text-white"
                          >
                            <i className={`fa-solid ${st.icon} w-4`} />
                            <span>{st.label}</span>
                          </button>
                        ))}
                      </motion.div>
                    )}
                  </AnimatePresence>
                </div>
              </div>

              <div className="flex-1 space-y-1 overflow-y-auto max-h-[250px]">
                {sourcesTopFirst.map((src) => {
                  const selected = src.id === selectedSourceId;
                  return (
                    <div
                      key={src.id}
                      onClick={() => {
                        selectSource(src.id);
                        setRightTab("inspector");
                      }}
                      className={`group flex cursor-pointer items-center justify-between gap-1.5 rounded-xl px-2.5 py-1.5 text-xs transition ${
                        selected
                          ? "bg-rose-500/15 text-fg ring-1 ring-rose-500/50"
                          : "bg-surface-2/80 text-fg-2 hover:bg-fg/10"
                      }`}
                    >
                      <span className="flex min-w-0 items-center gap-2">
                        <i className={`fa-solid ${SOURCE_ICON[src.type] || "fa-cube"} text-[11px]`} />
                        <span className={`truncate font-medium ${!src.visible ? "line-through opacity-45" : ""}`}>
                          {src.name}
                        </span>
                      </span>
                      <div className="flex shrink-0 items-center gap-0.5">
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            reorderSource(src.id, "up");
                          }}
                          className="rounded p-1 text-[10px] text-fg-3 hover:bg-fg/15 hover:text-fg"
                          title="Lên 1 lớp"
                        >
                          <i className="fa-solid fa-chevron-up" />
                        </button>
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            reorderSource(src.id, "down");
                          }}
                          className="rounded p-1 text-[10px] text-fg-3 hover:bg-fg/15 hover:text-fg"
                          title="Xuống 1 lớp"
                        >
                          <i className="fa-solid fa-chevron-down" />
                        </button>
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            updateSource(src.id, { visible: !src.visible });
                          }}
                          className={`rounded p-1 text-[10px] ${
                            src.visible ? "text-fg-2 hover:text-fg" : "text-fg-4"
                          }`}
                          title={src.visible ? "Ẩn lớp" : "Hiện lớp"}
                        >
                          <i className={`fa-solid ${src.visible ? "fa-eye" : "fa-eye-slash"}`} />
                        </button>
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            updateSource(src.id, { locked: !src.locked });
                          }}
                          className={`rounded p-1 text-[10px] ${
                            src.locked ? "text-amber-500" : "text-fg-4 hover:text-fg"
                          }`}
                          title={src.locked ? "Mở khoá" : "Khoá"}
                        >
                          <i className={`fa-solid ${src.locked ? "fa-lock" : "fa-lock-open"}`} />
                        </button>
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            removeSource(src.id);
                          }}
                          className="rounded p-1 text-[10px] text-fg-4 hover:text-red-500"
                          title="Xoá"
                        >
                          <i className="fa-solid fa-xmark" />
                        </button>
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>

            {/* DOCK 3: AUDIO MIXER */}
            <ObsAudioMixer
              engineRef={engineRef}
              hasMic={hasCamera}
              hasScreenAudio={hasScreenAudio}
            />
          </div>

          {/* Stream Metadata / Active Broadcast Banner */}
          {activeStream ? (
            <div className="rounded-2xl border border-rose-500/35 bg-surface-1 p-4 shadow-lg">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div>
                  <p className="text-xs font-bold uppercase tracking-wider text-rose-500">Đang phát trực tiếp</p>
                  <h2 className="text-base font-bold text-fg">{activeStream.title}</h2>
                </div>
                <div className="flex flex-wrap gap-2">
                  <button
                    type="button"
                    onClick={() => {
                      const url = `${window.location.origin}/live/${activeStream.id}`;
                      navigator.clipboard?.writeText(url);
                      addToast({ title: "Đã sao chép link xem LIVE!", message: url, type: "success" });
                    }}
                    className="inline-flex items-center gap-1.5 rounded-full bg-fg/10 px-3.5 py-1.5 text-xs font-bold text-fg hover:bg-fg/15"
                  >
                    <i className="fa-solid fa-copy" />
                    Copy link xem
                  </button>
                  <a
                    href={`/live/${activeStream.id}`}
                    target="_blank"
                    rel="noreferrer"
                    className="inline-flex items-center gap-1.5 rounded-full bg-rose-500 px-3.5 py-1.5 text-xs font-bold text-white"
                  >
                    <i className="fa-solid fa-up-right-from-square" />
                    Mở tab khán giả
                  </a>
                </div>
              </div>
              {streamKey && (
                <div className="mt-3 flex items-center justify-between rounded-xl bg-surface-3 px-3 py-2 text-xs">
                  <span className="text-fg-3">
                    Stream Key: <code className="font-bold text-fg">{streamKey}</code>
                  </span>
                  <button
                    type="button"
                    onClick={() => {
                      navigator.clipboard?.writeText(streamKey);
                      addToast({ title: "Đã sao chép Stream Key", type: "success" });
                    }}
                    className="font-semibold text-rose-500 hover:underline"
                  >
                    Sao chép
                  </button>
                </div>
              )}
            </div>
          ) : (
            <form
              onSubmit={handleGoLive}
              className="space-y-3 rounded-2xl border border-fg/10 bg-surface-1 p-4 shadow-lg"
            >
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h3 className="text-xs font-extrabold uppercase tracking-wider text-fg-2">
                  <i className="fa-solid fa-pen-ruler mr-1.5 text-rose-500" />
                  Thông tin buổi phát trực tiếp
                </h3>
                <div className="inline-flex rounded-full border border-fg/10 bg-surface-2 p-0.5 text-[11px] font-semibold">
                  <button
                    type="button"
                    onClick={() => setBroadcastMode("OBS")}
                    className={`rounded-full px-3 py-1 transition ${
                      broadcastMode === "OBS" ? "bg-rose-500 text-white" : "text-fg-3"
                    }`}
                  >
                    Web-OBS (WebRTC)
                  </button>
                  <button
                    type="button"
                    onClick={() => setBroadcastMode("URL")}
                    className={`rounded-full px-3 py-1 transition ${
                      broadcastMode === "URL" ? "bg-rose-500 text-white" : "text-fg-3"
                    }`}
                  >
                    Stream URL / Demo
                  </button>
                </div>
              </div>

              <div className="grid gap-3 sm:grid-cols-3">
                <div className="sm:col-span-2">
                  <input
                    type="text"
                    maxLength={150}
                    value={title}
                    onChange={(e) => setTitle(e.target.value)}
                    placeholder={`Tiêu đề LIVE (mặc định: 🔴 LIVE cùng ${user?.username || "Creator"})`}
                    className="h-10 w-full rounded-xl border border-fg/10 bg-surface-3 px-3.5 text-sm text-fg outline-none focus:border-rose-500"
                  />
                </div>
                <div>
                  <select
                    value={category}
                    onChange={(e) => setCategory(e.target.value)}
                    className="h-10 w-full rounded-xl border border-fg/10 bg-surface-3 px-3 text-sm text-fg outline-none focus:border-rose-500"
                  >
                    {CATEGORIES.map((c) => (
                      <option key={c} value={c}>
                        {c}
                      </option>
                    ))}
                  </select>
                </div>
                <div className="sm:col-span-2">
                  <input
                    type="text"
                    value={description}
                    onChange={(e) => setDescription(e.target.value)}
                    placeholder="Mô tả ngắn về buổi phát..."
                    className="h-9 w-full rounded-xl border border-fg/10 bg-surface-3 px-3.5 text-xs text-fg outline-none focus:border-rose-500"
                  />
                </div>
                <div>
                  <input
                    type="text"
                    value={tagsText}
                    onChange={(e) => setTagsText(e.target.value)}
                    placeholder="Tags: live, obs..."
                    className="h-9 w-full rounded-xl border border-fg/10 bg-surface-3 px-3.5 text-xs text-fg outline-none focus:border-rose-500"
                  />
                </div>
              </div>

              {broadcastMode === "URL" && (
                <input
                  type="text"
                  value={externalUrl}
                  onChange={(e) => setExternalUrl(e.target.value)}
                  placeholder="URL phát trực tiếp (/video/VideoTrailer.mp4 hoặc HLS)"
                  className="h-9 w-full rounded-xl border border-fg/10 bg-surface-3 px-3.5 text-xs text-fg outline-none focus:border-rose-500"
                />
              )}

              <div className="flex flex-wrap items-center justify-between gap-2 pt-1">
                <label className="inline-flex cursor-pointer items-center gap-2 text-xs text-fg-2">
                  <input
                    type="checkbox"
                    checked={chatEnabled}
                    onChange={(e) => setChatEnabled(e.target.checked)}
                    className="accent-rose-500"
                  />
                  Bật trò chuyện trực tiếp &amp; Super Chat
                </label>
                <button
                  type="submit"
                  disabled={createLive.isPending}
                  className="inline-flex items-center gap-2 rounded-full bg-gradient-to-r from-rose-500 to-red-600 px-5 py-2 text-xs font-extrabold text-white shadow-lg shadow-rose-500/25 hover:brightness-110"
                >
                  <i className="fa-solid fa-tower-broadcast" />
                  Lên sóng ngay
                </button>
              </div>
            </form>
          )}
        </div>

        {/* RIGHT PANEL (4 cols): Tabbed Inspector | Live Chat | History */}
        <div className="space-y-3 lg:col-span-4">
          <div className="grid grid-cols-3 rounded-2xl border border-fg/10 bg-surface-1 p-1 shadow">
            {[
              { id: "inspector", label: "Thuộc tính", icon: "fa-sliders" },
              { id: "chat", label: "Live Chat", icon: "fa-comments" },
              { id: "history", label: "Lịch sử", icon: "fa-clock-rotate-left" },
            ].map((tab) => {
              const active = rightTab === tab.id;
              return (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => setRightTab(tab.id)}
                  className={`relative flex items-center justify-center gap-1.5 rounded-xl py-2 text-xs font-bold transition ${
                    active ? "text-white" : "text-fg-3 hover:text-fg"
                  }`}
                >
                  {active && (
                    <motion.span
                      layoutId="obs-right-tab"
                      transition={springSnappy}
                      className="absolute inset-0 rounded-xl bg-gradient-to-r from-rose-500 to-red-600 shadow"
                    />
                  )}
                  <i className={`fa-solid ${tab.icon} relative z-10 text-[11px]`} />
                  <span className="relative z-10">{tab.label}</span>
                </button>
              );
            })}
          </div>

          <AnimatePresence mode="wait">
            <motion.div key={rightTab} {...swap}>
              {rightTab === "inspector" && (
                <ObsPropertiesPanel
                  onEnableCamera={handleToggleCamera}
                  onEnableScreen={handleToggleScreen}
                  onTestSuperChat={handleTestSuperChat}
                  hasCamera={hasCamera}
                  hasScreen={hasScreen}
                />
              )}

              {rightTab === "chat" &&
                (activeStream ? (
                  <LiveChat
                    streamId={activeStream.id}
                    onSendReaction={(emoji) => wsRef.current?.sendReaction(emoji, user?.username || "Host")}
                    compact
                  />
                ) : (
                  <div className="rounded-2xl border border-fg/10 bg-surface-1 p-8 text-center shadow-lg">
                    <i className="fa-solid fa-comments text-2xl text-fg-4" />
                    <h4 className="mt-2.5 text-sm font-bold text-fg">Khung Chat trực tiếp</h4>
                    <p className="mt-1 text-xs text-fg-3">
                      Nhấn <strong>Bắt đầu phát LIVE</strong> để kích hoạt khung chat và quản lý ghim/xoá tin nhắn ngay tại đây.
                    </p>
                  </div>
                ))}

              {rightTab === "history" && (
                <div className="rounded-2xl border border-fg/10 bg-surface-1 p-4 shadow-lg">
                  <h3 className="text-xs font-extrabold uppercase tracking-wider text-fg-2">
                    Các buổi LIVE của bạn ({myStreams.length})
                  </h3>
                  {myStreams.length === 0 ? (
                    <p className="mt-3 text-xs text-fg-3">Chưa có buổi phát trực tiếp nào.</p>
                  ) : (
                    <div className="mt-3 space-y-2">
                      {myStreams.slice(0, 10).map((s) => (
                        <Link
                          key={s.id}
                          to={`/live/${s.id}`}
                          className="flex items-center justify-between gap-2 rounded-xl border border-fg/10 bg-surface-2 p-2.5 transition hover:border-rose-500/40"
                        >
                          <div className="min-w-0">
                            <p className="truncate text-xs font-bold text-fg">{s.title}</p>
                            <p className="text-[11px] text-fg-3">
                              {s.category} · Peak {s.peakViewers} xem
                            </p>
                          </div>
                          <span
                            className={`shrink-0 rounded-full px-2 py-0.5 text-[10px] font-bold ${
                              s.status === "LIVE"
                                ? "bg-rose-500 text-white"
                                : "bg-fg/10 text-fg-3"
                            }`}
                          >
                            {s.status}
                          </span>
                        </Link>
                      ))}
                    </div>
                  )}
                </div>
              )}
            </motion.div>
          </AnimatePresence>
        </div>
      </div>
    </div>
  );
}
