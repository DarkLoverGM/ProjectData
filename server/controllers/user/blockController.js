const express = require('express');
const router = express.Router();
const { verifyToken } = require('../../middleware/verifyJWT');
const UserServices = require('../../services/UserServices');
const userService = new UserServices();

const send = (res, result) =>
    res.status(result.success ? 200 : result.status || 400).json(result);

/* ================= BLOCK / UNBLOCK USER ================= */
// "Không đề xuất video của người này": video của người bị chặn bị lọc khỏi /api/videos/all và /more
router.post('/block/:id', verifyToken, async (req, res) => {
    try {
        send(res, await userService.blockUser(req.user.id, req.params.id));
    } catch (error) {
        console.error('Block user error:', error);
        res.status(500).json({ success: false, message: 'Lỗi server' });
    }
});

router.delete('/block/:id', verifyToken, async (req, res) => {
    try {
        send(res, await userService.unblockUser(req.user.id, req.params.id));
    } catch (error) {
        console.error('Unblock user error:', error);
        res.status(500).json({ success: false, message: 'Lỗi server' });
    }
});

/* ================= REPORT USER ================= */
router.post('/report/:id', verifyToken, async (req, res) => {
    const { reason, detail } = req.body;
    try {
        const result = await userService.reportUser(req.user.id, req.params.id, reason, detail);
        res.status(result.success ? 201 : result.status || 400).json(result);
    } catch (error) {
        console.error('Report user error:', error);
        res.status(500).json({ success: false, message: 'Lỗi server' });
    }
});

module.exports = router;
