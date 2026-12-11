const express = require('express');
const fs = require('fs');
const path = require('path');
const router = express.Router();

const { verifyToken } = require('../middleware/verifyJWT');
const { requireAdmin } = require('../middleware/requireAdmin');
const AdminServices = require('../services/AdminServices');
const adminService = new AdminServices();
const realtime = require('../utils/realtime');

const logFile = path.join(__dirname, '../data/log.json');

// Mọi route /api/admin/* đều cần đăng nhập + role admin
router.use(verifyToken, requireAdmin);

// Bọc handler async để lỗi DB trả 500 thay vì làm treo request
const handle = (fn) => async (req, res) => {
    try {
        await fn(req, res);
    } catch (error) {
        console.error(`Admin ${req.method} ${req.originalUrl} error:`, error);
        res.status(500).json({ success: false, message: 'Lỗi server' });
    }
};

// Trả 400 khi service báo thất bại
const reply = (res, result) =>
    res.status(result.success ? 200 : 400).json(result);

// Ghi audit log cho thao tác của admin đang đăng nhập (xem GET /audit)
const audit = (req, action, target = {}, detail) =>
    adminService.audit({
        admin: req.user,
        action,
        targetType: target.type,
        targetId: target.id,
        targetLabel: target.label,
        detail,
        ip: req.headers['x-forwarded-for'] || req.socket.remoteAddress,
    });

// Báo cho người đang xem video rằng bình luận đã bị gỡ
const broadcastCommentDeleted = (videoId, commentId) =>
    realtime.broadcast(realtime.videoRoom(videoId), { type: 'comment:deleted', videoId, commentId });

/* ================= DASHBOARD ================= */
router.get('/stats', handle(async (req, res) => {
    res.json(await adminService.getStats());
}));

// Số liệu theo ngày + bảng xếp hạng. ?days=7|30|90
router.get('/analytics', handle(async (req, res) => {
    res.json(await adminService.getAnalytics(req.query.days));
}));

router.get('/system', (req, res) => {
    const mem = process.memoryUsage();
    res.json({
        node: process.version,
        platform: process.platform,
        pid: process.pid,
        uptime: Math.round(process.uptime()),
        memory: { rss: mem.rss, heapUsed: mem.heapUsed, heapTotal: mem.heapTotal },
        config: {
            port: process.env.PORT || 3001,
            dbHost: process.env.DB_HOST,
            dbName: process.env.DB_NAME,
            accessExpires: process.env.ACCESS_TOKEN_EXPIRES || '15m',
            refreshExpires: process.env.REFRESH_TOKEN_EXPIRES || '7d',
            cookieSecure: process.env.COOKIE_SECURE === 'true',
        },
    });
});

/* ================= USERS ================= */
router.get('/users', handle(async (req, res) => {
    res.json(await adminService.listUsers(req.query));
}));

router.patch('/users/:id/role', handle(async (req, res) => {
    // Không cho tự hạ quyền chính mình, tránh khoá luôn trang admin
    if (req.params.id === req.user.id) {
        return res.status(400).json({ success: false, message: 'Không thể đổi role của chính bạn' });
    }
    const result = await adminService.setUserRole(req.params.id, req.body?.role);
    reply(res, result);
    if (result.success) await audit(req, 'user.role', { type: 'user', id: req.params.id }, { role: req.body.role });
}));

router.get('/users/:id', handle(async (req, res) => {
    const user = await adminService.getUserDetail(req.params.id);
    if (!user) return res.status(404).json({ success: false, message: 'Không tìm thấy user' });
    res.json(user);
}));

// body { days: 0 (vĩnh viễn) | số ngày, reason }
router.post('/users/:id/ban', handle(async (req, res) => {
    if (req.params.id === req.user.id) {
        return res.status(400).json({ success: false, message: 'Không thể tự khoá chính bạn' });
    }
    const result = await adminService.banUser(req.params.id, req.body || {});
    reply(res, result);
    if (result.success) {
        await audit(req, 'user.ban', { type: 'user', id: req.params.id, label: result.username }, {
            days: Number(req.body.days), reason: req.body.reason || '', resolvedReports: result.resolvedReports,
        });
    }
}));

router.delete('/users/:id/ban', handle(async (req, res) => {
    const result = await adminService.unbanUser(req.params.id);
    reply(res, result);
    if (result.success) await audit(req, 'user.unban', { type: 'user', id: req.params.id });
}));

// Dọn spam: xoá mọi bình luận của user
router.delete('/users/:id/comments', handle(async (req, res) => {
    const result = await adminService.purgeUserComments(req.params.id);
    res.json({ success: true, deleted: result.deleted });
    result.removed.forEach((c) => broadcastCommentDeleted(c.video_id, c.id));
    await audit(req, 'user.purge_comments', { type: 'user', id: req.params.id }, { deleted: result.deleted });
}));

// Xoá hẳn tài khoản cùng video, bình luận, follow... của nó (AdminServices.deleteUser)
router.delete('/users/:id', handle(async (req, res) => {
    if (req.params.id === req.user.id) {
        return res.status(400).json({ success: false, message: 'Không thể tự xoá chính bạn' });
    }
    const { removedComments = [], ...result } = await adminService.deleteUser(req.params.id);
    reply(res, result);
    if (!result.success) return;
    removedComments.forEach((c) => broadcastCommentDeleted(c.video_id, c.id));
    await audit(req, 'user.delete', { type: 'user', id: req.params.id, label: result.username }, {
        videos: result.videos, comments: result.comments,
    });
}));

