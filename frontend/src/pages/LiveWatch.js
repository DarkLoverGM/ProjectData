import React, { useEffect, useRef, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { AnimatePresence, motion } from "motion/react";
import {
  useLiveDetailQuery,
  useLikeLiveMutation,
  useEndLiveMutation,
} from "../hooks/queries/usePlatformQueries";
import { useLiveStore } from "../store/useLiveStore";
import { useUiStore } from "../store/useUiStore";
import { useAuthStore } from "../store/useAuthStore";
import { createLiveSocket } from "../utils/liveRealtime";
import LiveChat from "../components/live/LiveChat";
import UserAvatar from "../components/user/UserAvatar";
import { formatViews } from "../components/video/VideoCardLong";

const ICE_CONFIG = {
  iceServers: [{ urls: "stun:stun.l.google.com:19302" }],
};

function formatDuration(startedAt) {
  if (!startedAt) return "00:00";
  const diff = Math.max(0, Math.floor((Date.now() - new Date(startedAt).getTime()) / 1000));
  const h = Math.floor(diff / 3600);
  const m = Math.floor((diff % 3600) / 60);
  const s = diff % 60;
  const pad = (n) => String(n).padStart(2, "0");
  return h > 0 ? `${pad(h)}:${pad(m)}:${pad(s)}` : `${pad(m)}:${pad(s)}`;
}

export default function LiveWatch() {
  const { id } = useParams();
  const navigate = useNavigate();
  const user = useAuthStore((s) => s.user);
  const theaterMode = useUiStore((s) => s.theaterMode);
  const toggleTheaterMode = useUiStore((s) => s.toggleTheaterMode);
  const addToast = useUiStore((s) => s.addToast);

  const { data: detail, isLoading, error } = useLiveDetailQuery(id);
  const likeMutation = useLikeLiveMutation(id);
  const endMutation = useEndLiveMutation();

  const stream = useLiveStore((s) => s.stream);
  const isHost = useLiveStore((s) => s.isHost);
  const viewerCount = useLiveStore((s) => s.viewerCount);
  const likeCount = useLiveStore((s) => s.likeCount);
  const broadcasterOnline = useLiveStore((s) => s.broadcasterOnline);
  const connectionState = useLiveStore((s) => s.connectionState);
  const floatingReactions = useLiveStore((s) => s.floatingReactions);

  const initRoom = useLiveStore((s) => s.initRoom);
  const updateStream = useLiveStore((s) => s.updateStream);
  const setViewerCount = useLiveStore((s) => s.setViewerCount);
  const setLikeCount = useLiveStore((s) => s.setLikeCount);
  const setBroadcasterOnline = useLiveStore((s) => s.setBroadcasterOnline);
  const setConnectionState = useLiveStore((s) => s.setConnectionState);
  const appendMessage = useLiveStore((s) => s.appendMessage);
  const removeMessage = useLiveStore((s) => s.removeMessage);
  const setPinnedMessage = useLiveStore((s) => s.setPinnedMessage);
  const pushReaction = useLiveStore((s) => s.pushReaction);
  const markEnded = useLiveStore((s) => s.markEnded);
  const resetRoom = useLiveStore((s) => s.resetRoom);

  const videoRef = useRef(null);
  const pcRef = useRef(null);
  const wsRef = useRef(null);
  const [webrtcReady, setWebrtcReady] = useState(false);
  const [elapsed, setElapsed] = useState("00:00");

  useEffect(() => {
    if (detail) initRoom(detail);
  }, [detail, initRoom]);

  useEffect(() => () => resetRoom(), [id, resetRoom]);

  // Live duration clock
  useEffect(() => {
    if (!stream?.startedAt || stream.status !== "LIVE") return;
    const tick = () => setElapsed(formatDuration(stream.startedAt));
    tick();
    const timer = setInterval(tick, 1000);
    return () => clearInterval(timer);
  }, [stream?.startedAt, stream?.status]);

  // Connect to /ws/live for realtime chat, viewers, reactions & WebRTC viewer signaling
  useEffect(() => {
    if (!id) return;

    const cleanupPeer = () => {
      if (pcRef.current) {
        pcRef.current.close();
        pcRef.current = null;
      }
      setWebrtcReady(false);
    };

    const socket = createLiveSocket({
      streamId: id,
      role: "viewer",
      onStatusChange: (st) => setConnectionState(st),
      onMessage: async (msg) => {
        switch (msg.type) {
          case "live:joined":
            setViewerCount(msg.viewerCount);
            setBroadcasterOnline(Boolean(msg.broadcasterOnline));
            break;
          case "viewer:count":
            setViewerCount(msg.viewerCount);
            break;
          case "live:like":
            setLikeCount(msg.likeCount);
            pushReaction("❤️");
            break;
          case "live:reaction":
            pushReaction(msg.emoji || "❤️");
            break;
          case "chat:new":
            appendMessage(msg.message);
            break;
          case "chat:pinned":
            setPinnedMessage(msg.message);
            break;
          case "chat:deleted":
            removeMessage(msg.messageId);
            break;
          case "live:updated":
            updateStream(msg.stream);
            break;
          case "live:ended":
            markEnded();
            cleanupPeer();
            addToast({ title: "Phiên LIVE đã kết thúc", message: "Cảm ơn bạn đã theo dõi!", type: "live" });
            break;
          case "broadcaster:ready":
            setBroadcasterOnline(true);
            break;
          case "broadcaster:offline":
            setBroadcasterOnline(false);
            cleanupPeer();
            break;
          case "webrtc:offer": {
            cleanupPeer();
            try {
              const pc = new RTCPeerConnection(ICE_CONFIG);
              pcRef.current = pc;
              pc.ontrack = (event) => {
                if (videoRef.current && event.streams?.[0]) {
                  videoRef.current.srcObject = event.streams[0];
                  setWebrtcReady(true);
                }
              };
              pc.onicecandidate = (event) => {
                if (event.candidate) {
                  socket.send({ type: "webrtc:ice", candidate: event.candidate });
                }
              };
              await pc.setRemoteDescription(new RTCSessionDescription(msg.sdp));
              const answer = await pc.createAnswer();
              await pc.setLocalDescription(answer);
              socket.send({ type: "webrtc:answer", sdp: answer });
            } catch (err) {
              console.error("WebRTC viewer error:", err);
            }
            break;
          }
          case "webrtc:ice": {
            if (pcRef.current && msg.candidate) {
              try {
                await pcRef.current.addIceCandidate(new RTCIceCandidate(msg.candidate));
              } catch {
                // ignore stale candidate
              }
            }
            break;
          }
          default:
            break;
        }
      },
    });

    wsRef.current = socket;
    return () => {
      cleanupPeer();
      socket.close();
      wsRef.current = null;
    };
  }, [
    id,
    addToast,
    appendMessage,
    markEnded,
    pushReaction,
    removeMessage,
    setBroadcasterOnline,
    setConnectionState,
    setLikeCount,
    setPinnedMessage,
    setViewerCount,
    updateStream,
  ]);

  const handleSendReaction = (emoji) => {
    wsRef.current?.sendReaction(emoji, user?.username || "Khán giả");
  };

  const handleLike = () => {
    likeMutation.mutate();
  };

  const handleShare = () => {
    navigator.clipboard?.writeText(window.location.href);
    addToast({ title: "Đã sao chép liên kết", message: "Gửi link này để mời bạn bè cùng xem LIVE!", type: "success" });
  };

  const handleEndStream = async () => {
    if (!window.confirm("Bạn có chắc muốn kết thúc phiên phát trực tiếp này?")) return;
    try {
      await endMutation.mutateAsync(id);
      markEnded();
      addToast({ title: "Đã kết thúc phiên LIVE", type: "success" });
    } catch (err) {
      addToast({ title: "Lỗi", message: err.message, type: "error" });
    }
  };

  if (isLoading) {
    return (
      <div className="grid gap-5 lg:grid-cols-3">
        <div className="aspect-video animate-pulse rounded-3xl bg-fg/[0.06] lg:col-span-2" />
        <div className="h-[540px] animate-pulse rounded-3xl bg-fg/[0.06]" />
      </div>
    );
  }

  if (error || !stream) {
    return (
      <div className="flex flex-col items-center justify-center rounded-3xl border border-fg/10 bg-surface-1 p-12 text-center">
        <i className="fa-solid fa-satellite-dish text-4xl text-rose-500" />
        <h2 className="mt-4 text-xl font-bold text-fg">Không tìm thấy phiên phát trực tiếp</h2>
        <p className="mt-1 text-sm text-fg-3">{error?.message || "Phiên LIVE có thể đã bị xoá."}</p>
        <Link
          to="/live"
          className="mt-5 rounded-full bg-rose-500 px-5 py-2.5 text-sm font-semibold text-white"
        >
          Quay về Live Hub
        </Link>
      </div>
    );
  }

  const isWebRtc = stream.streamMode === "WEBRTC";
  const isEnded = stream.status === "ENDED";
  const hasDirectVideo = !isWebRtc && Boolean(stream.streamUrl);

  return (
    <div className="space-y-5">
      {/* Top breadcrumb */}
      <div className="flex flex-wrap items-center justify-between gap-2">
        <button
          type="button"
          onClick={() => navigate("/live")}
          className="inline-flex items-center gap-2 rounded-full border border-fg/10 bg-surface-1 px-3.5 py-1.5 text-xs font-semibold text-fg-2 transition hover:bg-fg/10 hover:text-fg"
        >
          <i className="fa-solid fa-arrow-left" />
          Live Hub
        </button>

        <div className="flex items-center gap-2">
          <span className="inline-flex items-center gap-1.5 rounded-full border border-fg/10 bg-surface-1 px-3 py-1 text-xs font-medium text-fg-2">
            <span
              className={`h-2 w-2 rounded-full ${
                connectionState === "connected"
                  ? "bg-emerald-500"
                  : connectionState === "ended"
                  ? "bg-gray-400"
                  : "animate-pulse bg-amber-500"
              }`}
            />
            {connectionState === "connected"
              ? "Realtime đã kết nối"
              : connectionState === "ended"
              ? "Đã kết thúc"
              : "Đang kết nối..."}
          </span>
          <button
            type="button"
            onClick={toggleTheaterMode}
            className="hidden items-center gap-1.5 rounded-full border border-fg/10 bg-surface-1 px-3 py-1 text-xs font-semibold text-fg-2 transition hover:bg-fg/10 lg:inline-flex"
          >
            <i className={`fa-solid ${theaterMode ? "fa-compress" : "fa-expand"}`} />
            {theaterMode ? "Thu gọn" : "Chế độ rạp"}
          </button>
        </div>
      </div>

      {/* Main layout */}
      <div className={`grid gap-5 ${theaterMode ? "grid-cols-1" : "lg:grid-cols-3"}`}>
        {/* Player + Info column */}
        <div className={`space-y-4 ${theaterMode ? "" : "lg:col-span-2"}`}>
          <div className="relative aspect-video w-full overflow-hidden rounded-3xl border border-fg/10 bg-black shadow-2xl">
            {/* WebRTC Live Video OR Direct HLS/MP4 Demo Stream */}
            {!isEnded && hasDirectVideo ? (
              <video
                src={stream.streamUrl}
                autoPlay
                loop={stream.streamMode === "DEMO"}
                controls
                playsInline
                poster={stream.thumbnail || "/banner14banner14.jpg"}
                className="h-full w-full object-contain"
              />
            ) : (
              <video
                ref={videoRef}
                autoPlay
                controls={webrtcReady}
                playsInline
                poster={stream.thumbnail || "/banner14banner14.jpg"}
                className={`h-full w-full object-contain ${webrtcReady ? "opacity-100" : "opacity-25"}`}
              />
            )}

            {/* Overlay when waiting for WebRTC broadcaster or ended */}
            {(isEnded || (isWebRtc && !webrtcReady)) && (
              <div className="pointer-events-none absolute inset-0 flex flex-col items-center justify-center bg-black/55 p-6 text-center backdrop-blur-sm">
                <div className="flex h-16 w-16 items-center justify-center rounded-full bg-rose-500/20 text-2xl text-rose-400 ring-1 ring-rose-500/40">
                  <i className={`fa-solid ${isEnded ? "fa-flag-checkered" : "fa-tower-broadcast animate-pulse"}`} />
                </div>
                <h3 className="mt-3 text-lg font-bold text-white">
                  {isEnded
                    ? "Buổi phát trực tiếp đã kết thúc"
                    : broadcasterOnline
                    ? "Đang đồng bộ tín hiệu WebRTC..."
                    : "Đang chờ chủ kênh bật tín hiệu phát..."}
                </h3>
                <p className="mt-1 max-w-md text-xs text-gray-300">
                  {isEnded
                    ? "Bạn vẫn có thể xem lại lịch sử trò chuyện bên cạnh hoặc quay lại Live Hub."
                    : "Khi chủ kênh phát từ Live Studio, hình ảnh và âm thanh sẽ tự động hiển thị tại đây."}
                </p>
              </div>
            )}

            {/* Live HUD overlay */}
            <div className="pointer-events-none absolute left-4 top-4 flex flex-wrap items-center gap-2">
              {!isEnded ? (
                <span className="inline-flex items-center gap-1.5 rounded-full bg-rose-600 px-3 py-1 text-xs font-extrabold uppercase tracking-wider text-white shadow-lg">
                  <span className="h-2 w-2 animate-ping rounded-full bg-white" />
                  LIVE · {elapsed}
                </span>
              ) : (
                <span className="rounded-full bg-black/75 px-3 py-1 text-xs font-bold text-gray-200">
                  OFFLINE
                </span>
              )}
              <span className="rounded-full bg-black/65 px-3 py-1 text-xs font-semibold text-white backdrop-blur-md">
                <i className="fa-solid fa-eye mr-1.5 text-rose-400" />
                {formatViews(viewerCount)} đang xem
              </span>
            </div>

            {/* Floating Motion Emoji Reactions */}
            <div className="pointer-events-none absolute bottom-12 right-4 h-56 w-28 overflow-hidden">
              <AnimatePresence>
                {floatingReactions.map((r) => (
                  <motion.span
                    key={r.id}
                    initial={{ opacity: 0, y: 40, scale: 0.5 }}
                    animate={{ opacity: [0, 1, 1, 0], y: -175, scale: [0.7, 1.25, 1] }}
                    exit={{ opacity: 0 }}
                    transition={{ duration: 2.1, ease: "easeOut" }}
                    style={{ left: `${r.xOffset}%` }}
                    className="absolute bottom-0 text-2xl drop-shadow-lg"
                  >
                    {r.emoji}
                  </motion.span>
                ))}
              </AnimatePresence>
            </div>
          </div>

          {/* Stream Meta Card */}
          <div className="rounded-3xl border border-fg/10 bg-surface-1 p-5 shadow-lg">
            <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-start">
              <div className="min-w-0 flex-1">
                <div className="flex flex-wrap items-center gap-2">
                  <span className="rounded-lg bg-rose-500/15 px-2.5 py-0.5 text-xs font-bold text-rose-500">
                    {stream.category}
                  </span>
                  {stream.tags?.map((t) => (
                    <span
                      key={t}
                      className="rounded-lg bg-fg/[0.06] px-2 py-0.5 text-xs font-medium text-fg-3"
                    >
                      #{t}
                    </span>
                  ))}
                </div>
                <h1 className="mt-2 text-xl font-extrabold leading-snug text-fg sm:text-2xl">
                  {stream.title}
                </h1>
              </div>

              <div className="flex flex-wrap items-center gap-2">
                <motion.button
                  type="button"
                  whileTap={{ scale: 0.9 }}
                  onClick={handleLike}
                  className="inline-flex items-center gap-2 rounded-full bg-rose-500/15 px-4 py-2 text-sm font-bold text-rose-500 ring-1 ring-rose-500/35 transition hover:bg-rose-500 hover:text-white"
                >
                  <i className="fa-solid fa-heart" />
                  <span>{formatViews(likeCount)}</span>
                </motion.button>

                <button
                  type="button"
                  onClick={handleShare}
                  className="inline-flex items-center gap-2 rounded-full border border-fg/15 bg-surface-2 px-4 py-2 text-sm font-semibold text-fg transition hover:bg-fg/10"
                >
                  <i className="fa-solid fa-share-nodes" />
                  Chia sẻ
                </button>

                {isHost && !isEnded && (
                  <button
                    type="button"
                    onClick={handleEndStream}
                    disabled={endMutation.isPending}
                    className="inline-flex items-center gap-2 rounded-full bg-red-600 px-4 py-2 text-sm font-bold text-white shadow-md transition hover:bg-red-700"
                  >
                    <i className="fa-solid fa-stop" />
                    Kết thúc LIVE
                  </button>
                )}
              </div>
            </div>

            {/* Host info */}
            <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-fg/10 pt-4">
              <Link to={`/user/${stream.hostId}`} className="flex items-center gap-3">
                <div className="rounded-full p-0.5 ring-2 ring-rose-500">
                  <UserAvatar src={stream.hostAvatar} name={stream.hostName} size="h-11 w-11" />
                </div>
                <div>
                  <p className="text-sm font-bold text-fg">{stream.hostName}</p>
                  <p className="text-xs text-fg-3">
                    Đỉnh điểm: {formatViews(stream.peakViewers)} người xem
                  </p>
                </div>
              </Link>
              <Link
                to={`/user/${stream.hostId}`}
                className="rounded-full bg-fg px-4 py-2 text-xs font-bold text-app transition hover:opacity-90"
              >
                Xem kênh
              </Link>
            </div>

            {stream.description && (
              <p className="mt-4 whitespace-pre-line rounded-2xl bg-fg/[0.04] p-3.5 text-sm leading-relaxed text-fg-2">
                {stream.description}
              </p>
            )}
          </div>
        </div>

        {/* Realtime Live Chat */}
        <div>
          <LiveChat streamId={id} onSendReaction={handleSendReaction} />
        </div>
      </div>
    </div>
  );
}
