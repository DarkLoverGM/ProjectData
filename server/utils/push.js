const { col } = require('../models/connectDB');
const { getFirebaseApp } = require('./firebase');

// Push notification qua Firebase Cloud Messaging (FCM).
// Mỗi trình duyệt bật thông báo có 1 FCM token, lưu ở collection `push_tokens` { token, user_id, updated_at }
// (client đăng ký qua POST /api/user/push-token). Thông báo vẫn lưu DB như cũ, push chỉ là "bắn" thêm
// ra ngoài để người dùng thấy cả khi đã đóng tab. Chưa cấu hình service account -> bỏ qua, không lỗi.

const MULTICAST_LIMIT = 500; // FCM cho tối đa 500 token / lần gửi
// Token đã bị gỡ (huỷ quyền, xoá dữ liệu trình duyệt...) -> xoá khỏi DB
const DEAD_TOKEN_CODES = new Set([
    'messaging/registration-token-not-registered',
    'messaging/invalid-registration-token',
]);

let messaging; // undefined = chưa khởi tạo, null = không có Firebase
function getMessagingClient() {
    if (messaging !== undefined) return messaging;
    const app = getFirebaseApp();
    if (!app) {
        console.warn('[push] Thiếu service account Firebase -> không gửi push notification');
        return (messaging = null);
    }
    const { getMessaging } = require('firebase-admin/messaging');
    return (messaging = getMessaging(app));
}

async function saveToken(userId, token) {
    await col('push_tokens').updateOne(
        { token },
        { $set: { token, user_id: String(userId), updated_at: new Date() } },
        { upsert: true }
    );
}

async function removeToken(token, userId = null) {
    const filter = { token };
    if (userId) filter.user_id = String(userId);
    await col('push_tokens').deleteOne(filter);
}

/**
 * Gửi push tới mọi thiết bị của các user. Không bao giờ throw: push lỗi không được làm hỏng việc chính.
 * Gửi dạng data-only, service worker (public/firebase-messaging-sw.js) tự hiện thông báo
 * và mở `link` khi bấm -> chạy được cả trên http://localhost.
 * @param {Array<string|number>} userIds
 * @param {{ title: string, body?: string, link?: string }} payload
 * @returns {Promise<number>} số thiết bị nhận thành công
 */
async function sendPush(userIds, { title, body = '', link = '/' }) {
    try {
        const client = getMessagingClient();
        if (!client || !userIds?.length) return 0;

        const tokens = await col('push_tokens').distinct('token', { user_id: { $in: userIds.map(String) } });
        let delivered = 0;
        const dead = [];
        for (let i = 0; i < tokens.length; i += MULTICAST_LIMIT) {
            const chunk = tokens.slice(i, i + MULTICAST_LIMIT);
            const res = await client.sendEachForMulticast({
                tokens: chunk,
                data: { title: String(title || ''), body: String(body || ''), link: String(link || '/') },
                webpush: { headers: { Urgency: 'high' } },
            });
            delivered += res.successCount;
            res.responses.forEach((r, idx) => {
                if (!r.success && DEAD_TOKEN_CODES.has(r.error?.code)) dead.push(chunk[idx]);
            });
        }
        if (dead.length) await col('push_tokens').deleteMany({ token: { $in: dead } });
        return delivered;
    } catch (error) {
        console.error('[push] Lỗi gửi push:', error);
        return 0;
    }
}

module.exports = { saveToken, removeToken, sendPush };
