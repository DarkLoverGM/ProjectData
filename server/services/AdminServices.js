const crypto = require('crypto');
const { col, escapeRegex, countBy, mapById } = require('../models/connectDB');
const banList = require('../utils/banList');
const { removeStored } = require('../utils/fileStorage');
const { sendPush } = require('../utils/push');
const { VIDEO_RULES, RULE_IDS, ruleLabel } = require('../utils/videoRules');
const VideoMessageServices = require('./VideoMessageServices');
const videoMessages = new VideoMessageServices();
const StudioServices = require('./StudioServices');

// page/limit từ query string -> số hợp lệ
function paging(page, limit) {
    const size = Math.min(Math.max(parseInt(limit, 10) || 20, 1), 100);
    const current = Math.max(parseInt(page, 10) || 1, 1);
    return { size, current, offset: (current - 1) * size };
}

// Thay cho LIKE '%search%' (MySQL không phân biệt hoa thường -> regex cờ 'i')
const contains = (search) => ({ $regex: escapeRegex(search), $options: 'i' });

const ROLES = ['user', 'admin'];
const USER_REPORT_STATUSES = ['pending', 'resolved', 'dismissed'];
const TZ = 'Asia/Ho_Chi_Minh';
const MAX_BAN_DAYS = 3650;

// Ngày (theo giờ VN) dạng 'YYYY-MM-DD' của n ngày trước tới hôm nay, cũ nhất trước
function lastDays(n) {
    const fmt = new Intl.DateTimeFormat('en-CA', { timeZone: TZ });
    return Array.from({ length: n }, (_, i) => fmt.format(new Date(Date.now() - (n - 1 - i) * 86400000)));
}

class AdminServices {

    // ==================== DASHBOARD ====================

    async getStats() {
        const [usersTotal, admins, videosTotal, visible, viewsAgg, commentsTotal, reportsTotal, pending, tagsTotal,
            banned, userReportsPending, appeals] =
            await Promise.all([
                col('users').countDocuments(),
                col('users').countDocuments({ role: 'admin' }),
                col('videos').countDocuments(),
                col('videos').countDocuments({ status: 1 }),
                col('videos').aggregate([{ $group: { _id: null, views: { $sum: '$view' } } }]).toArray(),
                col('comments').countDocuments(),
                col('report_comment').countDocuments(),
                col('report_comment').countDocuments({ status: 0 }),
                col('tags').countDocuments(),
                col('users').countDocuments({ banned_until: { $gt: new Date() } }),
                col('reports').countDocuments({ status: 'pending' }),
                col('videos').countDocuments({ 'appeal.pending': true }),
            ]);

        const recent = await col('videos')
            .find({}, { projection: { _id: 0, id: 1, title: 1, slug: 1, view: 1, status: 1, uploadAt: 1, user_id: 1 } })
            .sort({ uploadAt: -1 })
            .limit(5)
            .toArray();
        const users = await mapById('users', recent.map((v) => v.user_id), { username: 1 });
        const recentVideos = recent.map(({ user_id, ...v }) => ({ ...v, username: users.get(user_id)?.username ?? null }));

        return {
            users: { total: usersTotal, admins, banned },
            videos: { total: videosTotal, visible, views: Number(viewsAgg[0]?.views) || 0 },
            comments: { total: commentsTotal },
            reports: { total: reportsTotal, pending, usersPending: userReportsPending, appeals },
            tags: { total: tagsTotal },
            recentVideos,
        };
    }

    // ==================== USERS ====================

    async listUsers({ search = '', state, page, limit }) {
        const { size, current, offset } = paging(page, limit);
        const filter = search
            ? { $or: [{ username: contains(search) }, { email: contains(search) }, { id: String(search) }] }
            : {};
        if (state === 'banned') filter.banned_until = { $gt: new Date() };
        if (state === 'admin') filter.role = 'admin';

        const [rows, total] = await Promise.all([
            col('users')
                .find(filter, { projection: { _id: 0, id: 1, username: 1, email: 1, avatar: 1, role: 1, banned_until: 1, ban_reason: 1 } })
                .sort({ username: 1 })
                .skip(offset)
                .limit(size)
                .toArray(),
            col('users').countDocuments(filter),
        ]);

        const ids = rows.map((u) => u.id);
        const [videos, followers, reports] = await Promise.all([
            countBy('videos', 'user_id', ids),
            countBy('followers', 'following_id', ids),
            countBy('reports', 'reported_user', ids, { status: 'pending' }),
        ]);
        const items = rows.map(({ banned_until, ban_reason, ...u }) => ({
            ...u,
            ban: banList.activeBan({ banned_until, ban_reason }),
            videos: videos.get(u.id) || 0,
            followers: followers.get(u.id) || 0,
            pendingReports: reports.get(u.id) || 0,
        }));

        return { items, total, page: current, limit: size };
    }

