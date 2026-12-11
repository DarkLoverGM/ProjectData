const { col, NO_ID, CI } = require('../models/connectDB');
const bcrypt = require('bcrypt');
const jwt = require('jsonwebtoken');
const crypto = require('crypto');
const path = require('path');

require('dotenv').config({ path: path.join(__dirname, '../.env') });
const JWT_SECRET = process.env.JWT_SECRET;
// Refresh token ký bằng secret riêng: lộ access token cũng không tự tạo được refresh token
const JWT_REFRESH_SECRET = process.env.JWT_REFRESH_SECRET || `${JWT_SECRET}_refresh`;
// Đổi trong .env để test, vd. ACCESS_TOKEN_EXPIRES=30s REFRESH_TOKEN_EXPIRES=5m
const ACCESS_TOKEN_EXPIRES = process.env.ACCESS_TOKEN_EXPIRES || '15m';
const REFRESH_TOKEN_EXPIRES = process.env.REFRESH_TOKEN_EXPIRES || '7d';

// Ma xac minh email khi dang ky
const REGISTER_CODE_EXPIRES_MINUTES = 10;
const REGISTER_CODE_MAX_ATTEMPTS = 5;
const REGISTER_CODE_RESEND_SECONDS = 60;
const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

const { dateAfterMinutes } = require('../utils/dateTime');
const { activeBan } = require('../utils/banList');

// Email/username so khong phan biet hoa thuong nhu MySQL cu (xem CI trong connectDB.js)
const findUserByEmail = (email, projection = { _id: 0 }) =>
    email ? col('users').findOne({ email }, { projection, collation: CI }) : null;
const usernameTaken = async (username) =>
    !!(await col('users').findOne({ username }, { projection: { _id: 1 }, collation: CI }));

class AuthServices {

    // ==================== LOGIN ====================

    /**
     * Authenticate a user by email + password.
     * @returns {object|null} user object (without password) or null
     */
    async login(email, password) {
        if (!email || !password) return null;

        const user = await findUserByEmail(email);
        // Tài khoản tạo bằng Google chưa đặt mật khẩu -> chỉ đăng nhập được qua Google
        if (!user || !user.password) return null;

        const match = await bcrypt.compare(password, user.password);
        if (!match) return null;

        return {
            id: user.id,
            email: user.email,
            username: user.username,
            role: user.role,
            avatar: user.avatar,
            // Đúng mật khẩu nhưng đang bị khoá -> controller trả 403 kèm lý do
            ban: activeBan(user),
        };
    }

    /** Thông tin khoá hiện tại của user (xem utils/banList.js), null nếu không bị khoá */
    async getActiveBan(userId) {
        const user = await col('users').findOne(
            { id: String(userId) },
            { projection: { _id: 0, banned_until: 1, ban_reason: 1 } }
        );
        return activeBan(user);
    }

    // ==================== REGISTER ====================

    /**
     * Tạo mã xác minh email để đăng ký, lưu hash vào collection email_verification.
     * Mỗi email chỉ có 1 mã hiệu lực, phải đợi REGISTER_CODE_RESEND_SECONDS mới gửi lại được.
     * @returns {{ success: boolean, code?: string, status?: number, message?: string, retryAfter?: number }}
     */
    async createRegisterCode(email) {
        if (!email || !EMAIL_RE.test(email)) {
            return { success: false, status: 400, message: 'Email không hợp lệ' };
        }

        if (await findUserByEmail(email, { _id: 1 })) {
            return { success: false, status: 409, message: 'Email đã tồn tại' };
        }

        const recent = await col('email_verification').findOne({ email }, { projection: { _id: 0, createAt: 1 } });
        const age = recent ? Math.floor((Date.now() - recent.createAt.getTime()) / 1000) : Infinity;
        if (age < REGISTER_CODE_RESEND_SECONDS) {
            const retryAfter = REGISTER_CODE_RESEND_SECONDS - age;
            return { success: false, status: 429, retryAfter, message: `Vui lòng đợi ${retryAfter}s rồi gửi lại mã` };
        }

        const code = crypto.randomInt(100000, 1000000).toString();
        const codeHash = await bcrypt.hash(code, 10);

        const now = Date.now();
        // Moi email 1 ma (unique index email): ghi de ma cu bang upsert
        await col('email_verification').replaceOne(
            { email },
            {
                email,
                code_hash: codeHash,
                attempts: 0,
                createAt: new Date(now),
                expiresAt: dateAfterMinutes(REGISTER_CODE_EXPIRES_MINUTES, now),
            },
            { upsert: true }
        );

        return { success: true, code, expiresMinutes: REGISTER_CODE_EXPIRES_MINUTES };
    }

