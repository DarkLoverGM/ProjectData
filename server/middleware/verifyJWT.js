const jwt = require("jsonwebtoken");
require("dotenv").config()
const banList = require("../utils/banList");
const JWT_SECRET = process.env.JWT_SECRET;

function readToken(req) {
  const authHeader = req.headers.authorization || req.headers.Authorization;
  if (authHeader?.startsWith("Bearer ")) return authHeader.split(" ")[1];
  return req.cookies?.token || null;
}

/**
 * Luôn trả 401 kèm `code` để frontend (src/utils/authFetch.js) biết lúc nào cần refresh:
 * - NO_TOKEN:      chưa đăng nhập -> không refresh
 * - TOKEN_EXPIRED: access token hết hạn -> refresh rồi gửi lại request
 * - TOKEN_INVALID: token sai/hỏng -> thử refresh, không được thì coi như đăng xuất
 */
function tokenError(res, err) {
  const expired = err.name === "TokenExpiredError";
  return res.status(401).json({
    code: expired ? "TOKEN_EXPIRED" : "TOKEN_INVALID",
    error: expired ? "Token đã hết hạn" : "Token không hợp lệ",
  });
}

function verifyToken(req, res, next) {
  const token = readToken(req);
  if (!token) return res.status(401).json({ code: "NO_TOKEN", error: "Không có token" });

  try {
    req.user = jwt.verify(token, JWT_SECRET);
  } catch (err) {
    return tokenError(res, err);
  }
  // Bị admin khoá: chặn ngay cả khi access token vẫn còn hạn
  if (banList.isBanned(req.user.id)) {
    return res.status(403).json({ code: "ACCOUNT_BANNED", error: "Tài khoản đã bị khoá" });
  }
  next();
}

/**
 * Không có token -> khách. Có token mà hết hạn/hỏng -> 401 để frontend refresh
 * (nếu cứ coi là khách thì user đang đăng nhập sẽ thấy like/lưu... bị mất sau mỗi lần token hết hạn).
 */
function optionalVerify(req, res, next) {
  const token = readToken(req);
  if (!token) return next();

  try {
    const user = jwt.verify(token, JWT_SECRET);
    // Người bị khoá vẫn xem được như khách
    if (!banList.isBanned(user.id)) req.user = user;
    next();
  } catch (err) {
    return tokenError(res, err);
  }
}

/**
 * Đọc user từ token mà không chặn request (token hỏng/hết hạn/bị khoá -> null).
 * Dùng cho rate limit (middleware/rateLimit.js) chạy trước verifyToken của từng route.
 */
function peekUser(req) {
  if (req._peekedUser !== undefined) return req._peekedUser;
  let user = null;
  const token = readToken(req);
  if (token) {
    try {
      user = jwt.verify(token, JWT_SECRET);
      if (banList.isBanned(user.id)) user = null;
    } catch {
      user = null;
    }
  }
  req._peekedUser = user;
  return user;
}

module.exports = {
  verifyToken,
  optionalVerify,
  peekUser,
};
