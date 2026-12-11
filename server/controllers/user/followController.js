const express = require('express');
const router = express.Router();
const { verifyToken } = require('../../middleware/verifyJWT');
const FollowServices = require('../../services/FollowServices');
const followService = new FollowServices();

/* ================= FOLLOW STATUS (GET /api/follow/:id) ================= */
router.get('/:id', verifyToken, async (req, res) => {
    try {
        const isFollowing = await followService.isFollowing(req.user.id, req.params.id);
        const followersCount = await followService.countFollowers(req.params.id);
        res.json({ success: true, isFollowing, followersCount });
    } catch (error) {
        console.error('Follow status error:', error);
        res.status(500).json({ success: false, message: 'Internal server error' });
    }
});

/* ================= FOLLOW (POST /api/follow/:id) ================= */
router.post('/:id', verifyToken, async (req, res) => {
    try {
        const result = await followService.follow(req.user.id, req.params.id);
        if (!result.success) {
            return res.status(result.status || 400).json(result);
        }
        res.json(result);
    } catch (error) {
        console.error('Follow error:', error);
        res.status(500).json({ success: false, message: 'Internal server error' });
    }
});

/* ================= UNFOLLOW (DELETE /api/follow/:id) ================= */
router.delete('/:id', verifyToken, async (req, res) => {
    try {
        const result = await followService.unfollow(req.user.id, req.params.id);
        res.json(result);
    } catch (error) {
        console.error('Unfollow error:', error);
        res.status(500).json({ success: false, message: 'Internal server error' });
    }
});

module.exports = router;