    /** Huỷ mã (vd. gửi mail lỗi) để người dùng không phải đợi hết thời gian chờ gửi lại */
    async discardRegisterCode(email) {
        if (!email) return;
        await col('email_verification').deleteOne({ email });
    }

    /** @returns {{ success: boolean, message?: string }} */
    async _checkRegisterCode(email, code) {
        const record = email ? await col('email_verification').findOne({ email }, NO_ID) : null;
        if (!record) {
            return { success: false, message: 'Chưa gửi mã xác minh tới email này. Vui lòng bấm "Gửi mã".' };
        }
        if (record.expiresAt <= new Date()) {
            return { success: false, message: 'Mã xác minh đã hết hạn. Vui lòng gửi lại mã.' };
        }
        if (record.attempts >= REGISTER_CODE_MAX_ATTEMPTS) {
            return { success: false, message: 'Bạn đã nhập sai quá nhiều lần. Vui lòng gửi lại mã.' };
        }

        const match = await bcrypt.compare(String(code || ''), record.code_hash);
        if (!match) {
            await col('email_verification').updateOne({ email }, { $inc: { attempts: 1 } });
            const left = REGISTER_CODE_MAX_ATTEMPTS - record.attempts - 1;
            return { success: false, message: `Mã xác minh không đúng. Còn ${left} lần thử.` };
        }

        return { success: true };
    }

    /**
     * Register a new user. Checks for duplicate email/username, then the email verification code.
     * @returns {{ success: boolean, status?: number, message?: string, user?: object }}
     */
    async register(username, email, password, code, avatar = '/default-avatar.png') {
        if (!username || !email || !password || !code) {
            return { success: false, status: 400, message: 'Thiếu thông tin bắt buộc' };
        }

        // Check email
        if (await findUserByEmail(email, { _id: 1 })) {
            return { success: false, status: 409, message: 'Email đã tồn tại' };
        }

        // Check username
        if (await usernameTaken(username)) {
            return { success: false, status: 409, message: 'Username đã tồn tại' };
        }

        // Check mã xác minh sau cùng: trùng username thì sửa lại là dùng tiếp được mã cũ
        const codeCheck = await this._checkRegisterCode(email, code);
        if (!codeCheck.success) {
            return { success: false, status: 400, message: codeCheck.message };
        }

        const hashedPassword = await bcrypt.hash(password, 10);
        const userId = crypto.randomUUID();

        await col('users').insertOne({
            id: userId,
            username,
            email,
            password: hashedPassword,
            role: 'user',
            avatar,
            banner: null,
            created_at: new Date(),
        });

        await col('library').insertOne({
            id: String(Date.now()),
            user_id: userId,
            library_name: `Thư viện của ${username}`,
        });

        // Mã đã dùng xong -> xoá để không dùng lại được
        await this.discardRegisterCode(email);

        return {
            success: true,
            user: { id: userId, username, email, role: 'user', avatar },
        };
    }

    // ==================== GOOGLE ====================