// Ẩn / hiện toàn bộ video của user. body { status: 0 | 1 }
router.patch('/users/:id/videos/status', handle(async (req, res) => {
    const status = Number(req.body?.status);
    const result = await adminService.setUserVideosStatus(req.params.id, status);
    reply(res, result);
    if (result.success) await audit(req, 'user.videos_status', { type: 'user', id: req.params.id }, { status, modified: result.modified });
}));

/* ================= VIDEOS ================= */
router.get('/videos', handle(async (req, res) => {
    res.json(await adminService.listVideos(req.query));
}));

// Tiêu chuẩn cộng đồng để chọn khi chặn video
router.get('/video-rules', (req, res) => {
    res.json(adminService.getVideoRules());
});

// Dữ liệu cho màn duyệt video. reviewUrl: trang player của frontend (src/pages/admin/VideoReview.js)
router.get('/videos/:id', handle(async (req, res) => {
    const video = await adminService.getVideoForReview(req.params.id);
    if (!video) return res.status(404).json({ success: false, message: 'Không tìm thấy video' });
    const clientUrl = process.env.CLIENT_URL || 'http://localhost:3000';
    res.json({ ...video, reviewUrl: `${clientUrl}/review/${encodeURIComponent(video.id)}` });
}));

// body { decision: 'block' | 'approve', rules: [...], note, atTime (giây) }
router.post('/videos/:id/moderate', handle(async (req, res) => {
    const result = await adminService.moderateVideo(req.params.id, req.body || {}, req.user);
    reply(res, result);
    if (result.success) {
        const m = result.moderation;
        await audit(req, `video.${req.body.decision}`, { type: 'video', id: req.params.id, label: result.title }, {
            rules: m.rules, note: m.note, atTime: m.at_time,
        });
    }
}));

// Trả lời người đăng (họ nhắn từ Studio). body { content }
router.post('/videos/:id/messages', handle(async (req, res) => {
    const result = await adminService.replyVideoMessage(req.params.id, req.body?.content, req.user);
    reply(res, result);
    if (result.success) {
        await audit(req, 'video.reply', { type: 'video', id: req.params.id, label: result.title }, { content: result.item.content });
    }
}));

// Hàng loạt: body { ids: [...], status }. Khai báo trước /videos/:id/status
router.patch('/videos/status', handle(async (req, res) => {
    const status = Number(req.body?.status);
    const result = await adminService.setVideosStatus(req.body?.ids, status);
    reply(res, result);
    if (result.success) await audit(req, 'video.bulk_status', { type: 'video' }, { ids: req.body.ids, status });
}));

router.patch('/videos/:id/status', handle(async (req, res) => {
    const status = Number(req.body?.status);
    const result = await adminService.setVideoStatus(req.params.id, status);
    reply(res, result);
    if (result.success) await audit(req, 'video.status', { type: 'video', id: req.params.id }, { status });
}));

/* ================= COMMENT REPORTS ================= */
router.get('/reports/comments', handle(async (req, res) => {
    res.json(await adminService.listCommentReports(req.query));
}));

router.patch('/reports/comments/:id/status', handle(async (req, res) => {
    const status = Number(req.body?.status);
    const result = await adminService.setCommentReportStatus(req.params.id, status);
    reply(res, result);
    if (result.success) await audit(req, 'report_comment.status', { type: 'report', id: req.params.id }, { status });
}));

router.delete('/comments/:id', handle(async (req, res) => {
    const result = await adminService.deleteComment(req.params.id);
    reply(res, result);
    if (result.success) {
        // Gỡ bình luận khỏi màn hình người đang xem video
        if (result.videoId) broadcastCommentDeleted(result.videoId, req.params.id);
        await audit(req, 'comment.delete', { type: 'comment', id: req.params.id }, { videoId: result.videoId });
    }
}));

/* ================= USER REPORTS ================= */
router.get('/reports/users', handle(async (req, res) => {
    res.json(await adminService.listUserReports(req.query));
}));

// body { status: 'pending' | 'resolved' | 'dismissed' }
router.patch('/reports/users/:id/status', handle(async (req, res) => {
    const result = await adminService.setUserReportStatus(req.params.id, req.body?.status);
    reply(res, result);
    if (result.success) await audit(req, 'report_user.status', { type: 'report', id: req.params.id }, { status: req.body.status });
}));

/* ================= BROADCAST ================= */
// body { title, content, audience: 'all' | 'admins' | 'user', userId? }
router.post('/notifications/broadcast', handle(async (req, res) => {
    const result = await adminService.broadcast(req.body || {});
    reply(res, result);
    if (result.success) {
        await audit(req, 'notification.broadcast', { type: 'user', id: req.body.userId }, {
            audience: req.body.audience, title: req.body.title, sent: result.sent,
        });
    }
}));

/* ================= AUDIT ================= */
router.get('/audit', handle(async (req, res) => {
    res.json(await adminService.listAudit(req.query));
}));

/* ================= LOGS ================= */
// Log truy cập ghi bởi POST /api/track (server/data/log.json), mới nhất trước
router.get('/logs', (req, res) => {
    const limit = Math.min(parseInt(req.query.limit, 10) || 200, 1000);
    if (!fs.existsSync(logFile)) return res.json({ items: [], total: 0 });
    try {
        const logs = JSON.parse(fs.readFileSync(logFile, 'utf8') || '[]');
        res.json({ items: logs.slice(-limit).reverse(), total: logs.length });
    } catch (err) {
        res.status(500).json({ success: false, message: 'Không đọc được file log' });
    }
});

router.delete('/logs', handle(async (req, res) => {
    fs.writeFileSync(logFile, '[]', 'utf8');
    res.json({ success: true });
    await audit(req, 'logs.clear');
}));

module.exports = router;
