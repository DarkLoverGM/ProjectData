const express = require('express');
const router = express.Router();

const { optionalVerify } = require('../middleware/verifyJWT');
const VideoServices = require('../services/VideoServices');
const UserServices = require('../services/UserServices');
const videoService = new VideoServices();
const userService = new UserServices();

// GET /api/search?q=... -> { success, main, short } (trang kết quả: pages/SearchResult.js)
router.get('/', optionalVerify, async (req, res) => {
    try {
        const data = await videoService.searchVideos(req.query.q);

        // Ẩn video của người đã bị chặn, giống /api/videos/all
        if (req.user) {
            const blockedList = await userService.getBlockedUsers(req.user.id);
            if (blockedList.length > 0) {
                const notBlocked = (v) => !blockedList.includes(String(v.uploader?.user_id));
                data.Main = data.Main.filter(notBlocked);
                data.Short = data.Short.filter(notBlocked);
            }
        }

        res.json({ success: true, main: data.Main, short: data.Short });
    } catch (error) {
        console.error('Search API error:', error);
        res.status(500).json({ success: false, message: 'Lỗi server' });
    }
});

module.exports = router;
