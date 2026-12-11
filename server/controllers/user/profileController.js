const express = require('express');
const router = express.Router();
const { verifyToken, optionalVerify } = require('../../middleware/verifyJWT');
const UserServices = require('../../services/UserServices');
const userService = new UserServices();
const FollowServices = require('../../services/FollowServices');
const followService = new FollowServices();
const { imageUpload, storeImage, removeUploadedImages, removeStoredImage } = require('../../utils/imageUpload');

/* ================= UPDATE PROFILE, AVATAR, BANNER & PASSWORD (POST /update) ================= */
// Nhận JSON hoặc multipart/form-data (khi có field `avatar` / `banner`)
router.post('/update', verifyToken, imageUpload(['avatar', 'banner']), async (req, res) => {
    const { username, email, oldPassword, newPassword, captcha, captchaToken } = req.body;
    const userId = req.user.id;

    // Ảnh chỉ được lưu (có thể là đẩy lên Firebase) sau khi đã qua mọi bước kiểm tra
    let newAvatar = null;
    let newBanner = null;
    // Mọi nhánh từ chối đều phải xoá file vừa nhận, không thì rác nằm lại trong uploads/
    const reject = (status, message) => {
        removeUploadedImages(req);
        return res.status(status).json({ success: false, message });
    };

    try {
        // 1. Verify CAPTCHA
        if (!captcha || !captchaToken) {
            return reject(400, 'Thiếu mã CAPTCHA');
        }
        const isCaptchaValid = userService.verifyCaptcha(captchaToken, captcha);
        if (!isCaptchaValid) {
            return reject(400, 'Mã CAPTCHA không hợp lệ hoặc đã hết hạn');
        }

        // 2. Verify user exists
        const user = await userService.findUserById(userId);
        if (!user) {
            return reject(404, 'Không tìm thấy người dùng.');
        }

        // 3. Handle password update if requested
        if (oldPassword && newPassword) {
            const pwResult = await userService.changePassword(userId, oldPassword, newPassword);
            if (!pwResult.success) {
                return reject(403, pwResult.message);
            }
        }

        // 4. Handle username/email/avatar/banner update
        newAvatar = await storeImage(req, 'avatar');
        newBanner = await storeImage(req, 'banner');
        if (username || email || newAvatar || newBanner) {
            await userService.updateProfile(userId, { username, email, avatar: newAvatar, banner: newBanner });
        }
        // Đổi ảnh thành công mới xoá file cũ
        if (newAvatar) removeStoredImage(user.avatar);
        if (newBanner) removeStoredImage(user.banner);

        res.json({
            success: true,
            message: 'Cập nhật thành công.',
            avatar: newAvatar || user.avatar,
            banner: newBanner || user.banner,
        });
    } catch (error) {
        removeUploadedImages(req);
        removeStoredImage(newAvatar);
        removeStoredImage(newBanner);
        console.error('Update error:', error);
        res.status(500).json({ success: false, message: 'Lỗi server' });
    }
});

/* ================= USERINFO ================= */
router.get('/userinfo', verifyToken, async (req, res) => {
    try {
        const userId = req.user.id;

        const user = await userService.findUserById(userId);
        if (!user) {
            return res.status(404).json({ 
                success: false, 
                message: 'Người dùng không tồn tại' 
            });
        }

        const [following, blockedUsers] = await Promise.all([
            followService.getFollowingIds(userId),
            userService.getBlockedUsers(userId),
        ]);

        res.json({
            id: user.id,
            username: user.username,
            email: user.email,
            role: user.role,
            avatar: user.avatar,
            banner: user.banner,
            following,
            blockedUsers,
        });
    } catch (error) {
        console.error('Userinfo error:', error);
        res.status(500).json({ 
            success: false, 
            message: 'Lỗi server' 
        });
    }
});

/* ================= USER DATA PROFILE ================= */
router.get('/userdata/:id', optionalVerify, async (req, res) => {
    try {
        const { id } = req.params;

        const user = await userService.getUserPublicData(id);
        if (!user) {
            return res.status(404).json({ error: 'Không tìm thấy người dùng' });
        }

        const VideoServices = require('../../services/VideoServices');
        const videoService = new VideoServices();
        const userVideos = await videoService.getAllVideosByUser(user.id);

        return res.json({
            id: user.id,
            username: user.username,
            avatar: user.avatar,
            banner: user.banner,
            videoCount: userVideos.length,
            videos: userVideos,
            followersCount: Number(user.followers) || 0
        });
    } catch (err) {
        console.error('Userdata route error:', err);
        return res.status(500).json({ error: 'Lỗi server' });
    }
});

module.exports = router;
