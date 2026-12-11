const { col, ignoreDuplicate } = require('../models/connectDB');
const crypto = require('crypto');

class FollowServices {
    /**
     * followerId follow followingId.
     * @returns {Promise<{success: boolean, status?: number, message: string}>}
     */
    async follow(followerId, followingId) {
        followerId = String(followerId);
        followingId = String(followingId);

        if (followerId === followingId) {
            return { success: false, status: 400, message: 'Không thể tự follow chính mình' };
        }

        const target = await col('users').findOne({ id: followingId }, { projection: { _id: 1 } });
        if (!target) {
            return { success: false, status: 404, message: 'User not found' };
        }

        // Unique index (follower_id, following_id) đảm bảo không bị trùng, upsert để follow lại không lỗi
        await ignoreDuplicate(col('followers').updateOne(
            { follower_id: followerId, following_id: followingId },
            { $setOnInsert: { id: crypto.randomUUID() } },
            { upsert: true }
        ));
        return { success: true, message: 'Followed successfully' };
    }

    /**
     * followerId bỏ follow followingId.
     */
    async unfollow(followerId, followingId) {
        await col('followers').deleteOne({ follower_id: String(followerId), following_id: String(followingId) });
        return { success: true, message: 'Unfollowed successfully' };
    }

    /**
     * followerId có đang follow followingId không.
     * @returns {Promise<boolean>}
     */
    async isFollowing(followerId, followingId) {
        const row = await col('followers').findOne(
            { follower_id: String(followerId), following_id: String(followingId) },
            { projection: { _id: 1 } }
        );
        return !!row;
    }

    /**
     * Danh sách id những người mà userId đang follow.
     * @returns {Promise<string[]>}
     */
    async getFollowingIds(userId) {
        return col('followers').distinct('following_id', { follower_id: String(userId) });
    }

    /**
     * Số người đang follow userId.
     * @returns {Promise<number>}
     */
    async countFollowers(userId) {
        return col('followers').countDocuments({ following_id: String(userId) });
    }
}

module.exports = FollowServices;