    async setUserRole(userId, role) {
        if (!ROLES.includes(role)) return { success: false, message: 'Role không hợp lệ' };
        const result = await col('users').updateOne({ id: String(userId) }, { $set: { role } });
        if (result.matchedCount === 0) return { success: false, message: 'Không tìm thấy user' };
        return { success: true };
    }

    // ==================== VIDEOS ====================

    async listVideos({ search = '', status, moderation, page, limit }) {
        const { size, current, offset } = paging(page, limit);
        const filter = {};
        if (search) {
            // Thay cho LEFT JOIN USERS ... WHERE USERS.username LIKE ?: tìm user trước rồi lọc theo user_id
            const matchedUsers = await col('users')
                .find({ username: contains(search) }, { projection: { _id: 0, id: 1 } })
                .toArray();
            filter.$or = [
                { title: contains(search) },
                { user_id: { $in: matchedUsers.map((u) => u.id) } },
                { id: String(search) },
            ];
        }
        if (status === '0' || status === '1') {
            filter.status = Number(status);
        }
        // Hàng đợi duyệt: video chưa ai duyệt hoặc người đăng đã sửa sau khi bị chặn ($nin khớp cả khi không có field)
        if (moderation === 'pending') filter['moderation.state'] = { $nin: ['approved', 'blocked'] };
        else if (moderation === 'approved' || moderation === 'blocked' || moderation === 'resubmitted') filter['moderation.state'] = moderation;
        // Người đăng nhắn từ Studio, chưa có admin trả lời
        else if (moderation === 'appeal') filter['appeal.pending'] = true;

        const [rows, total] = await Promise.all([
            col('videos')
                .find(filter, {
                    projection: {
                        _id: 0, id: 1, title: 1, slug: 1, thumbnail: 1, view: 1, status: 1,
                        uploadAt: 1, video_group: 1, user_id: 1, 'moderation.state': 1, 'moderation.rules': 1, 'appeal.pending': 1,
                    },
                })
                .sort({ uploadAt: -1 })
                .skip(offset)
                .limit(size)
                .toArray(),
            col('videos').countDocuments(filter),
        ]);

        const [users, comments] = await Promise.all([
            mapById('users', rows.map((v) => v.user_id), { username: 1 }),
            countBy('comments', 'video_id', rows.map((v) => v.id)),
        ]);
        const items = rows.map((v) => ({
            ...v,
            username: users.get(v.user_id)?.username ?? null,
            comments: comments.get(v.id) || 0,
        }));

        return { items, total, page: current, limit: size };
    }

    // status: 1 = hiển thị, 0 = ẩn (các query phía client đều lọc status = 1)
    async setVideoStatus(videoId, status) {
        if (status !== 0 && status !== 1) return { success: false, message: 'Status phải là 0 hoặc 1' };
        const result = await col('videos').updateOne({ id: String(videoId) }, { $set: { status } });
        if (result.matchedCount === 0) return { success: false, message: 'Không tìm thấy video' };
        if (status === 1) await this._clearBlocked({ id: String(videoId) });
        return { success: true };
    }

    // Hiện lại video đã bị chặn bằng nút Ẩn/Hiện nhanh -> bỏ nhãn "Đã chặn" để quay lại hàng đợi duyệt
    _clearBlocked(filter) {
        return col('videos').updateMany(
            { ...filter, 'moderation.state': { $in: ['blocked', 'resubmitted'] } },
            { $unset: { moderation: '', appeal: '' } }
        );
    }

    // ==================== COMMENT REPORTS ====================

    async listCommentReports({ status, page, limit }) {
        const { size, current, offset } = paging(page, limit);
        const filter = status === '0' || status === '1' ? { status: Number(status) } : {};

        const [rows, total] = await Promise.all([
            col('report_comment')
                .find(filter, {
                    projection: {
                        _id: 0, id: 1, reason: 1, detail: 1, created_at: 1, status: 1,
                        comment_id: 1, video_id: 1, user_id: 1,
                    },
                })
                .sort({ created_at: -1 })
                .skip(offset)
                .limit(size)
                .toArray(),
            col('report_comment').countDocuments(filter),
        ]);

        // Thay cho 4 LEFT JOIN: COMMENT, USERS (author), USERS (reporter), VIDEO
        const comments = await mapById('comments', rows.map((r) => r.comment_id), { content: 1, user_id: 1 });
        const [users, videos] = await Promise.all([
            mapById('users', [...rows.map((r) => r.user_id), ...[...comments.values()].map((c) => c.user_id)], { username: 1 }),
            mapById('videos', rows.map((r) => r.video_id), { title: 1 }),
        ]);
        const items = rows.map(({ user_id, ...r }) => {
            const comment = comments.get(r.comment_id);
            return {
                ...r,
                comment_content: comment?.content ?? null,
                comment_author: users.get(comment?.user_id)?.username ?? null,
                reporter: users.get(user_id)?.username ?? null,
                video_title: videos.get(r.video_id)?.title ?? null,
            };
        });

        return { items, total, page: current, limit: size };
    }

