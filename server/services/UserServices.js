const { col, NO_ID, CI, ignoreDuplicate } = require('../models/connectDB');
const bcrypt = require('bcrypt');
const crypto = require('crypto');
const { dateAfterMinutes } = require('../utils/dateTime');

const OTP_EXPIRES_MINUTES = 5;
const OTP_MAX_ATTEMPTS = 5;

const SAFE_USER = { _id: 0, id: 1, username: 1, email: 1, role: 1, avatar: 1, banner: 1 };

// In-memory store for captcha tokens, dùng chung cho mọi instance UserServices
// (mỗi controller tự new UserServices() nên không thể để store trong constructor)
const captchaStore = new Map();
// Captcha tạo ra mà không ai nhập sẽ nằm mãi trong Map -> spam /create-captcha là đầy RAM.
// Định kỳ xoá mã hết hạn; unref() để timer không giữ process sống khi tắt server.
const CAPTCHA_MAX = 10000;
setInterval(() => {
    const now = Date.now();
    for (const [token, data] of captchaStore) {
        if (now > data.expiresAt) captchaStore.delete(token);
    }
}, 60 * 1000).unref();

class UserServices {
    constructor() {
        this.store = captchaStore;
    }

    // ================================================================
    //  USER LOOKUP
    // ================================================================

    /**
     * Find a user by email (full row).
     * @returns {object|null}
     */
    async findUserByEmail(email) {
        // Thieu email thi tra null luon: Mongo doi undefined thanh null va se khop user khong co email
        if (!email) return null;
        return col('users').findOne({ email }, { ...NO_ID, collation: CI });
    }

    /**
     * Find a user by ID (safe fields — no password).
     * @returns {object|null}
     */
    async findUserById(userId) {
        if (!userId) return null;
        return col('users').findOne({ id: String(userId) }, { projection: SAFE_USER });
    }

    /**
     * Find user from DB by email (safe fields for frontend).
     * @returns {object|null}
     */
    async findUserFromDB(email) {
        if (!email) return null;
        return col('users').findOne(
            { email },
            { projection: { _id: 0, id: 1, email: 1, username: 1, avatar: 1, role: 1 }, collation: CI }
        );
    }

    /**
     * Get public user data for profile page (username, avatar, followers).
     * @returns {object|null}
     */
    async getUserPublicData(userId) {
        if (!userId) return null;
        const user = await col('users').findOne(
            { id: String(userId) },
            { projection: { _id: 0, id: 1, username: 1, avatar: 1, banner: 1 } }
        );
        if (!user) return null;
        const followers = await col('followers').countDocuments({ following_id: user.id });
        return { ...user, followers };
    }

    // ================================================================
    //  PROFILE UPDATE
    // ================================================================

    /**
     * Update user profile fields (username, email, avatar and/or banner).
     */
    async updateProfile(userId, { username, email, avatar, banner }) {
        const updates = {};
        if (username) updates.username = username;
        if (email) updates.email = email;
        if (avatar) updates.avatar = avatar;
        if (banner) updates.banner = banner;

        if (Object.keys(updates).length === 0) return;

        await col('users').updateOne({ id: String(userId) }, { $set: updates });
    }

    // ================================================================
    //  PASSWORD
    // ================================================================

    /**
     * Change password (verify old password first).
     * @returns {{ success: boolean, message: string }}
     */
    async changePassword(userId, oldPassword, newPassword) {
        const user = userId
            ? await col('users').findOne({ id: String(userId) }, { projection: { _id: 0, id: 1, password: 1 } })
            : null;
        if (!user) {
            return { success: false, message: 'Người dùng không tồn tại' };
        }

        if (!user.password) {
            return { success: false, message: 'Tài khoản đăng nhập bằng Google chưa có mật khẩu, hãy dùng Quên mật khẩu để đặt' };
        }

        const match = await bcrypt.compare(oldPassword, user.password);
        if (!match) {
            return { success: false, message: 'Mật khẩu cũ không đúng' };
        }

        const hashedPassword = await bcrypt.hash(newPassword, 10);
        await col('users').updateOne({ id: user.id }, { $set: { password: hashedPassword } });

        return { success: true, message: 'Đổi mật khẩu thành công' };
    }

    /**
     * Reset password directly (after OTP verification, no old-password check).
     * Also clears OTP fields.
     * @returns {{ success: boolean, message: string }}
     */
    async resetPassword(userId, newPassword) {
        const hashed = await bcrypt.hash(newPassword, 10);
        await col('users').updateOne({ id: String(userId) }, { $set: { password: hashed } });
        // OTP da dung xong -> xoa de khong dung lai duoc
        await col('user_resetpass').deleteMany({ user_id: String(userId) });
        return { success: true, message: 'Đặt lại mật khẩu thành công' };
    }

    // ================================================================
    //  OTP
    // ================================================================