    /**
     * Đăng nhập bằng Google: tìm theo google_id, rồi theo email (gắn google_id vào tài khoản cũ),
     * không có thì tạo user mới (password null, đặt sau bằng Quên mật khẩu).
     * @param {{ sub: string, email: string, email_verified: boolean, name?: string, picture?: string }} profile
     *        thông tin từ Google userinfo
     * @returns {object|null} user giống `login()`, null nếu email Google chưa xác minh
     */
    async loginWithGoogle(profile) {
        // Email chưa xác minh thì không được gắn vào tài khoản có sẵn (chiếm tài khoản người khác)
        if (!profile?.sub || !profile.email || !profile.email_verified) return null;

        const projection = { _id: 0, id: 1, email: 1, username: 1, role: 1, avatar: 1 };
        let user = await col('users').findOne({ google_id: profile.sub }, { projection });

        if (!user) {
            user = await findUserByEmail(profile.email, projection);
            if (user) {
                await col('users').updateOne({ id: user.id }, { $set: { google_id: profile.sub } });
            }
        }

        if (!user) {
            const userId = crypto.randomUUID();
            const username = await this._uniqueUsername(profile.name || profile.email.split('@')[0]);
            user = {
                id: userId,
                email: profile.email,
                username,
                role: 'user',
                avatar: profile.picture || '/default-avatar.png',
            };
            await col('users').insertOne({ ...user, password: null, banner: null, google_id: profile.sub, created_at: new Date() });
            await col('library').insertOne({
                id: String(Date.now()),
                user_id: userId,
                library_name: `Thư viện của ${username}`,
            });
        }

        return user;
    }

    /** Tên Google có thể trùng username người khác -> thêm số ngẫu nhiên phía sau */
    async _uniqueUsername(base) {
        const name = String(base).trim().slice(0, 40) || 'user';
        if (!(await usernameTaken(name))) return name;
        for (let i = 0; i < 10; i++) {
            const candidate = `${name}${crypto.randomInt(1000, 10000)}`;
            if (!(await usernameTaken(candidate))) return candidate;
        }
        return `${name}${crypto.randomUUID().slice(0, 8)}`;
    }

    // ==================== TOKEN ====================

    /**
     * Access token ngắn hạn (ACCESS_TOKEN_EXPIRES), gửi kèm mọi request qua cookie `token`.
     */
    generateToken(user) {
        return jwt.sign(
            {
                id: user.id,
                email: user.email,
                username: user.username,
                role: user.role,
            },
            JWT_SECRET,
            { expiresIn: ACCESS_TOKEN_EXPIRES }
        );
    }

    /**
     * Refresh token dài hạn (REFRESH_TOKEN_EXPIRES), chỉ dùng để xin access token mới.
     * Chỉ chứa id: thông tin còn lại lấy lại từ DB mỗi lần refresh (đổi role/tên có hiệu lực ngay).
     */
    refreshToken(user) {
        return jwt.sign(
            { id: user.id, type: 'refresh' },
            JWT_REFRESH_SECRET,
            { expiresIn: REFRESH_TOKEN_EXPIRES }
        );
    }

    /** @returns {object|null} payload nếu refresh token hợp lệ */
    verifyRefreshToken(token) {
        try {
            const decoded = jwt.verify(token, JWT_REFRESH_SECRET);
            return decoded.type === 'refresh' ? decoded : null;
        } catch {
            return null;
        }
    }

    /**
     * Verify an existing JWT and return the decoded payload.
     * @returns {object|null}
     */
    verifyToken(token) {
        try {
            return jwt.verify(token, JWT_SECRET);
        } catch {
            return null;
        }
    }

    // ==================== USER LOOKUP ====================

    /**
     * Get a user by ID (safe fields only — no password).
     */
    async getUserById(userId) {
        if (!userId) return null;
        return col('users').findOne(
            { id: String(userId) },
            { projection: { _id: 0, id: 1, email: 1, username: 1, role: 1, avatar: 1 } }
        );
    }
}

module.exports = AuthServices;