    // status: 0 = chờ xử lý, 1 = đã xử lý
    async setCommentReportStatus(reportId, status) {
        if (status !== 0 && status !== 1) return { success: false, message: 'Status phải là 0 hoặc 1' };
        const result = await col('report_comment').updateOne({ id: String(reportId) }, { $set: { status } });
        if (result.matchedCount === 0) return { success: false, message: 'Không tìm thấy báo cáo' };
        return { success: true };
    }

    // Xoá bình luận + các reply + like/dislike của chúng, rồi đóng các báo cáo liên quan.
    // MongoDB không có FK ON DELETE CASCADE như MySQL nên phải tự xoá phần liên quan.
    async deleteComment(commentId) {
        const comment = await col('comments').findOne({ id: String(commentId) }, { projection: { _id: 0, id: 1, video_id: 1 } });
        if (!comment) return { success: false, message: 'Không tìm thấy bình luận' };

        await this._deleteCommentTrees([comment.id]);
        return { success: true, videoId: comment.video_id };
    }

    // Xoá các bình luận gốc + toàn bộ reply bên dưới (cây hiện chỉ 2 tầng nhưng cứ duyệt hết cho chắc)
    // @returns {number} số bình luận đã xoá
    async _deleteCommentTrees(rootIds) {
        const ids = new Set(rootIds);
        let frontier = [...ids];
        while (frontier.length) {
            const children = await col('comments').distinct('id', { parent_id: { $in: frontier } });
            frontier = children.filter((id) => !ids.has(id));
            frontier.forEach((id) => ids.add(id));
        }

        const all = [...ids];
        const { deletedCount } = await col('comments').deleteMany({ id: { $in: all } });
        await col('action_comment').deleteMany({ comment_id: { $in: all } });
        await col('report_comment').updateMany({ comment_id: { $in: all } }, { $set: { status: 1 } });
        return deletedCount;
    }

    // ==================== VIDEO REVIEW ====================

    getVideoRules() {
        return VIDEO_RULES;
    }

    /** Video kèm thông tin để admin duyệt (kể cả video đang ẩn, trang xem thường không trả về) */
    async getVideoForReview(videoId) {
        const v = await col('videos').findOne({ id: String(videoId) }, { projection: { _id: 0 } });
        if (!v) return null;

        const [uploader, likes, dislikes, comments, otherVideos, blockedVideos, tagLinks] = await Promise.all([
            col('users').findOne({ id: v.user_id }, { projection: { _id: 0, id: 1, username: 1, avatar: 1, banned_until: 1, ban_reason: 1 } }),
            col('action_video').countDocuments({ video_id: v.id, action: 'like' }),
            col('action_video').countDocuments({ video_id: v.id, action: 'dislike' }),
            col('comments').countDocuments({ video_id: v.id }),
            col('videos').countDocuments({ user_id: v.user_id }),
            // Người đăng từng bị chặn bao nhiêu video -> dấu hiệu tái phạm
            col('videos').countDocuments({ user_id: v.user_id, 'moderation.state': 'blocked' }),
            col('video_tags').find({ video_id: v.id }, { projection: { _id: 0, tag_id: 1 } }).toArray(),
        ]);
        const [tags, history, messages] = await Promise.all([
            mapById('tags', tagLinks.map((t) => t.tag_id), { name: 1 }),
            col('admin_audit').find({ target_type: 'video', target_id: v.id }, { projection: { _id: 0 } })
                .sort({ created_at: -1 }).limit(10).toArray(),
            videoMessages.list(v.id),
        ]);

        return {
            id: v.id,
            title: v.title || '',
            slug: v.slug || '',
            description: v.description || '',
            src: v.src || '',
            thumbnail: v.thumbnail || '',
            video_group: v.video_group || 'main',
            speciallist: v.speciallist || null,
            status: v.status,
            uploadAt: v.uploadAt || null,
            moderation: v.moderation || null,
            appeal: v.appeal || null,
            media_updated_at: v.media_updated_at || null,
            messages,
            tags: [...tags.values()].map((t) => t.name),
            stats: { view: v.view || 0, likes, dislikes, comments },
            uploader: uploader && {
                id: uploader.id,
                username: uploader.username,
                avatar: uploader.avatar,
                ban: banList.activeBan(uploader),
                videos: otherVideos,
                blockedVideos,
            },
            history,
        };
    }

