const express = require('express');
const router = express.Router();

const { verifyToken } = require('../middleware/verifyJWT');
const StudioServices = require('../services/StudioServices');
const studioService = new StudioServices();
const { uploadFields, removeUploadedFiles, checkSizes } = require('../utils/videoUpload');

// Trang Studio của người đăng (src/pages/Studio.js). Chỉ thao tác trên video của chính mình.
router.use(verifyToken);

const handle = (fn) => async (req, res) => {
    try {
        await fn(req, res);
    } catch (error) {
        console.error(`Studio ${req.method} ${req.originalUrl} error:`, error);
        removeUploadedFiles(req.files);
        res.status(500).json({ success: false, message: 'Lỗi server' });
    }
};

const reply = (res, result) =>
    res.status(result.success ? 200 : result.status || 400).json(result);

router.get('/videos', handle(async (req, res) => {
    res.json(await studioService.listVideos(req.user.id));
}));

router.get('/videos/:id', handle(async (req, res) => {
    const video = await studioService.getVideo(req.user.id, req.params.id);
    if (!video) return res.status(404).json({ success: false, message: 'Không tìm thấy video' });
    res.json(video);
}));

// multipart: title, description, tags (chuỗi JSON), thumb (tuỳ chọn)
router.patch('/videos/:id', uploadFields, handle(async (req, res) => {
    if (req.files?.video) {
        removeUploadedFiles(req.files);
        return res.status(400).json({ success: false, message: 'Thay file video dùng /videos/:id/media' });
    }
    const sizeError = checkSizes(req.files, 'main');
    if (sizeError) {
        removeUploadedFiles(req.files);
        return res.status(413).json({ success: false, message: sizeError });
    }
    const { title, description, tags } = req.body || {};
    const result = await studioService.updateDetails(req.user.id, req.params.id, { title, description, tags }, req.files?.thumb?.[0]);
    if (!result.success) removeUploadedFiles(req.files);
    reply(res, result);
}));

// multipart: video (bắt buộc), thumb (tuỳ chọn). Giữ nguyên id -> giữ lượt xem, like, bình luận
router.post('/videos/:id/media', uploadFields, handle(async (req, res) => {
    const current = await studioService.getVideo(req.user.id, req.params.id);
    if (!current) {
        removeUploadedFiles(req.files);
        return res.status(404).json({ success: false, message: 'Không tìm thấy video' });
    }
    const sizeError = checkSizes(req.files, current.video_group);
    if (sizeError) {
        removeUploadedFiles(req.files);
        return res.status(413).json({ success: false, message: sizeError });
    }
    const result = await studioService.replaceMedia(req.user.id, req.params.id, req.files, req.user);
    if (!result.success) removeUploadedFiles(req.files);
    reply(res, result);
}));

// body { content, resubmit? }
router.post('/videos/:id/messages', handle(async (req, res) => {
    reply(res, await studioService.sendMessage(req.user, req.params.id, req.body || {}));
}));

module.exports = router;
