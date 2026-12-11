const crypto = require('crypto');
const { baseCookie } = require('../utils/authCookies');

// Mỗi trình duyệt có 1 device id riêng để rate limit đếm theo từng máy thay vì theo IP
// (nhiều người chung wifi = chung IP).
//
// Id dạng "<uuid>.<chữ ký HMAC>" do server cấp ở POST /api/device, được lưu 2 nơi:
//  - cookie device_id (httpOnly, trình duyệt tự gửi)
//  - localStorage, frontend gửi lại qua header X-Device-Id (src/utils/deviceId.js)
// Xoá 1 trong 2 thì nơi còn lại khôi phục. Chữ ký đảm bảo client không tự bịa id được;
// số id mới mỗi IP xin được bị giới hạn (deviceIssueLimiter trong rateLimit.js).
const DEVICE_COOKIE = 'device_id';
const DEVICE_HEADER = 'x-device-id';
const ONE_YEAR = 365 * 24 * 60 * 60 * 1000;
const SECRET = process.env.COOKIE_SECRET || process.env.JWT_SECRET;
const TOKEN_RE = /^([0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12})\.([A-Za-z0-9_-]{43})$/;

const sign = (id) => crypto.createHmac('sha256', SECRET).update(id).digest('base64url');

/** Trả về token nếu đúng định dạng và đúng chữ ký, ngược lại null */
function verify(token) {
  const match = typeof token === 'string' && token.match(TOKEN_RE);
  if (!match) return null;
  const expected = Buffer.from(sign(match[1]));
  const actual = Buffer.from(match[2]);
  return crypto.timingSafeEqual(expected, actual) ? token : null;
}

const setDeviceCookie = (res, token) =>
  res.cookie(DEVICE_COOKIE, token, { ...baseCookie, maxAge: ONE_YEAR });

// Gắn req.deviceId (null nếu chưa có id hợp lệ -> rate limit đếm theo IP)
function deviceId(req, res, next) {
  const fromCookie = verify(req.cookies?.[DEVICE_COOKIE]);
  const fromHeader = fromCookie ? null : verify(req.get(DEVICE_HEADER));
  req.deviceId = fromCookie || fromHeader;
  // Cookie bị xoá nhưng localStorage còn -> ghi lại cookie
  if (fromHeader) setDeviceCookie(res, fromHeader);
  next();
}

// POST /api/device: trả id đang có, chưa có thì cấp mới
function issueDeviceId(req, res) {
  let token = req.deviceId;
  if (!token) {
    const id = crypto.randomUUID();
    token = `${id}.${sign(id)}`;
    setDeviceCookie(res, token);
  }
  res.json({ deviceId: token });
}

module.exports = { deviceId, issueDeviceId, DEVICE_COOKIE, DEVICE_HEADER };
