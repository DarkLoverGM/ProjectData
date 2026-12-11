const express = require('express');
const router = express.Router();
const CommentService = require('../../services/CommentService');
const commentService = new CommentService();
const { verifyToken, optionalVerify } = require('../../middleware/verifyJWT');
const realtime = require('../../utils/realtime');

// ====== GET: Get video comments ======
router.get('/comments/:videoId', optionalVerify, async (req, res) => {
  const { videoId } = req.params;
  try {
    const comments = await commentService.getComments(videoId, req.user?.id || null);
    res.json({ comments });
  } catch (error) {
    console.error(error);
    res.status(500).json({ message: 'Lỗi server' });
  }
});

// ====== POST: Post video comment ======
router.post('/comments/:videoId', verifyToken, async (req, res) => {
  const user = req.user;
  const { videoId } = req.params;
  const { text, parentId } = req.body;
  try {
    const newComment = await commentService.postComment(videoId, user.id, text, parentId || null);
    if (!newComment)
      return res.status(400).json({ message: 'Không gửi được bình luận' });
    res.json(newComment);
    // Đẩy tới người khác đang xem video (người gửi cũng nhận, FE tự bỏ trùng theo id)
    realtime.broadcast(realtime.videoRoom(videoId), { type: 'comment:new', videoId, comment: newComment });
  } catch (error) {
    console.error(error);
    res.status(500).json({ message: 'Lỗi server' });
  }
});

// ====== POST: like / unlike / dislike / undislike a comment ======
router.post('/comments/:commentId/reaction/:action', verifyToken, async (req, res) => {
  const { commentId, action } = req.params;
  try {
    const comment = await commentService.getCommentById(commentId);
    if (!comment)
      return res.status(404).json({ message: 'Bình luận không tồn tại' });
    const stats = await commentService.reactComment(commentId, req.user.id, action);
    if (!stats)
      return res.status(400).json({ message: 'Hành động không hợp lệ' });
    res.json(stats);
    // Chỉ gửi số đếm: userReaction là của riêng từng người
    realtime.broadcast(realtime.videoRoom(comment.video_id), {
      type: 'comment:reaction',
      videoId: comment.video_id,
      commentId,
      like: stats.like,
      dislike: stats.dislike,
    });
  } catch (error) {
    console.error(error);
    res.status(500).json({ message: 'Lỗi server' });
  }
});

// ====== POST: Report a comment ======
router.post('/blockComment/:commentId/:videoId', verifyToken, async (req, res) => {
  const { commentId, videoId } = req.params;
  const { reason, detail } = req.body;
  const user = req.user;
  try {
    const comment = await commentService.getCommentById(commentId);
    if (!comment)
      return res.status(404).json({ message: 'Bình luận không tồn tại' });
    await commentService.reportComment(commentId, user.id, videoId, reason, detail);
    res.json({ message: 'Báo cáo bình luận thành công' });
  } catch (error) {
    console.error(error);
    res.status(500).json({ message: 'Lỗi server' });
  }
});

module.exports = router;
