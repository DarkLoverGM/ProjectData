const rateLimit = require('express-rate-limit');
const { peekUser } = require('./verifyJWT');

// Giới hạn số request để client lỗi / spam không làm server quá tải.
// Đếm trong RAM (MemoryStore tự xoá sau mỗi window) nên chỉ đúng khi chạy 1 process;
// chạy nhiều instance thì cần store dùng chung (Redis...).
//
// Đếm theo gì (xem nginx/README.md):
//  - byIdentity: user đã đăng nhập -> user id; khách -> device id (middleware/deviceId.js);
//    chưa có device id -> IP. Vượt mức thì bắt giải captcha (CAPTCHA_REQUIRED) chứ không chặn hẳn,
//    vì device id/IP có thể bị dùng chung -> người thật giải xong là dùng tiếp.
//  - byIp: trần chung, mức cao hơn nhiều, chặn hẳn. Chống đổi device id liên tục để né giới hạn.
//  - byEmail: đăng nhập / OTP theo email đích, chặn hẳn. Đổi máy, đổi IP cũng không né được.
const byIdentity = (req) => {
  const user = peekUser(req);
  if (user) return `u:${user.id}`;
  return req.deviceId ? `d:${req.deviceId}` : `ip:${req.ip}`;
};
const byIp = (req) => req.ip;
const emailOf = (req) => String(req.body?.email || '').trim().toLowerCase();
const byEmail = (req) => `e:${emailOf(req)}`;

function createLimiter({ windowMs, limit, message, code = 'TOO_MANY_REQUESTS', keyGenerator = byIdentity, ...options }) {
  return rateLimit({
    windowMs,
    limit,
    keyGenerator,
    standardHeaders: 'draft-7', // trả header RateLimit-* để client biết còn bao nhiêu lượt
    legacyHeaders: false,
    ...options, // skip, skipSuccessfulRequests, skipFailedRequests
    handler: (req, res, next, opts) => {
      res.status(opts.statusCode).json({ code, error: message });
    }
  });
}

const MINUTE = 60 * 1000;
const HOUR = 60 * MINUTE;
const API_MESSAGE = 'Bạn gửi quá nhiều yêu cầu, vui lòng thử lại sau ít phút';
const AUTH_MESSAGE = 'Thử quá nhiều lần, vui lòng đợi 60 phút rồi thử lại';
const UPLOAD_MESSAGE = 'Bạn tải lên quá nhiều, vui lòng thử lại sau';
const CAPTCHA_MESSAGE = 'Bạn thao tác quá nhanh, vui lòng xác nhận captcha để tiếp tục';
const skipGet = (req) => req.method === 'GET';

// Lấy / giải captcha không bị apiIdentityLimiter tính (không thì hết lượt là không giải được),
// thay vào đó có giới hạn riêng captchaLimiter
const CAPTCHA_PATHS = ['/api/user/create-captcha', '/api/user/captcha/solve'];
const isCaptchaPath = (req) => CAPTCHA_PATHS.includes(req.originalUrl.split('?')[0]);

/* ---------- Toàn bộ /api ---------- */
const apiIdentityLimiter = createLimiter({
  windowMs: MINUTE, limit: 300, code: 'CAPTCHA_REQUIRED', message: CAPTCHA_MESSAGE, skip: isCaptchaPath
});
// 300 request / phút / người (vượt -> captcha), 3000 / phút / IP (vượt -> chặn)
const apiLimiter = [
  createLimiter({ windowMs: MINUTE, limit: 3000, keyGenerator: byIp, message: API_MESSAGE }),
  apiIdentityLimiter
];

// Lấy + giải captcha: 20 lần / 10 phút / người
const captchaLimiter = createLimiter({ windowMs: 10 * MINUTE, limit: 20, message: API_MESSAGE });

/* ---------- Đăng nhập, đăng ký, OTP, quên mật khẩu ---------- */
const authIdentityLimiter = createLimiter({
  windowMs: HOUR, limit: 5, code: 'CAPTCHA_REQUIRED', message: CAPTCHA_MESSAGE
});
// 5 lần / 60 phút / người (vượt -> captcha), 50 / 60 phút / IP (vượt -> chặn)
const authLimiter = [
  createLimiter({ windowMs: HOUR, limit: 50, keyGenerator: byIp, message: AUTH_MESSAGE }),
  authIdentityLimiter
];

// Gắn ở từng route (controllers/user/*), sau khi đã có req.body.email
const skipNoEmail = (req) => !emailOf(req);
// Sai mật khẩu (login, change-password): 10 lần / giờ / email, đăng nhập đúng không bị tính
const passwordEmailLimiter = createLimiter({
  windowMs: HOUR, limit: 10, keyGenerator: byEmail, skip: skipNoEmail, skipSuccessfulRequests: true,
  message: 'Tài khoản này nhập sai mật khẩu quá nhiều lần, vui lòng thử lại sau 1 giờ'
});
// Gửi OTP (đăng ký + quên mật khẩu dùng chung): 5 mail / giờ / email, gửi lỗi không bị tính
const otpSendEmailLimiter = createLimiter({
  windowMs: HOUR, limit: 5, keyGenerator: byEmail, skip: skipNoEmail, skipFailedRequests: true,
  message: 'Email này đã nhận quá nhiều mã, vui lòng thử lại sau 1 giờ'
});
// Nhập sai OTP quên mật khẩu: 5 lần / 15 phút / email
const otpVerifyEmailLimiter = createLimiter({
  windowMs: 15 * MINUTE, limit: 5, keyGenerator: byEmail, skip: skipNoEmail, skipSuccessfulRequests: true,
  message: 'Nhập sai mã quá nhiều lần, vui lòng đợi 15 phút rồi thử lại'
});

/* ---------- Upload / sửa video ---------- */
// 20 lần / giờ / người, 200 / giờ / IP, bỏ qua GET (chỉ đọc dữ liệu)
const uploadLimiter = [
  createLimiter({ windowMs: HOUR, limit: 200, keyGenerator: byIp, skip: skipGet, message: UPLOAD_MESSAGE }),
  createLimiter({ windowMs: HOUR, limit: 20, skip: skipGet, message: UPLOAD_MESSAGE })
];

/* ---------- Cấp device id mới ---------- */
// 30 id / giờ / IP. Xoá cookie + localStorage để lấy id mới (có lượt mới) thì cũng chỉ được
// chừng này lần. Máy đã có id hợp lệ gọi lại thì không bị tính.
const deviceIssueLimiter = createLimiter({
  windowMs: HOUR,
  limit: 30,
  keyGenerator: byIp,
  skip: (req) => !!req.deviceId,
  message: 'Quá nhiều thiết bị mới từ mạng này, vui lòng thử lại sau'
});

/** Giải captcha đúng -> xoá lượt đã dùng của người này ở các limiter trả CAPTCHA_REQUIRED */
async function resetCaptchaLimits(req) {
  const key = byIdentity(req);
  await Promise.all([apiIdentityLimiter.resetKey(key), authIdentityLimiter.resetKey(key)]);
}

module.exports = {
  apiLimiter,
  authLimiter,
  uploadLimiter,
  deviceIssueLimiter,
  captchaLimiter,
  CAPTCHA_PATHS,
  passwordEmailLimiter,
  otpSendEmailLimiter,
  otpVerifyEmailLimiter,
  resetCaptchaLimits
};
