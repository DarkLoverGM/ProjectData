const crypto = require('crypto');
const { col, NO_ID, isDuplicateKey, mapById, countBy } = require('../models/connectDB');

/**
 * Thay cho SELECT_COMMENT (JOIN USERS + 2 subquery dem like/dislike) cua ban MySQL:
 * doi document comments sang camelCase cho frontend dung truc tiep.
 */
async function toCommentRows(comments) {
    const ids = comments.map((c) => c.id);
    const [users, likes, dislikes] = await Promise.all([
        mapById('users', comments.map((c) => c.user_id), { username: 1, avatar: 1 }),
        countBy('action_comment', 'comment_id', ids, { action: 'like' }),
        countBy('action_comment', 'comment_id', ids, { action: 'dislike' }),
    ]);
    return comments.map((c) => {
        const u = users.get(c.user_id); // LEFT JOIN: user da bi xoa thi username/avatar = null
        return {
            id: c.id,
            videoId: c.video_id ?? null,
            parentId: c.parent_id ?? null,
            userId: c.user_id ?? null,
            username: u ? u.username ?? null : null,
            avatar: u ? u.avatar ?? null : null,
            text: c.content ?? null,
            createdAt: c.created_at ?? null,
            like: likes.get(c.id) || 0,
            dislike: dislikes.get(c.id) || 0,
        };
    });
}

class CommentService {
    /**
     * Tra ve danh sach binh luan GOC, moi cai kem mang `replies`.
     * Viec gom nhom lam bang JS.
     * userId (null = khach) dung de gan `userReaction` ("like" / "dislike" / null) cho tung binh luan.
     */
    async getComments(videoId, userId = null) {
        const comments = await col('comments')
            .find({ video_id: String(videoId) }, { ...NO_ID, sort: { created_at: 1 } })
            .toArray();
        const rows = await toCommentRows(comments);

        const mine = new Map();
        if (userId && rows.length) {
            const reactions = await col('action_comment')
                .find(
                    { user_id: String(userId), comment_id: { $in: rows.map((r) => r.id) } },
                    { projection: { _id: 0, comment_id: 1, action: 1 } }
                )
                .toArray();
            for (const r of reactions) mine.set(r.comment_id, r.action);
        }
        for (const row of rows) row.userReaction = mine.get(row.id) || null;

        const roots = [];
        const byId = new Map();

        // Luot 1: binh luan goc (parentId = null)
        for (const row of rows) {
            if (row.parentId) continue;
            const node = { ...row, replies: [] };
            byId.set(node.id, node);
            roots.push(node);
        }

        // Luot 2: gan phan hoi vao goc tuong ung
        for (const row of rows) {
            if (!row.parentId) continue;
            const parent = byId.get(row.parentId);
            if (parent) {
                parent.replies.push(row);
            } else {
                // Goc da bi xoa / khac video: van hien thi thay vi lam mat du lieu
                roots.push({ ...row, replies: [] });
            }
        }

        return roots;
    }

    async getCommentById(commentId) {
        if (!commentId) return null;
        return col('comments').findOne({ id: String(commentId) }, NO_ID);
    }

    /* Mot binh luan don le, cung hinh dang voi getComments */
    async getCommentDetail(commentId) {
        const comment = await this.getCommentById(commentId);
        if (!comment) return null;
        const [row] = await toCommentRows([comment]);
        return row;
    }

    /**
     * @param {string|null} parentId id cua binh luan dang tra loi.
     *        Neu no von da la mot phan hoi, he thong tu ghim ve binh luan GOC
     *        => toan bo cay chi co dung 2 tang.
     */
    async postComment(videoId, userId, text, parentId = null) {
        if (!videoId || !userId || !text) return null;

        let rootId = null;
        if (parentId) {
            const parent = await this.getCommentById(parentId);
            if (!parent || parent.video_id !== String(videoId)) return null;
            rootId = parent.parent_id || parent.id;
        }

        const id = crypto.randomUUID();

        await col('comments').insertOne({
            id,
            user_id: String(userId),
            video_id: String(videoId),
            parent_id: rootId,
            content: text,
            report_id: null,
            created_at: new Date(),
        });

        const created = await this.getCommentDetail(id);
        if (!created) return null;

        // Binh luan goc luon co mang replies de frontend khong phai kiem tra null
        return created.parentId ? created : { ...created, replies: [] };
    }

    /* ===== REACTIONS (like / dislike): moi user chi 1 cam xuc tren 1 binh luan ===== */

    /**
     * @param {'like'|'unlike'|'dislike'|'undislike'} action
     * @returns null neu action sai hoac binh luan khong ton tai
     */
    async reactComment(commentId, userId, action) {
        if (!(await this.getCommentById(commentId))) return null;
        const filter = { comment_id: String(commentId), user_id: String(userId) };

        if (action === 'like' || action === 'dislike') {
            // Thay cho INSERT ... ON DUPLICATE KEY UPDATE (unique index comment_id + user_id)
            try {
                await col('action_comment').updateOne(
                    filter,
                    { $set: { action }, $setOnInsert: { id: crypto.randomUUID() } },
                    { upsert: true }
                );
            } catch (err) {
                // 2 request cung luc cung upsert -> 1 cai trung key, chi can cap nhat lai
                if (!isDuplicateKey(err)) throw err;
                await col('action_comment').updateOne(filter, { $set: { action } });
            }
        } else if (action === 'unlike' || action === 'undislike') {
            await col('action_comment').deleteMany({ ...filter, action: action.slice(2) });
        } else {
            return null;
        }
        return this.getReactionStats(commentId, userId);
    }

    async getReactionStats(commentId, userId) {
        const id = String(commentId);
        const [like, dislike, mine] = await Promise.all([
            col('action_comment').countDocuments({ comment_id: id, action: 'like' }),
            col('action_comment').countDocuments({ comment_id: id, action: 'dislike' }),
            userId
                ? col('action_comment').findOne({ comment_id: id, user_id: String(userId) }, { projection: { _id: 0, action: 1 } })
                : null,
        ]);
        return {
            commentId,
            like,
            dislike,
            userReaction: mine ? mine.action : null,
        };
    }

    async reportComment(commentId, userId, videoId, reason, detail) {
        const comment = await this.getCommentById(commentId);
        if (!comment) return null;

        const report = {
            id: crypto.randomUUID(),
            commentId,
            userId,
            videoId,
            reason,
            detail,
            createdAt: new Date(),
            status: 0,
        };

        await col('report_comment').insertOne({
            id: report.id,
            user_id: userId == null ? null : String(userId),
            comment_id: String(commentId),
            video_id: videoId == null ? null : String(videoId),
            reason: reason ?? null,
            detail: detail ?? null,
            created_at: report.createdAt,
            status: report.status,
        });

        return report;
    }
}
module.exports = CommentService;