    /**
     * Create an OTP, store its hash in user_resetpass.
     * Mỗi user chỉ có 1 OTP hiệu lực: tạo mã mới sẽ xoá mã cũ.
     * @returns {{ success: boolean, otp?: string, userId?: string, message?: string }}
     */
    async createOTP(email) {
        const user = await this.findUserByEmail(email);
        if (!user) {
            return { success: false, message: 'Người dùng không tồn tại' };
        }

        const userId = user.id;
        const otp = crypto.randomInt(100000, 1000000).toString();
        const hashedOTP = await bcrypt.hash(otp, 10);

        await col('user_resetpass').deleteMany({ user_id: userId });
        await col('user_resetpass').insertOne({
            id: crypto.randomUUID(),
            user_id: userId,
            otp_hash: hashedOTP,
            attemps: 0,
            verified: 0,
            createAt: new Date(),
            expiresAt: dateAfterMinutes(OTP_EXPIRES_MINUTES),
        });

        return { success: true, otp, userId };
    }

    /** Dùng cho luồng /find-user — giống createOTP */
    async createOTPResetPass(email) {
        return this.createOTP(email);
    }

    /** Lấy OTP mới nhất của user theo email (kèm cờ hết hạn) */
    async _getLatestOTP(email) {
        const user = await this.findUserByEmail(email);
        if (!user) return null;
        const record = await col('user_resetpass').findOne(
            { user_id: user.id },
            { ...NO_ID, sort: { createAt: -1 } }
        );
        if (!record) return null;
        return { ...record, expired: !record.expiresAt || record.expiresAt <= new Date() };
    }

    /**
     * Verify an OTP for a given email.
     * @returns {{ success: boolean, message: string, userId?: string }}
     */
    async verifyOTP(email, otp) {
        const record = await this._getLatestOTP(email);
        if (!record) {
            return { success: false, message: 'Không tìm thấy OTP. Vui lòng yêu cầu mã mới.' };
        }
        if (record.expired) {
            return { success: false, message: 'OTP đã hết hạn.' };
        }
        if (record.attemps >= OTP_MAX_ATTEMPTS) {
            return { success: false, message: 'Bạn đã nhập sai quá nhiều lần. Vui lòng yêu cầu mã mới.' };
        }

        const match = await bcrypt.compare(String(otp || ''), record.otp_hash);
        if (!match) {
            await col('user_resetpass').updateOne({ id: record.id }, { $inc: { attemps: 1 } });
            const left = OTP_MAX_ATTEMPTS - record.attemps - 1;
            return { success: false, message: `OTP không đúng. Còn ${left} lần thử.` };
        }

        await col('user_resetpass').updateOne({ id: record.id }, { $set: { verified: 1 } });

        return { success: true, message: 'OTP hợp lệ. Bạn có thể đổi mật khẩu.', userId: record.user_id };
    }

    /**
     * Check if OTP has been verified for a given email before allowing password reset.
     * @returns {{ verified: boolean, userId?: string, message?: string }}
     */
    async checkOTPVerified(email) {
        const record = await this._getLatestOTP(email);
        if (!record || !record.verified) {
            return { verified: false, message: 'OTP chưa được xác minh.' };
        }
        if (record.expired) {
            return { verified: false, message: 'Phiên đặt lại mật khẩu đã hết hạn. Vui lòng yêu cầu mã mới.' };
        }

        return { verified: true, userId: record.user_id };
    }

    // ================================================================
    //  BLOCKED USERS ("không đề xuất video của người này") & REPORT USER
    // ================================================================

    /**
     * Get the list of user IDs that `userId` has blocked.
     * @returns {string[]}
     */
    async getBlockedUsers(userId) {
        const rows = await col('blocked_users')
            .find({ user_id: String(userId) }, { projection: { _id: 0, blocked_id: 1 } })
            .toArray();
        return rows.map((r) => String(r.blocked_id));
    }

    /**
     * Block a user. Trả lỗi nếu tự chặn mình hoặc người bị chặn không tồn tại; chặn lại lần nữa thì bỏ qua.
     * @returns {{ success: boolean, status?: number, message: string }}
     */
    async blockUser(userId, blockedId) {
        if (String(userId) === String(blockedId)) {
            return { success: false, status: 400, message: 'Không thể tự chặn chính mình' };
        }
        const target = await this.findUserById(blockedId);
        if (!target) {
            return { success: false, status: 404, message: 'Không tìm thấy người dùng' };
        }
        // Thay INSERT IGNORE: upsert theo cap (user_id, blocked_id), da co thi giu nguyen
        await ignoreDuplicate(col('blocked_users').updateOne(
            { user_id: String(userId), blocked_id: String(blockedId) },
            { $setOnInsert: { created_at: new Date() } },
            { upsert: true }
        ));
        return { success: true, message: `Sẽ không đề xuất video của ${target.username} nữa` };
    }

    /**
     * Unblock a user (không có trong danh sách thì cũng coi như thành công).
     */
    async unblockUser(userId, blockedId) {
        await col('blocked_users').deleteOne({ user_id: String(userId), blocked_id: String(blockedId) });
        return { success: true, message: 'Đã đề xuất lại video của người dùng này' };
    }

