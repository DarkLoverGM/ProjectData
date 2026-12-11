const express = require('express');
const router = express.Router();
const VideoServices = require('../../services/VideoServices');
const videoService = new VideoServices();
const { verifyToken } = require('../../middleware/verifyJWT');

// ====== GET: Fetch library videos for authenticated user ======
router.get('/library', verifyToken, async (req, res) => {
  try {
    const videos = await videoService.getLibraryVideos(req.user);
    res.json(videos);
  } catch (error) {
    console.error(error);
    res.status(500).json({ message: 'Lỗi server' });
  }
});

// ====== GET: Check whether a video is in the user's library ======
router.get('/library/:videoId', verifyToken, async (req, res) => {
  try {
    const saved = await videoService.isVideoInLibrary(req.user, req.params.videoId);
    res.json({ saved });
  } catch (error) {
    console.error(error);
    res.status(500).json({ message: 'Lỗi server' });
  }
});

// ====== POST: Add video to library ======
router.post('/library', verifyToken, async (req, res) => {
  try {
    const result = await videoService.addVideoToLibrary(req.user, req.body?.videoId);
    if (!result.success) {
      const status = result.reason === 'VIDEO_NOT_FOUND' ? 404 : 400;
      return res.status(status).json({ message: 'Không thể thêm vào thư viện', reason: result.reason });
    }
    res.json({ message: 'Đã thêm vào thư viện', saved: true });
  } catch (error) {
    console.error(error);
    res.status(500).json({ message: 'Lỗi server' });
  }
});

// ====== DELETE: Remove video from library ======
router.delete('/library/:videoId', verifyToken, async (req, res) => {
  try {
    await videoService.removeVideoFromLibrary(req.user, req.params.videoId);
    res.json({ message: 'Đã xoá khỏi thư viện', saved: false });
  } catch (error) {
    console.error(error);
    res.status(500).json({ message: 'Lỗi server' });
  }
});

module.exports = router;
