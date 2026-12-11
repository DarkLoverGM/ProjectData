// Đăng nhập bằng Google qua Firebase Authentication, mount tại /api/auth:
//   POST /api/auth/firebase { idToken } -> xác minh ID token, ghi cookie đăng nhập, trả về user
// Frontend lấy idToken bằng signInWithPopup (src/utils/firebaseAuth.js).
// Cần service account Firebase trong server/.env (xem utils/firebase.js) và bật Google trong
// Firebase Console > Authentication > Sign-in method.
const express = require('express');
const router = express.Router();
const { getAuth } = require('firebase-admin/auth');
const AuthServices = require('../../services/AuthServices');
const { setAuthCookies } = require('../../utils/authCookies');
const { getFirebaseApp } = require('../../utils/firebase');
const { banMessage } = require('../../utils/banList');
const authService = new AuthServices();

/**
 * Đổi token Firebase sang dạng profile mà loginWithGoogle() nhận.
 * `sub` lấy Google ID gốc (không phải Firebase uid) để khớp google_id của tài khoản đã liên kết
 * từ trước khi chuyển sang Firebase.
 */
function profileOf(decoded) {
    const googleId = decoded.firebase?.identities?.['google.com']?.[0];
    if (decoded.firebase?.sign_in_provider !== 'google.com' || !googleId) return null;
    return {
        sub: googleId,
        email: decoded.email,
        email_verified: decoded.email_verified,
        name: decoded.name,
        picture: decoded.picture,
    };
}

router.post('/firebase', async (req, res) => {
    const { idToken } = req.body || {};
    if (typeof idToken !== 'string' || !idToken) {
        return res.status(400).json({ success: false, message: 'Thiếu idToken' });
    }

    const app = getFirebaseApp();
    if (!app) {
        console.error('Firebase Auth: thiếu service account (FIREBASE_SERVICE_ACCOUNT_PATH ...) trong server/.env');
        return res.status(500).json({ success: false, message: 'Server chưa cấu hình đăng nhập Google' });
    }

    let decoded;
    try {
        // checkRevoked: tài khoản bị vô hiệu hoá trên Firebase thì không đăng nhập được
        decoded = await getAuth(app).verifyIdToken(idToken, true);
    } catch (err) {
        console.error('Firebase verifyIdToken error:', err.code || err.message);
        return res.status(401).json({ success: false, message: 'Phiên đăng nhập Google không hợp lệ, vui lòng thử lại' });
    }

    const profile = profileOf(decoded);
    if (!profile) {
        return res.status(400).json({ success: false, message: 'Chỉ hỗ trợ đăng nhập bằng tài khoản Google' });
    }

    try {
        const user = await authService.loginWithGoogle(profile);
        if (!user) {
            return res.status(403).json({ success: false, message: 'Email Google chưa được xác minh' });
        }

        const ban = await authService.getActiveBan(user.id);
        if (ban) {
            return res.status(403).json({ success: false, code: 'ACCOUNT_BANNED', message: banMessage(ban) });
        }

        const expires = setAuthCookies(res, authService, user);
        res.json({ success: true, message: 'Đăng nhập thành công', user, ...expires });
    } catch (err) {
        console.error('Firebase login error:', err);
        res.status(500).json({ success: false, message: 'Lỗi server' });
    }
});

module.exports = router;