    /**
     * Quyết định sau khi xem video.
     * - block:   ẩn video (status 0), lưu rule vi phạm + mốc thời gian, báo cho người đăng
     * - approve: hiện video (status 1), đánh dấu đã duyệt để không vào hàng đợi nữa
     * @param {{ decision: 'block'|'approve', rules?: string[], note?: string, atTime?: number }} input
     */
    async moderateVideo(videoId, { decision, rules = [], note = '', atTime } = {}, admin) {
        if (decision !== 'block' && decision !== 'approve') return { success: false, message: 'Quyết định không hợp lệ' };
        const video = await col('videos').findOne({ id: String(videoId) }, { projection: { _id: 0, id: 1, title: 1, user_id: 1, moderation: 1 } });
        if (!video) return { success: false, message: 'Không tìm thấy video' };
        const prev = video.moderation;

        const picked = Array.isArray(rules) ? [...new Set(rules.filter((r) => RULE_IDS.has(r)))] : [];
        const text = String(note || '').trim().slice(0, 1000);
        if (decision === 'block' && !picked.length) return { success: false, message: 'Chọn ít nhất 1 tiêu chuẩn bị vi phạm' };
        if (decision === 'block' && picked.includes('other') && !text) return { success: false, message: 'Chọn "Khác" thì cần ghi chú lý do' };
        const t = Number(atTime);

        const moderation = {
            state: decision === 'block' ? 'blocked' : 'approved',
            rules: decision === 'block' ? picked : [],
            note: text,
            at_time: decision === 'block' && Number.isFinite(t) && t >= 0 ? Math.floor(t) : null,
            by: admin?.id ?? null,
            by_name: admin?.username ?? null,
            at: new Date(),
        };
        await col('videos').updateOne(
            { id: video.id },
            // Đã ra quyết định = đã phản hồi người đăng
            { $set: { status: decision === 'block' ? 0 : 1, moderation }, $unset: { appeal: '' } }
        );

        const labels = picked.map(ruleLabel).join(', ');
        const wasBlocked = prev?.state === 'blocked' || prev?.state === 'resubmitted';
        if (decision === 'block') {
            await StudioServices.notifyCreator(video.user_id, video.id, 'Video của bạn đã bị chặn',
                `Video "${video.title}" vi phạm tiêu chuẩn cộng đồng: ${labels}.${text ? ` Ghi chú: ${text}` : ''} Bấm để xem chi tiết, sửa video hoặc phản hồi admin.`);
        } else if (wasBlocked) {
            await StudioServices.notifyCreator(video.user_id, video.id, 'Video của bạn đã được hiện lại',
                `Video "${video.title}" đã được duyệt lại và hiển thị công khai.${text ? ` Ghi chú: ${text}` : ''}`);
        }
        // Ghi vào luồng trao đổi để người đăng thấy mốc quyết định ngay trong Studio
        if (decision === 'block' || wasBlocked) {
            await videoMessages.add({
                videoId: video.id,
                role: 'system',
                sender: admin,
                content: decision === 'block'
                    ? `Video bị chặn: ${labels}.${text ? ` Ghi chú: ${text}` : ''}`
                    : `Video đã được duyệt và hiện lại.${text ? ` Ghi chú: ${text}` : ''}`,
            });
        }
        return { success: true, title: video.title, moderation };
    }

    /** Admin trả lời người đăng trong màn duyệt video -> hết "cần phản hồi", người đăng nhận thông báo */
    async replyVideoMessage(videoId, content, admin) {
        const video = await col('videos').findOne({ id: String(videoId) }, { projection: { _id: 0, id: 1, title: 1, user_id: 1 } });
        if (!video) return { success: false, message: 'Không tìm thấy video' };
        const result = await videoMessages.add({ videoId: video.id, role: 'admin', sender: admin, content });
        if (!result.success) return result;
        await col('videos').updateOne({ id: video.id }, { $unset: { appeal: '' } });
        const preview = result.item.content.length > 160 ? `${result.item.content.slice(0, 160)}…` : result.item.content;
        await StudioServices.notifyCreator(video.user_id, video.id, 'Admin đã phản hồi về video của bạn', `"${video.title}": ${preview}`);
        return { success: true, title: video.title, item: result.item };
    }

