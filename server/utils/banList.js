const { col } = require('../models/connectDB');

/*
 * Danh sách tài khoản đang bị khoá, giữ trong RAM để verifyToken kiểm tra mỗi request
 * mà không phải query DB. Nguồn gốc vẫn là users.banned_until trong DB:
 * - load() khi khởi động server
 * - set()/clear() khi admin khoá/mở khoá (services/AdminServices.js)
 * Nhờ vậy access token còn hạn của người bị khoá cũng bị chặn ngay, không phải đợi hết 15 phút.
 */
const banned = new Map(); // userId -> thời điểm hết khoá (ms)

// Khoá vĩnh viễn = banned_until rất xa, để mọi query chỉ cần so sánh ngày
const PERMANENT = new Date('9999-12-31T00:00:00Z');

async function load() {
    const rows = await col('users')
        .find({ banned_until: { $gt: new Date() } }, { projection: { _id: 0, id: 1, banned_until: 1 } })
        .toArray();
    banned.clear();
    rows.forEach((u) => banned.set(u.id, new Date(u.banned_until).getTime()));
    return banned.size;
}

function set(userId, until) {
    banned.set(String(userId), new Date(until).getTime());
}

function clear(userId) {
    banned.delete(String(userId));
}

function isBanned(userId) {
    const until = banned.get(String(userId));
    if (until == null) return false;
    if (until > Date.now()) return true;
    banned.delete(String(userId)); // hết hạn khoá thì tự gỡ
    return false;
}

/** Thông tin khoá của 1 user doc (có banned_until, ban_reason), null nếu không bị khoá */
function activeBan(user) {
    if (!user?.banned_until || new Date(user.banned_until) <= new Date()) return null;
    const until = new Date(user.banned_until);
    return { until, permanent: until >= PERMANENT, reason: user.ban_reason || '' };
}

/** "Tài khoản bị khoá đến 20/10/2026 ... Lý do: spam" */
function banMessage(ban) {
    const when = ban.permanent ? 'vĩnh viễn' : `đến ${ban.until.toLocaleString('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh' })}`;
    return `Tài khoản đã bị khoá ${when}${ban.reason ? `. Lý do: ${ban.reason}` : ''}`;
}

module.exports = { PERMANENT, load, set, clear, isBanned, activeBan, banMessage };
