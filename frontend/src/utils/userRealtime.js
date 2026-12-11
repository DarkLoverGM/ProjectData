/*
 * Kết nối WebSocket riêng của người dùng đã đăng nhập (server: /ws/user, UserRealtime).
 * Khác với realtime.js (phòng video công khai): server chỉ gửi sự kiện cho đúng chủ của nó,
 * vd. { type: "studio:video", videoId, title, content } khi admin trả lời / chặn / hiện lại video.
 * - onUserRealtime(fn): nhận sự kiện, trả hàm huỷ. Chỉ giữ kết nối khi còn component lắng nghe.
 *   Sau khi nối lại sẽ có { type: "realtime:reconnected" } để tải lại dữ liệu bị lỡ.
 * - Xác thực bằng cookie `token` lúc kết nối. Access token hết hạn -> server đóng (4401) hoặc từ chối,
 *   tự refresh token rồi nối lại. Bị khoá (4403) / hết phiên đăng nhập thì dừng.
 */
import { refreshSession } from "./authFetch";

const API_URL = process.env.REACT_APP_API_URL || "";
const WS_PROTO = window.location.protocol === "https:" ? "wss:" : "ws:";
const WS_URL = `${API_URL ? API_URL.replace(/^http/, "ws").replace(/\/$/, "") : `${WS_PROTO}//${window.location.host}`}/ws/user`;
const CLOSE_TOKEN_EXPIRED = 4401;
const CLOSE_REVOKED = 4403;

let socket = null;
let retryTimer = null;
let pingTimer = null;
let retryDelay = 1000;
let hasConnected = false;
let sessionEnded = false; // hết phiên / bị khoá: không thử lại tới khi có component mới lắng nghe
const listeners = new Set();

const emit = (msg) => listeners.forEach((fn) => fn(msg));

window.addEventListener("auth:expired", () => {
  sessionEnded = true;
  clearTimeout(retryTimer);
  socket?.close();
});

function connect() {
  if (socket || listeners.size === 0 || sessionEnded) return;
  clearTimeout(retryTimer);
  const current = new WebSocket(WS_URL);
  socket = current;
  let opened = false;

  current.onopen = () => {
    opened = true;
    retryDelay = 1000;
    if (hasConnected) emit({ type: "realtime:reconnected" });
    hasConnected = true;
    // Giữ kết nối qua proxy hay cắt kết nối im lặng
    pingTimer = setInterval(() => current.readyState === WebSocket.OPEN && current.send('{"type":"ping"}'), 25000);
  };

  current.onmessage = (event) => {
    try {
      const msg = JSON.parse(event.data);
      if (msg.type !== "pong") emit(msg);
    } catch {
      // Không phải JSON, bỏ qua
    }
  };

  current.onclose = async (event) => {
    clearInterval(pingTimer);
    if (socket !== current) return;
    socket = null;
    if (listeners.size === 0 || sessionEnded) return;
    if (event.code === CLOSE_REVOKED) {
      sessionEnded = true;
      return;
    }

    let delay = retryDelay;
    retryDelay = Math.min(retryDelay * 2, 30000);
    // Bị từ chối lúc bắt tay (thường do access token hết hạn) hoặc server đóng vì token hết hạn
    if (!opened || event.code === CLOSE_TOKEN_EXPIRED) {
      const ok = await refreshSession(); // thất bại vì hết phiên -> auth:expired -> sessionEnded
      if (ok && event.code === CLOSE_TOKEN_EXPIRED) delay = 0;
    }
    if (socket || listeners.size === 0 || sessionEnded) return;
    retryTimer = setTimeout(connect, delay);
  };
}

export function onUserRealtime(fn) {
  listeners.add(fn);
  if (listeners.size === 1) sessionEnded = false;
  connect();
  return () => {
    listeners.delete(fn);
    if (listeners.size > 0) return;
    clearTimeout(retryTimer);
    clearInterval(pingTimer);
    socket?.close();
    socket = null;
    hasConnected = false;
  };
}
