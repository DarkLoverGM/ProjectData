const crypto = require('crypto');
const { col } = require('../models/connectDB');

const MAX_MESSAGE = 1000;
// Người đăng gửi liên tiếp quá số này mà admin chưa trả lời thì phải chờ (chống spam)
const MAX_UNANSWERED = 5;

/**
 * Trao đổi giữa người đăng và admin về 1 video (collection video_messages).
 * - Người đăng gửi từ Studio (controllers/StudioController.js) -> video có `appeal.pending` để admin thấy cần trả lời
 * - Admin trả lời trong màn duyệt video (controllers/AdminController.js) -> người đăng nhận thông báo kèm link về Studio
 * role: 'creator' | 'admin' | 'system' (tin tự động, vd. khi người đăng thay file video)
 */
class VideoMessageServices {
    async list(videoId) {
        return col('video_messages')
            .find({ video_id: String(videoId) }, { projection: { _id: 0 } })
            .sort({ created_at: 1 })
            .toArray();
    }

    /** Số tin của mỗi video. @returns {Map<videoId, number>} */
    async countByVideo(videoIds) {
        if (!videoIds.length) return new Map();
        const rows = await col('video_messages').aggregate([
            { $match: { video_id: { $in: videoIds.map(String) } } },
            { $group: { _id: '$video_id', n: { $sum: 1 } } },
        ]).toArray();
        return new Map(rows.map((r) => [r._id, r.n]));
    }

    /**
     * @param {{ videoId: string, role: 'creator'|'admin'|'system', sender?: {id, username}, content: string }} input
     * @returns {Promise<{ success: boolean, message?: string, item?: object }>}
     */
    async add({ videoId, role, sender, content }) {
        const text = String(content || '').trim();
        if (!text) return { success: false, message: 'Nội dung trống' };
        if (text.length > MAX_MESSAGE) return { success: false, message: `Tối đa ${MAX_MESSAGE} ký tự` };

        if (role === 'creator') {
            const recent = await col('video_messages')
                .find({ video_id: String(videoId), role: { $ne: 'system' } }, { projection: { _id: 0, role: 1 } })
                .sort({ created_at: -1 }).limit(MAX_UNANSWERED).toArray();
            if (recent.length >= MAX_UNANSWERED && recent.every((m) => m.role === 'creator')) {
                return { success: false, message: 'Bạn đã gửi nhiều tin liên tiếp, vui lòng chờ admin phản hồi' };
            }
        }

        const item = {
            id: crypto.randomUUID(),
            video_id: String(videoId),
            role,
            sender_id: sender?.id != null ? String(sender.id) : null,
            sender_name: sender?.username ?? null,
            content: text,
            created_at: new Date(),
        };
        await col('video_messages').insertOne({ ...item });
        return { success: true, item };
    }
}

module.exports = VideoMessageServices;
