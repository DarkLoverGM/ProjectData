const express = require('express');
const router = express.Router();
const VideoServices = require('../../services/VideoServices');
const videoService = new VideoServices();
const UserServices = require('../../services/UserServices');
const userService = new UserServices();
const NotificationServices = require('../../services/NotificationServices');
const notificationService = new NotificationServices();
const SubtitleServices = require('../../services/SubtitleServices');
const subtitleService = new SubtitleServices();
const { verifyToken, optionalVerify } = require('../../middleware/verifyJWT');
const { uploadFields, removeUploadedFiles, checkSizes } = require('../../utils/videoUpload');

// ====== POST: Upload new video ======
router.post('/upload', verifyToken, uploadFields, async (req, res) => {
  const user = req.user;
  const { title, description } = req.body;
  const group = req.body.group === 'short' ? 'short' : 'main';
  try {
    if (!title) {
      removeUploadedFiles(req.files);
      return res.status(400).json({ message: 'Thiếu dữ liệu bắt buộc (title)' });
    }
    if (!req.files?.video || !req.files?.thumb) {
      removeUploadedFiles(req.files);
      return res.status(400).json({ message: 'Thiếu file upload (video hoặc thumbnail)' });
    }
    const sizeError = checkSizes(req.files, group);
    if (sizeError) {
      removeUploadedFiles(req.files);
      return res.status(413).json({ message: sizeError });
    }

    // Check for duplicate title (so theo slug vì getVideo tìm theo slug)
    const existing = await videoService.getVideo(title.toLowerCase().replace(/\s+/g, '-'), null);
    if (existing) {
      removeUploadedFiles(req.files);
      return res.status(400).json({ message: 'Tiêu đề video đã tồn tại' });
    }

    // Phụ đề (không bắt buộc): chuỗi JSON { vi: [cues], en: [cues] }, FE đã đọc file .srt/.vtt thành cues
    let subtitles = {};
    try {
      subtitles = req.body.subtitles ? JSON.parse(req.body.subtitles) : {};
    } catch {
      removeUploadedFiles(req.files);
      return res.status(400).json({ message: 'Dữ liệu phụ đề không hợp lệ' });
    }

    // tags gửi lên dạng chuỗi JSON (FormData), TagServices tự chuẩn hoá và bỏ trùng
    const newVideo = await videoService.uploadVideo(title, description, req.files, user, group, req.body.tags);

    // Video đã đăng xong: phụ đề lỗi thì chỉ báo lại, người đăng sửa sau ở trang soạn phụ đề
    const subtitleErrors = [];
    for (const [lang, cues] of Object.entries(subtitles || {})) {
      const result = await subtitleService.saveSubtitles(newVideo.id, lang, cues, user.id);
      if (!result.success) subtitleErrors.push(`${lang}: ${result.message}`);
    }
    if (user?.id) {
      await notificationService.sendNotificationVideo(title, user.id);
    }
    res.json({ message: 'Tải video thành công', video: newVideo, subtitleErrors });
  } catch (error) {
    console.error('Upload error:', error);
    removeUploadedFiles(req.files);
    res.status(500).json({ message: 'Lỗi server' });
  }
});

// ====== GET: Watch specific video ======
router.get('/watch/:slug/:id', async (req, res) => {
  const { slug, id } = req.params;

  try {
    const video = await videoService.getVideo(slug, id);
    if (!video)
      return res.status(404).json({ message: 'Video không tồn tại' });
    res.json({ video });
  } catch (error) {
    console.error(error);
    res.status(500).json({ message: 'Lỗi server' });
  }
});

// ====== GET: User public videos ======
router.get('/user/:id', async (req, res) => {
  const { id } = req.params;
  try {
    const userVideos = await videoService.getAllVideosByUser(id);
    res.json({ videos: userVideos });
  } catch (error) {
    console.error(error);
    res.status(500).json({ message: 'Lỗi server' });
  }
});

// ====== GET: Get all videos (filtered by block list) ======
router.get('/all', optionalVerify, async (req, res) => {
  try {
    const data = await videoService.getAllVideos();

    if (req.user) {
      const blockedList = await userService.getBlockedUsers(req.user.id);
      if (blockedList.length > 0) {
        const notBlocked = (v) => !blockedList.includes(String(v.uploader?.user_id));
        data.Main  = (data.Main  || []).filter(notBlocked);
        data.Short = (data.Short || []).filter(notBlocked);
      }
    }

    res.json({ videos: data });
  } catch (error) {
    console.error(error);
    res.status(500).json({ message: 'Lỗi server' });
  }
});

// ====== GET: More videos (same as /all, kept for backwards compat) ======
router.get('/more', optionalVerify, async (req, res) => {
  try {
    const data = await videoService.getAllVideos();

    if (req.user) {
      const blockedList = await userService.getBlockedUsers(req.user.id);
      if (blockedList.length > 0) {
        const notBlocked = (v) => !blockedList.includes(String(v.uploader?.user_id));
        data.Main  = (data.Main  || []).filter(notBlocked);
        data.Short = (data.Short || []).filter(notBlocked);
      }
    }

    res.json({ videos: data });
  } catch (error) {
    console.error(error);
    res.status(500).json({ message: 'Lỗi server' });
  }
});
// ?exclude=id1,id2 : video vua xem, de next khong quay lai
const parseExclude = (q) => String(q || '').split(',').map((s) => s.trim()).filter(Boolean).slice(0, 50);

// ====== GET: Fetch next video ======
router.get('/next/:videoId', async (req, res) => {
  const { videoId } = req.params;
  try {
    const nextVideo = await videoService.getNextVideo(videoId, parseExclude(req.query.exclude));
    if (!nextVideo)
      return res.status(404).json({ message: 'Không tìm thấy video tiếp theo' });
    res.json(nextVideo);
  } catch (error) {
    console.error(error);
    res.status(500).json({ message: 'Lỗi server' });
  }
});

// ====== GET: Fetch prev video ======
router.get('/prev/:videoId', async (req, res) => {
  const { videoId } = req.params;
  try {
    const prevVideo = await videoService.getPrevVideo(videoId, parseExclude(req.query.exclude));
    if (!prevVideo)
      return res.status(404).json({ message: 'Không tìm thấy video trước đó' });
    res.json(prevVideo);
  } catch (error) {
    console.error(error);
    res.status(500).json({ message: 'Lỗi server' });
  }
});

module.exports = router;