    // ==================== BULK VIDEO ====================

    async setVideosStatus(ids, status) {
        if (status !== 0 && status !== 1) return { success: false, message: 'Status phải là 0 hoặc 1' };
        if (!Array.isArray(ids) || !ids.length) return { success: false, message: 'Chưa chọn video nào' };
        if (ids.length > 200) return { success: false, message: 'Tối đa 200 video mỗi lần' };
        const result = await col('videos').updateMany({ id: { $in: ids.map(String) } }, { $set: { status } });
        if (status === 1) await this._clearBlocked({ id: { $in: ids.map(String) } });
        return { success: true, modified: result.modifiedCount };
    }

    // ==================== BAN ====================

    /**
     * Khoá tài khoản. days = 0 -> vĩnh viễn. Có hiệu lực ngay nhờ banList (verifyToken kiểm tra).
     * Các báo cáo đang chờ về user này được coi như đã xử lý.
     */
    async banUser(userId, { days, reason } = {}) {
        const user = await col('users').findOne({ id: String(userId) }, { projection: { _id: 0, id: 1, role: 1, username: 1 } });
        if (!user) return { success: false, message: 'Không tìm thấy user' };
        if (user.role === 'admin') return { success: false, message: 'Không thể khoá admin, hãy bỏ quyền admin trước' };

        const n = Number(days);
        if (!Number.isFinite(n) || n < 0 || n > MAX_BAN_DAYS) {
            return { success: false, message: `Số ngày phải từ 0 (vĩnh viễn) đến ${MAX_BAN_DAYS}` };
        }
        const until = n === 0 ? banList.PERMANENT : new Date(Date.now() + n * 86400000);
        const text = String(reason || '').trim().slice(0, 500);

        await col('users').updateOne({ id: user.id }, { $set: { banned_until: until, ban_reason: text } });
        banList.set(user.id, until);
        const { modifiedCount: resolvedReports } = await col('reports').updateMany(
            { reported_user: user.id, status: 'pending' },
            { $set: { status: 'resolved', resolved_at: new Date() } }
        );
        return { success: true, username: user.username, until, permanent: n === 0, resolvedReports };
    }

    async unbanUser(userId) {
        const result = await col('users').updateOne(
            { id: String(userId) },
            { $unset: { banned_until: '', ban_reason: '' } }
        );
        if (result.matchedCount === 0) return { success: false, message: 'Không tìm thấy user' };
        banList.clear(userId);
        return { success: true };
    }

    // ==================== USER DETAIL / PURGE ====================

    async getUserDetail(userId) {
        const id = String(userId);
        const user = await col('users').findOne({ id }, {
            projection: {
                _id: 0, id: 1, username: 1, email: 1, avatar: 1, role: 1,
                created_at: 1, google_id: 1, banned_until: 1, ban_reason: 1, password: 1,
            },
        });
        if (!user) return null;

        const [videos, visibleVideos, viewsAgg, comments, followers, following,
            reportsPending, reportsTotal, commentReports, recentComments, history] = await Promise.all([
            col('videos').countDocuments({ user_id: id }),
            col('videos').countDocuments({ user_id: id, status: 1 }),
            col('videos').aggregate([{ $match: { user_id: id } }, { $group: { _id: null, v: { $sum: '$view' } } }]).toArray(),
            col('comments').countDocuments({ user_id: id }),
            col('followers').countDocuments({ following_id: id }),
            col('followers').countDocuments({ follower_id: id }),
            col('reports').countDocuments({ reported_user: id, status: 'pending' }),
            col('reports').countDocuments({ reported_user: id }),
            // Bình luận của user này từng bị báo cáo bao nhiêu lần
            col('comments').distinct('id', { user_id: id })
                .then((ids) => (ids.length ? col('report_comment').countDocuments({ comment_id: { $in: ids } }) : 0)),
            col('comments')
                .find({ user_id: id }, { projection: { _id: 0, id: 1, content: 1, created_at: 1, video_id: 1 } })
                .sort({ created_at: -1 }).limit(8).toArray(),
            col('admin_audit')
                .find({ target_id: id }, { projection: { _id: 0 } })
                .sort({ created_at: -1 }).limit(10).toArray(),
        ]);
        const videoTitles = await mapById('videos', recentComments.map((c) => c.video_id), { title: 1 });

        const { password, google_id, banned_until, ban_reason, ...profile } = user;
        return {
            ...profile,
            loginMethods: [password && 'password', google_id && 'google'].filter(Boolean),
            ban: banList.activeBan({ banned_until, ban_reason }),
            counts: {
                videos, visibleVideos, views: Number(viewsAgg[0]?.v) || 0, comments, followers, following,
                reportsPending, reportsTotal, commentReports,
            },
            recentComments: recentComments.map((c) => ({ ...c, video_title: videoTitles.get(c.video_id)?.title ?? null })),
            history,
        };
    }

