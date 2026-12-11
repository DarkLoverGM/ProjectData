/**
 * Device id để server rate limit theo từng máy thay vì theo IP (server/middleware/deviceId.js).
 *
 * Id do server cấp (POST /api/device) và nằm ở 2 nơi: cookie httpOnly (server tự ghi) và
 * localStorage (file này). Mọi fetch() tới API được gắn thêm header X-Device-Id từ localStorage,
 * nên người dùng xoá cookie thì server khôi phục lại cookie từ header; xoá localStorage thì
 * lần mở web sau /api/device trả lại id trong cookie để lưu lại.
 *
 * Gọi installDeviceId() 1 lần trước installAuthFetch() (src/index.js).
 */
import { API_URL, urlOf, isApiUrl } from "./apiRequest";

const DEVICE_URL = `${API_URL}/api/device`;
const STORAGE_KEY = "device_id";
export const DEVICE_HEADER = "X-Device-Id";

let originalFetch = null;
let deviceId = readStored();

// localStorage có thể bị chặn (chế độ riêng tư, tắt dữ liệu trang web) -> chỉ dùng cookie
function readStored() {
  try {
    return localStorage.getItem(STORAGE_KEY);
  } catch {
    return null;
  }
}

function store(id) {
  deviceId = id;
  try {
    localStorage.setItem(STORAGE_KEY, id);
  } catch {}
}

export const getDeviceId = () => deviceId;

/** Đồng bộ id giữa cookie và localStorage, chưa có thì xin id mới */
async function syncDeviceId() {
  try {
    const res = await window.fetch(DEVICE_URL, { method: "POST", credentials: "include" });
    if (!res.ok) return; // 429: mạng này xin quá nhiều id mới, tạm thời đếm theo IP
    const data = await res.json();
    if (data?.deviceId) store(data.deviceId);
  } catch (err) {
    console.error("Device id error:", err);
  }
}

export function installDeviceId() {
  if (originalFetch && window.fetch.__deviceWrapped) return;
  originalFetch = window.fetch.bind(window);

  const deviceFetch = (input, init) => {
    if (!deviceId || !isApiUrl(urlOf(input))) return originalFetch(input, init);
    const headers = new Headers(init?.headers || (input instanceof Request ? input.headers : undefined));
    headers.set(DEVICE_HEADER, deviceId);
    return originalFetch(input, { ...init, headers });
  };
  deviceFetch.__deviceWrapped = true;
  window.fetch = deviceFetch;

  syncDeviceId();
}
