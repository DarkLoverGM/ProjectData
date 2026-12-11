const crypto = require('crypto');
const { col, countBy } = require('../models/connectDB');
const TagServices = require('./TagServices');
const tagService = new TagServices();
const VideoMessageServices = require('./VideoMessageServices');
const videoMessages = new VideoMessageServices();
const { ruleLabel } = require('../utils/videoRules');
const { removePublicFile } = require('../utils/videoUpload');
const { storeUpload } = require('../utils/fileStorage');
const { sendPush } = require('../utils/push');
const { slugifyTitle } = require('../utils/slug');

const MAX_TITLE = 100;
const MAX_DESCRIPTION = 5000;

/**
 * Trạng thái hiển thị cho người đăng, gộp từ status + moderation:
 * - public:      đang hiện
 * - blocked:     bị admin chặn, xem moderation để biết lý do
 * - resubmitted: đã sửa/thay video sau khi bị chặn, chờ admin duyệt lại
 * - hidden:      admin ẩn (không qua màn duyệt)
 */
function stateOf(v) {
    if (v.moderation?.state === 'blocked') return 'blocked';
    if (v.moderation?.state === 'resubmitted') return 'resubmitted';
    return Number(v.status) === 1 ? 'public' : 'hidden';
}

// Chỉ đưa cho người đăng những gì họ cần: không lộ id admin
function publicModeration(m) {
    if (!m) return null;
    return {
        state: m.state,
        rules: (m.rules || []).map((id) => ({ id, label: ruleLabel(id) })),
        note: m.note || '',
        at_time: m.at_time ?? null,
        at: m.at || null,
    };
}

/** Trang Studio: người đăng quản lý video của chính mình (kể cả video đang ẩn / bị chặn) */
class StudioServices {
    async _ownVideo(userId, videoId) {
        return col('videos').findOne({ id: String(videoId), user_id: String(userId) }, { projection: { _id: 0 } });
    }

    /** Danh sách video của tôi + số liệu tổng */
    async listVideos(userId) {
        const rows = await col('videos')
            .find({ user_id: String(userId) }, {
                projection: {
                    _id: 0, id: 1, title: 1, slug: 1, thumbnail: 1, view: 1, status: 1, uploadAt: 1,
                    video_group: 1, moderation: 1, appeal: 1, media_updated_at: 1,
                },
            })
            .sort({ uploadAt: -1 })
            .toArray();
        const ids = rows.map((v) => v.id);
        const [likes, comments, messages] = await Promise.all([
            countBy('action_video', 'video_id', ids, { action: 'like' }),
            countBy('comments', 'video_id', ids),
            videoMessages.countByVideo(ids),
        ]);

        const items = rows.map((v) => ({
            id: v.id,
            title: v.title || '',
            slug: v.slug || '',
            thumbnail: v.thumbnail || '',
            video_group: v.video_group || 'main',
            uploadAt: v.uploadAt || null,
            media_updated_at: v.media_updated_at || null,
            state: stateOf(v),
            moderation: publicModeration(v.moderation),
            appealPending: !!v.appeal?.pending,
            messages: messages.get(v.id) || 0,
            stats: { view: v.view || 0, likes: likes.get(v.id) || 0, comments: comments.get(v.id) || 0 },
        }));

        const sum = (key) => items.reduce((n, v) => n + v.stats[key], 0);
        return {
            items,
            summary: {
                videos: items.length,
                views: sum('view'),
                likes: sum('likes'),
                comments: sum('comments'),
                blocked: items.filter((v) => v.state === 'blocked').length,
            },
        };
    }

    /** Chi tiết 1 video để sửa + lịch sử trao đổi với admin */
    async getVideo(userId, videoId) {
        const v = await this._ownVideo(userId, videoId);
        if (!v) return null;
        const [tags, messages, likes, comments] = await Promise.all([
            tagService.getTagsByVideoIds([v.id]).then((map) => map[v.id] || []),
            videoMessages.list(v.id),
            col('action_video').countDocuments({ video_id: v.id, action: 'like' }),
            col('comments').countDocuments({ video_id: v.id }),
        ]);
        return {
            id: v.id,
            title: v.title || '',
            slug: v.slug || '',
            description: v.description || '',
            src: v.src || '',
            thumbnail: v.thumbnail || '',
            video_group: v.video_group || 'main',
            uploadAt: v.uploadAt || null,
            media_updated_at: v.media_updated_at || null,
            state: stateOf(v),
            moderation: publicModeration(v.moderation),
            appealPending: !!v.appeal?.pending,
            tags: tags.map((t) => t.name),
            stats: { view: v.view || 0, likes, comments },
            // Admin trả lời ẩn danh dưới tên "Quản trị viên"
            messages: messages.map(({ sender_id, sender_name, ...m }) => ({
                ...m,
                sender_name: m.role === 'creator' ? sender_name : null,
            })),
        };
    }