    /** Xoá toàn bộ bình luận của 1 user (dọn spam). @returns videoIds để báo realtime */
    async purgeUserComments(userId) {
        const roots = await col('comments')
            .find({ user_id: String(userId) }, { projection: { _id: 0, id: 1, video_id: 1 } })
            .toArray();
        if (!roots.length) return { success: true, deleted: 0, removed: [] };
        const deleted = await this._deleteCommentTrees(roots.map((c) => c.id));
        return { success: true, deleted, removed: roots };
    }

    async setUserVideosStatus(userId, status) {
        if (status !== 0 && status !== 1) return { success: false, message: 'Status phải là 0 hoặc 1' };
        const result = await col('videos').updateMany({ user_id: String(userId) }, { $set: { status } });
        if (status === 1) await this._clearBlocked({ user_id: String(userId) });
        return { success: true, modified: result.modifiedCount };
    }

    // ==================== XOÁ USER ====================
    // MongoDB không có ON DELETE CASCADE như MySQL: xoá document trong users thì video, bình luận,
    // follow... trỏ tới user_id đó vẫn nằm nguyên. Phải xoá qua đây (hoặc chạy mongo/cleanup-orphans.js).

    /** Xoá hẳn 1 tài khoản + toàn bộ dữ liệu của nó. Lịch sử trong admin_audit được giữ lại. */
    async deleteUser(userId) {
        const id = String(userId);
        const user = await col('users').findOne({ id }, {
            projection: { _id: 0, id: 1, username: 1, email: 1, role: 1, avatar: 1, banner: 1 },
        });
        if (!user) return { success: false, message: 'Không tìm thấy user' };
        if (user.role === 'admin') return { success: false, message: 'Không thể xoá admin, hãy bỏ quyền admin trước' };

        const purged = await this.purgeUserData(id);
        await col('users').deleteOne({ id });
        if (user.email) await col('email_verification').deleteMany({ email: user.email });
        banList.clear(id);
        await Promise.all([removeStored(user.avatar), removeStored(user.banner)]);
        return { success: true, username: user.username, ...purged };
    }

    /**
     * Xoá mọi dữ liệu trỏ tới userId, không đụng tới document trong users
     * (nên dùng được cho cả user đã bị xoá tay khỏi DB).
     * @returns removedComments: bình luận gốc đã xoá, để báo realtime
     */
    async purgeUserData(userId) {
        const id = String(userId);
        const videos = await this.deleteVideos(await col('videos').distinct('id', { user_id: id }));
        const { deleted: comments, removed } = await this.purgeUserComments(id);
        const libraryIds = await col('library').distinct('id', { user_id: id });
        await Promise.all([
            col('action_video').deleteMany({ user_id: id }),
            col('action_comment').deleteMany({ user_id: id }),
            col('followers').deleteMany({ $or: [{ follower_id: id }, { following_id: id }] }),
            col('blocked_users').deleteMany({ $or: [{ user_id: id }, { blocked_id: id }] }),
            col('value_in_library').deleteMany({ library_id: { $in: libraryIds } }),
            col('library').deleteMany({ user_id: id }),
            col('notifications').deleteMany({ user_id: id }),
            col('reports').deleteMany({ $or: [{ reporter: id }, { reported_user: id }] }),
            col('report_comment').deleteMany({ user_id: id }),
            col('user_resetpass').deleteMany({ user_id: id }),
        ]);
        return { videos, comments, removedComments: removed };
    }

    /** Xoá hẳn các video + bình luận, like, tag, phụ đề, tin nhắn, chỗ lưu trong thư viện và file. */
    async deleteVideos(videoIds) {
        const ids = videoIds.map(String);
        if (!ids.length) return 0;
        const files = await col('videos')
            .find({ id: { $in: ids } }, { projection: { _id: 0, src: 1, thumbnail: 1 } })
            .toArray();

        await this._deleteCommentTrees(await col('comments').distinct('id', { video_id: { $in: ids } }));
        await Promise.all([
            col('action_video').deleteMany({ video_id: { $in: ids } }),
            col('video_tags').deleteMany({ video_id: { $in: ids } }),
            col('subtitles').deleteMany({ video_id: { $in: ids } }),
            col('video_messages').deleteMany({ video_id: { $in: ids } }),
            col('value_in_library').deleteMany({ video_id: { $in: ids } }),
            col('report_comment').deleteMany({ video_id: { $in: ids } }),
        ]);
        const { deletedCount } = await col('videos').deleteMany({ id: { $in: ids } });
        await Promise.all(files.flatMap((v) => [removeStored(v.src), removeStored(v.thumbnail)]));
        return deletedCount;
    }