    /**
     * Gửi báo cáo 1 người dùng (lưu vào reports, admin xử lý sau).
     * @returns {{ success: boolean, status?: number, message: string }}
     */
    async reportUser(reporterId, reportedId, reason, detail) {
        if (!reason) {
            return { success: false, status: 400, message: 'Vui lòng chọn lý do báo cáo' };
        }
        if (String(reporterId) === String(reportedId)) {
            return { success: false, status: 400, message: 'Không thể tự báo cáo chính mình' };
        }
        const target = await this.findUserById(reportedId);
        if (!target) {
            return { success: false, status: 404, message: 'Không tìm thấy người dùng' };
        }
        // Chặn spam: mỗi người chỉ có 1 báo cáo đang chờ xử lý cho cùng 1 user
        // (comment_id: null trong Mongo khop ca field null lan field khong ton tai)
        const pending = await col('reports').findOne({
            reporter: String(reporterId),
            reported_user: String(reportedId),
            comment_id: null,
            status: 'pending',
        });
        if (pending) {
            return { success: false, status: 409, message: 'Bạn đã báo cáo người dùng này, vui lòng chờ xử lý' };
        }

        await col('reports').insertOne({
            id: crypto.randomUUID(),
            comment_id: null,
            reported_user: String(reportedId),
            reporter: String(reporterId),
            reason: String(reason).slice(0, 255),
            detail: detail || '',
            created_at: new Date(),
            status: 'pending',
        });
        return { success: true, message: 'Đã gửi báo cáo, chúng tôi sẽ xem xét sớm nhất có thể' };
    }

    // ================================================================
    //  GROUPS / LIBRARY
    // ================================================================

    async createGroup(groupName, userId) {
        if (!(await this.findUserById(userId))) return { success: false, reason: 'USER_INVALID' };

        const exists = await col('library').findOne({ library_name: groupName, user_id: String(userId) });
        if (exists) {
            return { success: false, reason: 'GROUP_EXISTED' };
        }

        await col('library').insertOne({
            id: crypto.randomUUID(),
            user_id: String(userId),
            library_name: groupName,
        });
        return { success: true, reason: 'GROUP_CREATED_SUCCESSFUL' };
    }

    async removeFromGroup(groupName, videoId, userId) {
        if (!(await this.findUserById(userId))) return { success: false, message: 'USER_NOT_FOUND' };

        const group = await col('library').findOne({ user_id: String(userId), library_name: groupName });
        if (!group) return { success: false, message: 'GROUP_NOT_FOUND' };

        await col('value_in_library').deleteMany({ library_id: group.id, video_id: String(videoId) });
        return { success: true };
    }

    // ================================================================
    //  CAPTCHA  (in-memory, unchanged logic)
    // ================================================================

    createCaptcha() {
        const chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789';
        let text = '';
        for (let i = 0; i < 6; i++) {
            text += chars.charAt(Math.floor(Math.random() * chars.length));
        }
        const token = crypto.randomUUID();
        // Vẫn quá nhiều (bị spam trong vòng 2 phút) -> bỏ mã cũ nhất (Map giữ thứ tự thêm vào)
        if (this.store.size >= CAPTCHA_MAX) {
            this.store.delete(this.store.keys().next().value);
        }
        this.store.set(token, {
            text,
            expiresAt: Date.now() + 2 * 60 * 1000,
        });
        return token;
    }

    createCaptchaSVG(token) {
        const width = 200;
        const height = 80;
        const data = this.store.get(token);
        const letters = data.text.split('').map((char, i) => {
            const x = 20 + i * 30 + Math.random() * 5;
            const y = 50 + Math.random() * 10;
            const rotate = (Math.random() - 0.5) * 30;
            const color = `hsl(${Math.random() * 360}, 70%, 40%)`;
            return `<text x="${x}" y="${y}" fill="${color}" font-size="36" transform="rotate(${rotate},${x},${y})">${char}</text>`;
        }).join('');

        const noise = Array.from({ length: 10 }, () => {
            const x1 = Math.random() * width;
            const y1 = Math.random() * height;
            const x2 = Math.random() * width;
            const y2 = Math.random() * height;
            const stroke = `hsl(${Math.random() * 360}, 30%, 70%)`;
            return `<line x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}" stroke="${stroke}" stroke-width="1"/>`;
        }).join('');

        return `
            <svg xmlns="http://www.w3.org/2000/svg" 
                viewBox="0 0 ${width} ${height}" 
                width="100%" height="100%" 
                preserveAspectRatio="xMidYMid meet">
            <rect width="100%" height="100%" fill="#f0f0f0"/>
            ${noise}
            ${letters}
            </svg>
        `;
    }

    verifyCaptcha(captchaToken, userInput) {
        const data = this.store.get(captchaToken);
        if (!data) return false;
        // Mỗi mã chỉ được thử 1 lần (đúng hay sai đều xoá), không thì đoán mãi được
        this.store.delete(captchaToken);

        if (Date.now() > data.expiresAt) return false;

        return String(data.text).toLowerCase() === String(userInput).toLowerCase();
    }
}

module.exports = UserServices;
