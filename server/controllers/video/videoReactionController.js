const express = require('express');
const router = express.Router();
const VideoServices = require('../../services/VideoServices');
const videoService = new VideoServices();
const { optionalVerify } = require('../../middleware/verifyJWT');
const realtime = require('../../utils/realtime');

// ====== POST: React (like / dislike / view) ======
router.post('/viewlike/:slug/:id/:action', optionalVerify, async (req, res) => {
  const { slug, id, action } = req.params;
  try {
    const video = await videoService.getVideo(slug, id);
    if (!video)
      return res.status(404).json({ message: 'Video không tồn tại' });

    if (action === 'view') {
      const updated = await videoService.incrementViewCount(video.id);
      realtime.broadcastVideoStats(updated);
      return res.json({
        view:    updated?.stats?.view    || 0,
        like:    updated?.stats?.like    || 0,
        dislike: updated?.stats?.dislike || 0,
      });
    }

    if (!req.user?.id) {
      return res.status(401).json({ message: 'Vui lòng đăng nhập để thả cảm xúc' });
    }

    const userId = req.user.id;
    let updated;
    if (action === 'like') {
      updated = await videoService.likeVideo(video.id, userId);
    } else if (action === 'unlike') {
      updated = await videoService.removeLike(video.id, userId);
    } else if (action === 'dislike') {
      updated = await videoService.dislikeVideo(video.id, userId);
    } else if (action === 'undislike') {
      updated = await videoService.removeDislike(video.id, userId);
    } else {
      return res.status(400).json({ message: 'Hành động không hợp lệ' });
    }

    const userReaction = await videoService.getUserReaction(video.id, userId);
    // Số đếm cho mọi người đang xem, userReaction chỉ trả riêng cho người bấm
    realtime.broadcastVideoStats(updated);

    res.json({
      like:        updated?.stats?.like    || 0,
      dislike:     updated?.stats?.dislike || 0,
      userReaction: userReaction,
      liked:       userReaction === 'like',
      disliked:    userReaction === 'dislike',
    });
  } catch (error) {
    console.error(error);
    res.status(500).json({ message: 'Lỗi server' });
  }
});

// ====== GET: Get video reaction stats ======
router.get('/viewlike/:slug/:id/stat', optionalVerify, async (req, res) => {
  const { slug, id } = req.params;
  try {
    const video = await videoService.getVideo(slug, id);
    if (!video)
      return res.status(404).json({ message: 'Video không tồn tại' });
    
    const userId = req.user?.id || null;
    const userReaction = userId ? await videoService.getUserReaction(video.id, userId) : null;

    res.json({
      like:        video.stats?.like    || 0,
      dislike:     video.stats?.dislike || 0,
      userReaction: userReaction,
      liked:       userReaction === 'like',
      disliked:    userReaction === 'dislike',
    });
  } catch (error) {
    console.error(error);
    res.status(500).json({ message: 'Lỗi server' });
  }
});

module.exports = router;