    /**
     * Sửa tiêu đề / mô tả / tag / thumbnail. Không đổi id nên lượt xem, like, bình luận giữ nguyên.
     * @param {{ title?, description?, tags? }} input
     * @param {object} [thumbFile] - file multer field `thumb`
     */
    async updateDetails(userId, videoId, { title, description, tags } = {}, thumbFile) {
        const v = await this._ownVideo(userId, videoId);
        if (!v) return { success: false, status: 404, message: 'Không tìm thấy video' };

        const set = {};
        if (title !== undefined) {
            const t = String(title).trim();
            if (!t) return { success: false, message: 'Tiêu đề không được để trống' };
            if (t.length > MAX_TITLE) return { success: false, message: `Tiêu đề tối đa ${MAX_TITLE} ký tự` };
            const slug = slugifyTitle(t);
            if (slug !== v.slug) {
                const taken = await col('videos').findOne({ slug, id: { $ne: v.id } }, { projection: { _id: 1 } });
                if (taken) return { success: false, message: 'Tiêu đề video đã tồn tại' };
            }
            set.title = t;
            set.slug = slug;
        }
        if (description !== undefined) {
            set.description = String(description).trim().slice(0, MAX_DESCRIPTION) || 'No description';
        }
        // Đã qua mọi bước kiểm tra mới lưu (có thể là đẩy lên Firebase)
        if (thumbFile) set.thumbnail = await storeUpload(thumbFile, 'thumb');

        if (Object.keys(set).length) await col('videos').updateOne({ id: v.id }, { $set: set });
        // tags gửi lên dạng chuỗi JSON (FormData), TagServices tự chuẩn hoá và bỏ trùng
        if (tags !== undefined) await tagService.setVideoTags(v.id, tags);
        if (set.thumbnail && v.thumbnail !== set.thumbnail) removePublicFile(v.thumbnail);

        return { success: true, video: await this.getVideo(userId, v.id) };
    }

    /**
     * Thay file video (và thumbnail nếu có) nhưng giữ nguyên id -> lượt xem, like, bình luận, thư viện vẫn còn.
     * Nội dung mới phải được duyệt lại:
     * - video đang bị chặn -> 'resubmitted', vẫn ẩn tới khi admin duyệt
     * - video khác -> vẫn hiện, quay lại hàng đợi "Chờ duyệt"
     * Mốc OP/ED (speciallist) theo file cũ nên bị xoá; phụ đề giữ lại, người đăng tự chỉnh nếu lệch.
     */
    async replaceMedia(userId, videoId, files, user) {
        const v = await this._ownVideo(userId, videoId);
        if (!v) return { success: false, status: 404, message: 'Không tìm thấy video' };
        const videoFile = files?.video?.[0];
        if (!videoFile) return { success: false, message: 'Chưa chọn file video mới' };
        const thumbFile = files?.thumb?.[0];

        const now = new Date();
        const set = { src: await storeUpload(videoFile, 'video'), media_updated_at: now };
        if (thumbFile) {
            try {
                set.thumbnail = await storeUpload(thumbFile, 'thumb');
            } catch (err) {
                removePublicFile(set.src);
                throw err;
            }
        }
        const update = { $set: set, $unset: { speciallist: '' } };

        const wasBlocked = v.moderation?.state === 'blocked' || v.moderation?.state === 'resubmitted';
        if (wasBlocked) {
            // Giữ rule/ghi chú cũ để admin biết lần trước sai ở đâu
            set['moderation.state'] = 'resubmitted';
            set.appeal = { pending: true, at: now };
        } else {
            update.$unset.moderation = '';
        }
        await col('videos').updateOne({ id: v.id }, update);

        removePublicFile(v.src);
        if (thumbFile && v.thumbnail !== set.thumbnail) removePublicFile(v.thumbnail);

        await videoMessages.add({
            videoId: v.id,
            role: 'system',
            sender: user,
            content: wasBlocked
                ? 'Người đăng đã thay file video mới và gửi yêu cầu duyệt lại.'
                : 'Người đăng đã thay file video mới.',
        });
        return { success: true, video: await this.getVideo(userId, v.id) };
    }

    /**
     * Người đăng nhắn cho admin. resubmit = true: video đang bị chặn được đánh dấu "chờ duyệt lại"
     * (dùng sau khi đã sửa tiêu đề/thumbnail mà không cần thay file).
     */
    async sendMessage(user, videoId, { content, resubmit } = {}) {
        const v = await this._ownVideo(user.id, videoId);
        if (!v) return { success: false, status: 404, message: 'Không tìm thấy video' };

        const result = await videoMessages.add({ videoId: v.id, role: 'creator', sender: user, content });
        if (!result.success) return result;

        const set = { appeal: { pending: true, at: new Date() } };
        if (resubmit && v.moderation?.state === 'blocked') set['moderation.state'] = 'resubmitted';
        await col('videos').updateOne({ id: v.id }, { $set: set });
        return { success: true, item: result.item };
    }

    /** Thông báo cho người đăng, bấm vào sẽ mở đúng video trong Studio */
    static async notifyCreator(userId, videoId, title, content) {
        if (!userId) return;
        const link = `/studio?video=${encodeURIComponent(videoId)}&tab=messages`;
        await col('notifications').insertOne({
            id: crypto.randomUUID(),
            title,
            content,
            link,
            user_id: String(userId),
            is_read: 0,
            created_at: new Date(),
        });
        sendPush([userId], { title, body: content, link });
    }
}

module.exports = StudioServices;