    // ==================== USER REPORTS ====================

    // Báo cáo người dùng (collection reports, gửi từ UserServices.reportUser). status: pending | resolved | dismissed
    async listUserReports({ status = 'pending', page, limit }) {
        const { size, current, offset } = paging(page, limit);
        const filter = { comment_id: null };
        if (USER_REPORT_STATUSES.includes(status)) filter.status = status;

        const [rows, total] = await Promise.all([
            col('reports')
                .find(filter, { projection: { _id: 0 } })
                .sort({ created_at: -1 })
                .skip(offset)
                .limit(size)
                .toArray(),
            col('reports').countDocuments(filter),
        ]);

        const reportedIds = rows.map((r) => r.reported_user);
        const [users, pendingAgainst] = await Promise.all([
            mapById('users', [...reportedIds, ...rows.map((r) => r.reporter)],
                { username: 1, avatar: 1, role: 1, banned_until: 1, ban_reason: 1 }),
            countBy('reports', 'reported_user', reportedIds, { status: 'pending' }),
        ]);
        const items = rows.map((r) => {
            const target = users.get(r.reported_user);
            return {
                ...r,
                reporter_name: users.get(r.reporter)?.username ?? null,
                reported_name: target?.username ?? null,
                reported_avatar: target?.avatar ?? null,
                reported_role: target?.role ?? null,
                reported_ban: banList.activeBan(target),
                // Nhiều người cùng báo cáo 1 user -> đáng ưu tiên xử lý
                pending_against: pendingAgainst.get(r.reported_user) || 0,
            };
        });
        return { items, total, page: current, limit: size };
    }

    async setUserReportStatus(reportId, status) {
        if (!USER_REPORT_STATUSES.includes(status)) return { success: false, message: 'Trạng thái không hợp lệ' };
        const result = await col('reports').updateOne(
            { id: String(reportId) },
            { $set: { status, resolved_at: status === 'pending' ? null : new Date() } }
        );
        if (result.matchedCount === 0) return { success: false, message: 'Không tìm thấy báo cáo' };
        return { success: true };
    }

    // ==================== ANALYTICS ====================

    async getAnalytics(daysParam) {
        const days = [7, 30, 90].includes(Number(daysParam)) ? Number(daysParam) : 30;
        const labels = lastDays(days);
        const since = new Date(`${labels[0]}T00:00:00+07:00`);

        // Đếm số document theo ngày (giờ VN) của 1 field ngày tháng
        const perDay = async (name, field, match = {}) => {
            const rows = await col(name).aggregate([
                { $match: { ...match, [field]: { $gte: since } } },
                { $group: { _id: { $dateToString: { format: '%Y-%m-%d', date: `$${field}`, timezone: TZ } }, n: { $sum: 1 } } },
            ]).toArray();
            const map = new Map(rows.map((r) => [r._id, r.n]));
            return labels.map((d) => map.get(d) || 0);
        };

        const [users, videos, comments, userReports, commentReports, topVideosRaw, topCreatorsRaw, topTagsRaw, reactions] =
            await Promise.all([
                perDay('users', 'created_at'),
                perDay('videos', 'uploadAt'),
                perDay('comments', 'created_at'),
                perDay('reports', 'created_at'),
                perDay('report_comment', 'created_at'),
                col('videos')
                    .find({}, { projection: { _id: 0, id: 1, title: 1, view: 1, user_id: 1, status: 1 } })
                    .sort({ view: -1 }).limit(8).toArray(),
                col('videos').aggregate([
                    { $group: { _id: '$user_id', views: { $sum: '$view' }, videos: { $sum: 1 } } },
                    { $sort: { views: -1 } },
                    { $limit: 8 },
                ]).toArray(),
                col('video_tags').aggregate([
                    { $group: { _id: '$tag_id', videos: { $sum: 1 } } },
                    { $sort: { videos: -1 } },
                    { $limit: 10 },
                ]).toArray(),
                col('action_video').aggregate([{ $group: { _id: '$action', n: { $sum: 1 } } }]).toArray(),
            ]);

        const ids = topVideosRaw.map((v) => v.id);
        const [names, likes, commentCounts, tags] = await Promise.all([
            mapById('users', [...topVideosRaw.map((v) => v.user_id), ...topCreatorsRaw.map((c) => c._id)], { username: 1 }),
            countBy('action_video', 'video_id', ids, { action: 'like' }),
            countBy('comments', 'video_id', ids),
            mapById('tags', topTagsRaw.map((t) => t._id), { name: 1, slug: 1 }),
        ]);
        const followers = await countBy('followers', 'following_id', topCreatorsRaw.map((c) => c._id));
        const reaction = Object.fromEntries(reactions.map((r) => [r._id, r.n]));

        return {
            days,
            labels,
            series: {
                users,
                videos,
                comments,
                reports: userReports.map((n, i) => n + commentReports[i]),
            },
            reactions: { like: reaction.like || 0, dislike: reaction.dislike || 0 },
            topVideos: topVideosRaw.map(({ user_id, ...v }) => ({
                ...v,
                username: names.get(user_id)?.username ?? null,
                likes: likes.get(v.id) || 0,
                comments: commentCounts.get(v.id) || 0,
            })),
            topCreators: topCreatorsRaw.map((c) => ({
                id: c._id,
                username: names.get(c._id)?.username ?? null,
                views: Number(c.views) || 0,
                videos: c.videos,
                followers: followers.get(c._id) || 0,
            })),
            topTags: topTagsRaw.map((t) => ({ id: t._id, name: tags.get(t._id)?.name ?? '(đã xoá)', videos: t.videos })),
        };
    }

