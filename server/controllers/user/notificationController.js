const express = require('express');
const router = express.Router();
const { verifyToken, optionalVerify } = require('../../middleware/verifyJWT');
const NotificationServices = require('../../services/NotificationServices');
const notificationService = new NotificationServices();
const { saveToken, removeToken } = require('../../utils/push');

// FCM token: chỉ là chuỗi base64url kèm ':' / '-' / '_', dài ~150-200 ký tự
const isValidPushToken = (t) => typeof t === 'string' && /^[\w:-]{20,4096}$/.test(t);

/**
 * Đăng ký trình duyệt nhận push notification (Firebase Cloud Messaging)
 * POST /api/user/push-token  body { token }
 */
router.post('/push-token', verifyToken, async (req, res) => {
    try {
        const { token } = req.body || {};
        if (!isValidPushToken(token)) return res.status(400).json({ success: false, message: 'Token không hợp lệ' });
        await saveToken(req.user.id, token);
        res.json({ success: true });
    } catch (error) {
        console.error('Error saving push token:', error);
        res.status(500).json({ success: false, message: 'Lỗi server' });
    }
});

/**
 * Huỷ đăng ký (đăng xuất / tắt thông báo). Không cần đăng nhập: lúc gọi có thể token đăng nhập đã hết hạn,
 * mà biết được FCM token thì cũng chính là trình duyệt đó.
 * DELETE /api/user/push-token  body { token }
 */
router.delete('/push-token', optionalVerify, async (req, res) => {
    try {
        const { token } = req.body || {};
        if (!isValidPushToken(token)) return res.status(400).json({ success: false, message: 'Token không hợp lệ' });
        await removeToken(token);
        res.json({ success: true });
    } catch (error) {
        console.error('Error removing push token:', error);
        res.status(500).json({ success: false, message: 'Lỗi server' });
    }
});

/**
 * Lấy danh sách thông báo theo userId (hỗ trợ cả param :id hoặc token)
 * GET /api/user/notification/:id
 */
router.get('/notification/:id', optionalVerify, async (req, res) => {
    try {
        const userId = req.params.id || req.user?.id;
        if (!userId) {
            return res.status(400).json({ success: false, message: 'Thiếu userId' });
        }

        const notifications = await notificationService.getNotifications(userId);
        res.json(notifications);
    } catch (error) {
        console.error('Error getting notifications:', error);
        res.status(500).json({ success: false, message: 'Lỗi server' });
    }
});

router.get('/notification', verifyToken, async (req, res) => {
    try {
        const userId = req.user.id;
        const notifications = await notificationService.getNotifications(userId);
        res.json(notifications);
    } catch (error) {
        console.error('Error getting notifications:', error);
        res.status(500).json({ success: false, message: 'Lỗi server' });
    }
});

router.get('/notification/unread/count', verifyToken, async (req, res) => {
    try {
        const userId = req.user.id;
        const count = await notificationService.getUnreadCount(userId);
        res.json({ success: true, count });
    } catch (error) {
        console.error('Error getting unread count:', error);
        res.status(500).json({ success: false, message: 'Lỗi server' });
    }
});

router.post('/notification/read/:id', optionalVerify, async (req, res) => {
    try {
        const notiId = req.params.id;
        const userId = req.user?.id || req.body?.userId;
        const success = await notificationService.markAsRead(notiId, userId);
        res.json({ success });
    } catch (error) {
        console.error('Error marking notification as read:', error);
        res.status(500).json({ success: false, message: 'Lỗi server' });
    }
});

router.post('/notification/read-all', verifyToken, async (req, res) => {
    try {
        const userId = req.user.id;
        const success = await notificationService.markAllAsRead(userId);
        res.json({ success });
    } catch (error) {
        console.error('Error marking all notifications as read:', error);
        res.status(500).json({ success: false, message: 'Lỗi server' });
    }
});

router.delete('/notification/:id', optionalVerify, async (req, res) => {
    try {
        const notiId = req.params.id;
        const userId = req.user?.id || req.query?.userId;
        const success = await notificationService.deleteNotification(notiId, userId);
        res.json({ success });
    } catch (error) {
        console.error('Error deleting notification:', error);
        res.status(500).json({ success: false, message: 'Lỗi server' });
    }
});

module.exports = router;
