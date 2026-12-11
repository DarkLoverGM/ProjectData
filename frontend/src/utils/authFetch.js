/**
 * Tự làm mới token cho mọi fetch() tới API.
 *
 * Server trả 401 + code TOKEN_EXPIRED / TOKEN_INVALID (server/middleware/verifyJWT.js) khi access token
 * hết hạn -> gọi /api/user/token-refresh (1 lần dù nhiều request cùng lỗi) -> gửi lại request.
 * Refresh thất bại (refresh token cũng hết hạn) -> xoá cookie, báo sự kiện `auth:expired`,
 * gửi lại request dưới dạng khách.
 *
 * Gọi installAuthFetch() 1 lần trước khi render (src/index.js).
 */
const API_URL = process.env.REACT_APP_API_URL || "";
const REFRESH_URL = `${API_URL}/api/user/token-refresh`;
// Các route tự xử lý 401 của nó (vd. sai mật khẩu), không refresh
const SKIP_PATHS = ["/api/user/login", "/api/user/logout", "/api/user/register", "/api/user/token-refresh"];
const REFRESHABLE_CODES = ["TOKEN_EXPIRED", "TOKEN_INVALID"];

let originalFetch = null;
let refreshPromise = null;

const emit = (name, detail) => window.dispatchEvent(new CustomEvent(name, { detail }));

function urlOf(input) {
  if (typeof input === "string") return input;
  if (input instanceof URL) return input.href;
  return input?.url || "";
}

function isApiRequest(url) {
  const isApi = API_URL ? url.startsWith(API_URL) : url.startsWith("/api/");
  return isApi && !SKIP_PATHS.some((p) => url.includes(p));
}

async function needsRefresh(res) {
  if (res.status !== 401) return false;
  try {
    const data = await res.clone().json();
    return REFRESHABLE_CODES.includes(data?.code);
  } catch {
    return false;
  }
}

/**
 * Xin access token mới. Nhiều request cùng lúc chỉ tạo 1 lần refresh.
 * @returns {Promise<boolean>} true nếu refresh thành công
 */
export function refreshSession() {
  if (!originalFetch) originalFetch = window.fetch.bind(window);
  if (!refreshPromise) {
    refreshPromise = originalFetch(REFRESH_URL, { method: "POST", credentials: "include" })
      .then(async (res) => {
        const data = await res.json().catch(() => ({}));
        if (res.ok) {
          emit("auth:refreshed", data);
          return true;
        }
        emit("auth:expired", data);
        return false;
      })
      .catch((err) => {
        // Mất mạng: không coi là hết phiên, để lần sau thử lại
        console.error("Token refresh error:", err);
        return false;
      })
      .finally(() => {
        refreshPromise = null;
      });
  }
  return refreshPromise;
}

export function installAuthFetch() {
  if (originalFetch && window.fetch.__authWrapped) return;
  originalFetch = window.fetch.bind(window);

  const authFetch = async (input, init) => {
    const url = urlOf(input);
    if (!isApiRequest(url)) return originalFetch(input, init);

    // Request object chỉ đọc body được 1 lần, giữ bản sao để gửi lại
    const retryInput = input instanceof Request ? input.clone() : input;
    const res = await originalFetch(input, init);
    if (!(await needsRefresh(res))) return res;

    // Refresh thành công -> gửi lại với token mới;
    // thất bại -> server đã xoá cookie, gửi lại dưới dạng khách (route công khai vẫn chạy)
    await refreshSession();
    return originalFetch(retryInput, init);
  };
  authFetch.__authWrapped = true;
  window.fetch = authFetch;
}
