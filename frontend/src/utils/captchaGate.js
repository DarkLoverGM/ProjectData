/**
 * Vượt rate limit thì server trả 429 + code CAPTCHA_REQUIRED (server/middleware/rateLimit.js)
 * thay vì chặn hẳn, vì nhiều người có thể dùng chung IP / device id.
 *
 * Mọi fetch() tới API nhận lỗi này -> báo sự kiện `captcha:required` để CaptchaGate
 * (src/components/auth/CaptchaGate.js) hiện hộp captcha -> giải đúng thì gửi lại request,
 * bấm đóng thì trả về response 429 như cũ. Nhiều request cùng bị chặn chỉ hiện 1 hộp.
 *
 * Gọi installCaptchaGate() sau installDeviceId(), trước installAuthFetch() (src/index.js).
 */
import { urlOf, isApiUrl } from "./apiRequest";

let originalFetch = null;
let pending = null;
let resolvePending = null;

/** Chờ người dùng giải captcha. @returns {Promise<boolean>} true nếu giải đúng */
function waitForCaptcha() {
  if (!pending) {
    pending = new Promise((resolve) => {
      resolvePending = resolve;
    });
    window.dispatchEvent(new CustomEvent("captcha:required"));
  }
  return pending;
}

/** CaptchaGate gọi khi giải đúng (true) hoặc bấm đóng (false) */
export function finishCaptcha(solved) {
  resolvePending?.(solved);
  pending = null;
  resolvePending = null;
}

async function needsCaptcha(res) {
  if (res.status !== 429) return false;
  try {
    const data = await res.clone().json();
    return data?.code === "CAPTCHA_REQUIRED";
  } catch {
    return false;
  }
}

export function installCaptchaGate() {
  if (originalFetch && window.fetch.__captchaWrapped) return;
  originalFetch = window.fetch.bind(window);

  const captchaFetch = async (input, init) => {
    if (!isApiUrl(urlOf(input))) return originalFetch(input, init);

    // Request object chỉ đọc body được 1 lần, giữ bản sao để gửi lại
    const retryInput = input instanceof Request ? input.clone() : input;
    const res = await originalFetch(input, init);
    if (!(await needsCaptcha(res))) return res;

    if (!(await waitForCaptcha())) return res;
    return originalFetch(retryInput, init);
  };
  captchaFetch.__captchaWrapped = true;
  window.fetch = captchaFetch;
}
