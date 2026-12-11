const express = require('express');
const router = express.Router();

const TagServices = require('../services/TagServices');
const VideoServices = require('../services/VideoServices');
const tagService = new TagServices();
const videoService = new VideoServices();

// Tag của video: chip tag phổ biến (components/tag/TagChips.js), gợi ý khi gõ (components/tag/TagInput.js), trang /tag/:slug (pages/TagPage.js)

const handle = (fn) => async (req, res) => {
    try {
        await fn(req, res);
    } catch (error) {
        console.error(`Tag ${req.method} ${req.originalUrl} error:`, error);
        res.status(500).json({ success: false, message: 'Lỗi server' });
    }
};

const clampLimit = (val, fallback, max = 50) =>
    Math.min(Math.max(parseInt(val, 10) || fallback, 1), max);

// GET /api/tag?limit=20 -> { tags: [{ name, slug, count }] }
router.get('/', handle(async (req, res) => {
    res.json({ tags: await tagService.getPopularTags(clampLimit(req.query.limit, 20)) });
}));

// GET /api/tag/suggest?q=hanh -> { tags: [{ name, slug, count }] }
// Đặt trước '/:slug' để "suggest" không bị hiểu là slug
router.get('/suggest', handle(async (req, res) => {
    res.json({ tags: await tagService.suggestTags(req.query.q || '', clampLimit(req.query.limit, 8, 20)) });
}));

// GET /api/tag/:slug -> { tag, main, short }
router.get('/:slug', handle(async (req, res) => {
    const tag = await tagService.getTagBySlug(req.params.slug);
    if (!tag) return res.status(404).json({ success: false, message: 'Tag không tồn tại' });
    const videos = await videoService.getVideosByTag(tag.id);
    res.json({ tag: { name: tag.name, slug: tag.slug }, main: videos.Main, short: videos.Short });
}));

module.exports = router;
