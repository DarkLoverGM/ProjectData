/*
 * 1 kết nối WebSocket dùng chung cho cả app (thay vì mỗi component tự mở 1 cái).
 * - joinRoom(room): vào phòng, trả hàm rời phòng. Mất kết nối thì tự nối lại + vào lại phòng.
 * - onRealtime(fn): nhận mọi tin nhắn từ server, trả hàm huỷ.
 *   Sau khi nối lại sẽ có tin { type: "realtime:reconnected" } để component tải lại dữ liệu bị lỡ.
 * - sendRealtime(msg): gửi 1 tin (vd. { type: "view" }), chưa kết nối thì chờ mở rồi gửi.
 * Server: server/utils/realtime.js
 */
const API_URL = process.env.REACT_APP_API_URL || "";
const WS_PROTO = window.location.protocol === "https:" ? "wss:" : "ws:";
const WS_URL = API_URL
  ? `${API_URL.replace(/^http/, "ws").replace(/\/$/, "")}/ws/video`
  : `${WS_PROTO}//${window.location.host}/ws/video`;

let socket = null;
let retryTimer = null;
let retryDelay = 1000;
let hasConnected = false;
const rooms = new Map(); // room -> số component đang dùng
const listeners = new Set();
const pending = []; // tin gửi lúc chưa kết nối

const emit = (msg) => listeners.forEach((fn) => fn(msg));
const isActive = () => rooms.size > 0 || listeners.size > 0 || pending.length > 0;

function send(msg) {
  if (socket?.readyState === WebSocket.OPEN) socket.send(JSON.stringify(msg));
  // Chưa mở: lúc onopen sẽ tự join lại mọi phòng trong `rooms`
}

function connect() {
  if (socket || !isActive()) return;
  clearTimeout(retryTimer);
  const current = new WebSocket(WS_URL);
  socket = current;

  current.onopen = () => {
    retryDelay = 1000;
    rooms.forEach((_, room) => send({ type: "join", room }));
    pending.splice(0).forEach(send);
    if (hasConnected) emit({ type: "realtime:reconnected" });
    hasConnected = true;
    closeIfIdle(); // chỉ mở để gửi tin chờ thì đóng luôn
  };

  current.onmessage = (event) => {
    try {
      emit(JSON.parse(event.data));
    } catch {
      // Không phải JSON, bỏ qua
    }
  };

  current.onclose = () => {
    // Socket cũ (đã bị closeIfIdle thay) đóng muộn thì không được đụng tới socket mới
    if (socket !== current) return;
    socket = null;
    if (!isActive()) return;
    // Nối lại với thời gian chờ tăng dần, tối đa 15s
    retryTimer = setTimeout(connect, retryDelay);
    retryDelay = Math.min(retryDelay * 2, 15000);
  };
}

function closeIfIdle() {
  if (isActive()) return;
  clearTimeout(retryTimer);
  socket?.close();
  socket = null;
  hasConnected = false;
}

export function joinRoom(room) {
  const count = rooms.get(room) || 0;
  rooms.set(room, count + 1);
  if (count === 0) send({ type: "join", room });
  connect();

  return () => {
    const left = (rooms.get(room) || 1) - 1;
    if (left > 0) {
      rooms.set(room, left);
      return;
    }
    rooms.delete(room);
    send({ type: "leave", room });
    closeIfIdle();
  };
}

export function sendRealtime(msg) {
  if (socket?.readyState === WebSocket.OPEN) {
    send(msg);
    return;
  }
  pending.push(msg);
  connect();
}

export function onRealtime(fn) {
  listeners.add(fn);
  connect();
  return () => {
    listeners.delete(fn);
    closeIfIdle();
  };
}