    // ==================== BROADCAST ====================

    /**
     * Gửi thông báo hàng loạt. audience: all | admins | user (cần userId).
     * Ghi theo lô 1000 để không giữ cả danh sách user trong RAM.
     */
    async broadcast({ title, content, audience, userId }) {
        title = String(title || '').trim().slice(0, 120);
        content = String(content || '').trim().slice(0, 2000);
        if (!title || !content) return { success: false, message: 'Cần tiêu đề và nội dung' };

        let filter;
        if (audience === 'all') filter = {};
        else if (audience === 'admins') filter = { role: 'admin' };
        else if (audience === 'user' && userId) filter = { id: String(userId) };
        else return { success: false, message: 'Đối tượng nhận không hợp lệ' };

        const now = new Date();
        let sent = 0;
        let batch = [];
        const flush = async () => {
            if (!batch.length) return;
            await col('notifications').insertMany(batch);
            sendPush(batch.map((n) => n.user_id), { title, body: content });
            sent += batch.length;
            batch = [];
        };
        for await (const u of col('users').find(filter, { projection: { _id: 0, id: 1 } })) {
            batch.push({ id: crypto.randomUUID(), title, content, user_id: u.id, is_read: 0, created_at: now });
            if (batch.length >= 1000) await flush();
        }
        await flush();
        if (!sent) return { success: false, message: 'Không có người nhận nào' };
        return { success: true, sent };
    }

    // ==================== AUDIT LOG ====================

    /** Ghi lại thao tác của admin. Lỗi ghi log không được làm hỏng thao tác chính. */
    async audit({ admin, action, targetType, targetId, targetLabel, detail, ip }) {
        try {
            // Lưu kèm tên để đọc log dễ hơn (và vẫn còn tên khi user bị xoá sau này)
            if (targetType === 'user' && targetId && !targetLabel) {
                const u = await col('users').findOne({ id: String(targetId) }, { projection: { _id: 0, username: 1 } });
                targetLabel = u?.username ?? null;
            }
            await col('admin_audit').insertOne({
                id: crypto.randomUUID(),
                admin_id: admin?.id ?? null,
                admin_name: admin?.username ?? null,
                action,
                target_type: targetType ?? null,
                target_id: targetId != null ? String(targetId) : null,
                target_label: targetLabel ?? null,
                detail: detail ?? null,
                ip: ip ?? null,
                created_at: new Date(),
            });
        } catch (err) {
            console.error('Admin audit error:', err.message);
        }
    }

    async listAudit({ action, admin, target, page, limit }) {
        const { size, current, offset } = paging(page, limit);
        const filter = {};
        if (action) filter.action = String(action);
        if (admin) filter.admin_name = contains(admin);
        if (target) filter.$or = [{ target_id: String(target) }, { target_label: contains(target) }];

        const [items, total, actions] = await Promise.all([
            col('admin_audit').find(filter, { projection: { _id: 0 } })
                .sort({ created_at: -1 }).skip(offset).limit(size).toArray(),
            col('admin_audit').countDocuments(filter),
            col('admin_audit').distinct('action'),
        ]);
        return { items, total, page: current, limit: size, actions: actions.sort() };
    }
}

module.exports = AdminServices;
