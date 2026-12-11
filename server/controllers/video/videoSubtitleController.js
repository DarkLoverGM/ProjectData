// Phụ đề (CC) của video, mount dưới /api/videos:
//   GET    /subtitles/:videoId        -> mọi người xem được
//   PUT    /subtitles/:videoId/:lang  -> người đăng video / admin, body { cues: [{ start, end, text }] }
//   DELETE /subtitles/:videoId/:lang  -> người đăng video / admin
const express = require('express');
const router = express.Router();
const SubtitleServices = require('../../services/SubtitleServices');
const subtitleService = new SubtitleServices();
const { verifyToken } = require('../../middleware/verifyJWT');

const PERMISSION_ERRORS = {
    not_found: [404, 'Video không tồn tại'],
    forbidden: [403, 'Chỉ người đăng video mới được sửa phụ đề'],
};

// Chặn trước khi vào handler: không phải chủ video thì trả lỗi luôn
const requireOwner = async (req, res, next) => {
    try {
        const permission = await subtitleService.checkEditPermission(req.params.videoId, req.user);
        if (permission === 'ok') return next();
        const [status, message] = PERMISSION_ERRORS[permission];
        res.status(status).json({ message });
    } catch (error) {
        console.error('Subtitle permission error:', error);
        res.status(500).json({ message: 'Lỗi server' });
    }
};

router.get('/subtitles/:videoId', async (req, res) => {
    try {
        res.json({ subtitles: await subtitleService.getSubtitles(req.params.videoId) });
    } catch (error) {
        console.error('Get subtitles error:', error);
        res.status(500).json({ message: 'Lỗi server' });
    }
});

router.put('/subtitles/:videoId/:lang', verifyToken, requireOwner, async (req, res) => {
    try {
        const result = await subtitleService.saveSubtitles(req.params.videoId, req.params.lang, req.body?.cues, req.user.id);
        if (!result.success) return res.status(result.status).json({ message: result.message });
        res.json({ message: result.count ? 'Đã lưu phụ đề' : 'Đã xoá phụ đề', count: result.count });
    } catch (error) {
        console.error('Save subtitles error:', error);
        res.status(500).json({ message: 'Lỗi server' });
    }
});

router.delete('/subtitles/:videoId/:lang', verifyToken, requireOwner, async (req, res) => {
    try {
        await subtitleService.deleteSubtitles(req.params.videoId, req.params.lang);
        res.json({ message: 'Đã xoá phụ đề' });
    } catch (error) {
        console.error('Delete subtitles error:', error);
        res.status(500).json({ message: 'Lỗi server' });
    }
});

module.exports = router;
