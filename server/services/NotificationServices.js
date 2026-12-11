const { col, NO_ID, mapById } = require('../models/connectDB');
const crypto = require('crypto');
const { sendPush } = require('../utils/push');

class NotificationService {
    /**
     * Gửi thông báo mới cho người dùng
     * @param {string} title - Tiêu đề thông báo
     * @param {string} content - Nội dung thông báo
     * @param {string|number} userId - ID người nhận (user_id trong collection notifications)
     * @returns {Promise<object|null>}
     */
    async sendNotification(title, content, userId) {
        try {
            if (!userId) {
                console.error('sendNotification: userId is required');
                return null;
            }

            const doc = {
                id: crypto.randomUUID(),
                title: title || '',
                content: content || '',
                user_id: String(userId),
                is_read: 0,
                created_at: new Date()
            };
            // insertOne tu gan _id vao object truyen vao -> truyen ban sao de khong lo _id ra ngoai
            await col('notifications').insertOne({ ...doc });
            sendPush([doc.user_id], { title: doc.title, body: doc.content });
            return doc;
        } catch (error) {
            console.error('Error sending notification:', error);
            return null;
        }
    }

    /**
     * Gửi thông báo video mới cho tất cả người đang follow uploader
     * @param {string} title - Tiêu đề video
     * @param {string|number} userId - ID người dùng sở hữu video
     * @returns {Promise<number>} Số thông báo đã gửi
     */
    async sendNotificationVideo(title, userId) {
        try {
            if (!userId) return 0;

            const uploader = await col('users').findOne({ id: String(userId) }, { projection: { _id: 0, username: 1 } });
            if (!uploader) return 0;

            const followers = await col('followers').distinct('follower_id', {
                following_id: String(userId),
                follower_id: { $ne: String(userId) },
            });
            if (!followers.length) return 0;

            const now = new Date();
            const docs = followers.map(followerId => ({
                id: crypto.randomUUID(),
                title: 'Video mới',
                content: `${uploader.username} vừa đăng video "${title}"`,
                user_id: followerId,
                is_read: 0,
                created_at: now
            }));
            await col('notifications').insertMany(docs);
            sendPush(followers, { title: docs[0].title, body: docs[0].content });
            return docs.length;
        } catch (error) {
            console.error('Error sending video notification:', error);
            return 0;
        }
    }

    /**
     * Lấy danh sách thông báo của người dùng theo DB (kèm username và avatar)
     * @param {string|number} userId
     * @returns {Promise<Array>}
     */
    async getNotifications(userId) {
        try {
            if (!userId) return [];
            const notifications = await col('notifications')
                .find(
                    { user_id: String(userId) },
                    { projection: { _id: 0, id: 1, title: 1, content: 1, link: 1, user_id: 1, is_read: 1, created_at: 1 }, sort: { created_at: -1 } }
                )
                .toArray();
            // LEFT JOIN USERS: moi thong bao deu cua cung 1 user nen chi can tim 1 lan
            const users = await mapById('users', [String(userId)], { username: 1, avatar: 1 });
            const u = users.get(String(userId));
            return notifications.map(n => ({ ...n, username: u ? u.username ?? null : null, avatar: u ? u.avatar ?? null : null }));
        } catch (error) {
            console.error('Error getting notifications:', error);
            return [];
        }
    }

    /**
     * Lấy chi tiết thông báo theo ID
     * @param {string} id
     * @returns {Promise<object|null>}
     */
    async getNotificationById(id) {
        try {
            if (!id) return null;
            return await col('notifications').findOne({ id: String(id) }, NO_ID);
        } catch (error) {
            console.error('Error getting notification by id:', error);
            return null;
        }
    }

    /**
     * Đánh dấu 1 thông báo đã đọc (is_read = 1)
     * @param {string} id
     * @param {string|number} [userId]
     * @returns {Promise<boolean>}
     */
    async markAsRead(id, userId = null) {
        try {
            const filter = { id: String(id) };
            if (userId) filter.user_id = String(userId);
            await col('notifications').updateOne(filter, { $set: { is_read: 1 } });
            return true;
        } catch (error) {
            console.error('Error marking notification as read:', error);
            return false;
        }
    }

    /**
     * Đánh dấu toàn bộ thông báo của user đã đọc
     * @param {string|number} userId
     * @returns {Promise<boolean>}
     */
    async markAllAsRead(userId) {
        try {
            await col('notifications').updateMany({ user_id: String(userId) }, { $set: { is_read: 1 } });
            return true;
        } catch (error) {
            console.error('Error marking all notifications as read:', error);
            return false;
        }
    }

    /**
     * Xóa 1 thông báo
     * @param {string} id
     * @param {string|number} [userId]
     * @returns {Promise<boolean>}
     */
    async deleteNotification(id, userId = null) {
        try {
            const filter = { id: String(id) };
            if (userId) filter.user_id = String(userId);
            await col('notifications').deleteOne(filter);
            return true;
        } catch (error) {
            console.error('Error deleting notification:', error);
            return false;
        }
    }

    /**
     * Lấy số lượng thông báo chưa đọc của user
     * @param {string|number} userId
     * @returns {Promise<number>}
     */
    async getUnreadCount(userId) {
        try {
            return await col('notifications').countDocuments({ user_id: String(userId), is_read: 0 });
        } catch (error) {
            console.error('Error getting unread count:', error);
            return 0;
        }
    }
}

module.exports = NotificationService;