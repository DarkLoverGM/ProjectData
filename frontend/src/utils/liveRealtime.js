/**
 * Dedicated WebSocket client for /ws/live (live-service).
 * Handles room join/leave, real-time chat/reactions/viewer count, and WebRTC signaling.
 */
const API_URL = process.env.REACT_APP_API_URL || "";

function resolveLiveWsUrl() {
  if (API_URL) return `${API_URL.replace(/^http/, "ws").replace(/\/$/, "")}/ws/live`;
  const proto = window.location.protocol === "https:" ? "wss:" : "ws:";
  return `${proto}//${window.location.host}/ws/live`;
}

export function createLiveSocket({ streamId, role = "viewer", peerId, onMessage, onStatusChange }) {
  let ws = null;
  let closed = false;
  let retryTimer = null;
  let pingTimer = null;
  let retryDelay = 1000;
  const resolvedPeerId = peerId || `peer_${Math.random().toString(36).slice(2, 10)}`;

  const send = (payload) => {
    if (ws && ws.readyState === WebSocket.OPEN) {
      ws.send(JSON.stringify(payload));
      return true;
    }
    return false;
  };

  const connect = () => {
    if (closed) return;
    onStatusChange?.(retryDelay > 1000 ? "reconnecting" : "connecting");
    const current = new WebSocket(resolveLiveWsUrl());
    ws = current;

    current.onopen = () => {
      retryDelay = 1000;
      onStatusChange?.("connected");
      send({ type: "join", streamId, role, peerId: resolvedPeerId });
      clearInterval(pingTimer);
      pingTimer = setInterval(() => {
        if (current.readyState === WebSocket.OPEN) {
          current.send('{"type":"ping"}');
        }
      }, 25_000);
    };

    current.onmessage = (event) => {
      try {
        const data = JSON.parse(event.data);
        if (data.type !== "pong") onMessage?.(data);
      } catch {
        // ignore non-JSON frame
      }
    };

    current.onclose = () => {
      clearInterval(pingTimer);
      if (ws !== current || closed) return;
      ws = null;
      onStatusChange?.("reconnecting");
      retryTimer = setTimeout(connect, retryDelay);
      retryDelay = Math.min(retryDelay * 2, 12_000);
    };
  };

  connect();

  return {
    peerId: resolvedPeerId,
    send,
    sendReaction: (emoji, sender) => send({ type: "reaction", emoji, sender }),
    close: () => {
      closed = true;
      clearTimeout(retryTimer);
      clearInterval(pingTimer);
      if (ws && ws.readyState === WebSocket.OPEN) {
        try {
          ws.send(JSON.stringify({ type: "leave", streamId }));
        } catch {
          // ignore
        }
      }
      ws?.close();
      ws = null;
    },
  };
}
