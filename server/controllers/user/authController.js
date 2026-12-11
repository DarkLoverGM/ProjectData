const express = require('express');
const router = express.Router();
const AuthServices = require('../../services/AuthServices');
const UserServices = require('../../services/UserServices');
const { sendOTPEmail } = require('../../utils/mailer');
const authService = new AuthServices();
const userService = new UserServices();
const jwt = require('jsonwebtoken');
const { setAuthCookies, clearAuthCookies, expiresAtOf } = require('../../utils/authCookies');
const { banMessage } = require('../../utils/banList');
const { imageUpload, storeImage, removeUploadedImages, removeStoredImage, DEFAULT_AVATAR } = require('../../utils/imageUpload');
const { passwordEmailLimiter, otpSendEmailLimiter } = require('../../middleware/rateLimit');
/* ================= LOGIN ================= */
router.post('/login', passwordEmailLimiter, async (req, res) => {
    const { email, password } = req.body;
    try {
        if (!email || !password) {
            return res.status(400).json({
                success: false,
                message: 'Thiếu email hoặc mật khẩu'
            });
        }

        const user = await authService.login(email, password);

        if (!user) {
            return res.status(401).json({
                success: false,
                message: 'Email hoặc mật khẩu không đúng'
            });
        }

        if (user.ban) {
            return res.status(403).json({
                success: false,
                code: 'ACCOUNT_BANNED',
                message: banMessage(user.ban),
                bannedUntil: user.ban.until,
            });
        }

        const expires = setAuthCookies(res, authService, user);

        res.json({
            success: true,
            message: 'Đăng nhập thành công',
            ...expires,
            user: {
                id: user.id,
                email: user.email,
                username: user.username,
                role: user.role,
                avatar: user.avatar
            }
        });
    } catch (error) {
        console.error('Login error:', error);
        res.status(500).json({
            success: false,
            message: 'Lỗi server'
        });
    }
});

/* ================= REGISTER - SEND EMAIL CODE ================= */
// Bắt buộc qua captcha trước khi gửi mail để không bị dùng để spam email người khác
router.post('/register/send-code', otpSendEmailLimiter, async (req, res) => {
    const { email, captchaToken, captchaInput } = req.body;
    try {
        if (!userService.verifyCaptcha(captchaToken, captchaInput)) {
            return res.status(400).json({
                success: false,
                code: 'CAPTCHA_INVALID',
                message: 'CAPTCHA sai hoặc đã hết hạn'
            });
        }

        const result = await authService.createRegisterCode(email);
        if (!result.success) {
            return res.status(result.status).json({
                success: false,
                message: result.message,
                retryAfter: result.retryAfter
            });
        }

        try {
            await sendOTPEmail(email, result.code, 'Mã xác minh email đăng ký', {
                purpose: 'register',
                expiresMinutes: result.expiresMinutes
            });
        } catch (mailErr) {
            await authService.discardRegisterCode(email);
            throw mailErr;
        }

        res.json({
            success: true,
            message: 'Đã gửi mã xác minh tới email'
        });
    } catch (error) {
        console.error('Send register code error:', error);
        res.status(500).json({
            success: false,
            message: 'Không gửi được mã xác minh, vui lòng thử lại'
        });
    }
});

/* ================= REGISTER ================= */
// Gửi multipart/form-data, field `avatar` không bắt buộc (không có thì dùng ảnh mặc định)
router.post('/register', imageUpload(['avatar']), async (req, res) => {
    const { username, email, password, code } = req.body;
    let uploaded = null;
    try {
        uploaded = await storeImage(req, 'avatar');
        const result = await authService.register(username, email, password, code, uploaded || DEFAULT_AVATAR);

        if (!result.success) {
            removeStoredImage(uploaded);
            return res.status(result.status || 409).json({
                success: false,
                message: result.message
            });
        }

        res.status(201).json({
            success: true,
            message: 'Đăng ký thành công',
            data: result.user
        });
    } catch (error) {
        removeUploadedImages(req);
        removeStoredImage(uploaded);
        console.error('Register error:', error);
        res.status(500).json({
            success: false,
            message: 'Lỗi server'
        });
    }
});

/* ================= TOKEN REFRESH ================= */
// Đổi refresh token (cookie `refreshToken`) lấy cặp token mới. Refresh token cũ bị thay luôn.
router.post('/token-refresh', async (req, res) => {
    const decoded = authService.verifyRefreshToken(req.cookies.refreshToken);
    if (!decoded) {
        clearAuthCookies(res);
        return res.status(401).json({
            success: false,
            code: 'REFRESH_INVALID',
            message: 'Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại'
        });
    }

    try {
        // Lấy lại từ DB: user bị xoá thì không refresh được, đổi role có hiệu lực ngay
        const user = await authService.getUserById(decoded.id);
        if (!user) {
            clearAuthCookies(res);
            return res.status(401).json({
                success: false,
                code: 'REFRESH_INVALID',
                message: 'Không xác thực được người dùng'
            });
        }

        // 401 (không phải 403) để frontend coi như hết phiên và đăng xuất
        const ban = await authService.getActiveBan(user.id);
        if (ban) {
            clearAuthCookies(res);
            return res.status(401).json({
                success: false,
                code: 'ACCOUNT_BANNED',
                message: banMessage(ban)
            });
        }

        const expires = setAuthCookies(res, authService, user);
        res.json({
            success: true,
            message: 'Làm mới token thành công',
            ...expires,
        });
    } catch (error) {
        console.error('Token refresh error:', error);
        res.status(500).json({
            success: false,
            message: 'Lỗi server'
        });
    }
});

/* ================= TOKEN STATUS (để test) ================= */
// Chỉ trả hạn dùng của token trong cookie của chính người gọi, không trả nội dung token
router.get('/token-status', (req, res) => {
    const describe = (token, verify) => {
        if (!token) return { present: false };
        const expiresAt = expiresAtOf(token);
        return { present: true, valid: verify(token), expiresAt };
    };
    const verifyAccess = (t) => {
        try { jwt.verify(t, process.env.JWT_SECRET); return true; } catch { return false; }
    };

    res.json({
        now: Date.now(),
        access: describe(req.cookies.token, verifyAccess),
        refresh: describe(req.cookies.refreshToken, (t) => !!authService.verifyRefreshToken(t)),
        config: {
            accessExpires: process.env.ACCESS_TOKEN_EXPIRES || '15m',
            refreshExpires: process.env.REFRESH_TOKEN_EXPIRES || '7d',
        },
    });
});

/* ================= LOGOUT ================= */
router.post('/logout', (req, res) => {
    clearAuthCookies(res);

    res.json({
        success: true,
        message: 'Đăng xuất thành công'
    });
});

module.exports = router;
