const crypto = require('crypto');
const { col, NO_ID, ignoreDuplicate, mapById } = require('../models/connectDB');
const TagServices = require('./TagServices');
const tagService = new TagServices();
const { storeUpload, removeStored } = require('../utils/fileStorage');
const { slugifyTitle } = require('../utils/slug');
const { tokenize, fuzzyScore, MIN_SCORE } = require('../utils/fuzzy');

const SEARCH_LIMIT = 100;

// ---------- helpers ----------

/**
 * Thay cho `JOIN USERS ON USERS.id = VIDEO.user_id`: gan username/avatar cua nguoi dang.
 * Giong INNER JOIN cu: video khong tim thay nguoi dang thi bi bo ra.
 */
async function joinUploaders(videos) {
    const users = await mapById('users', videos.map((v) => v.user_id), { username: 1, avatar: 1 });
    return videos
        .filter((v) => users.has(v.user_id))
        .map((v) => ({ ...v, username: users.get(v.user_id).username, avatar: users.get(v.user_id).avatar }));
}

/** Tim cac video dang hien thi theo danh sach id, kem thong tin nguoi dang */
async function findVisibleVideosByIds(videoIds) {
    if (!videoIds.length) return [];
    const rows = await col('videos').find({ id: { $in: videoIds }, status: 1 }, NO_ID).toArray();
    return joinUploaders(rows);
}

/**
 * Map a raw DB row to the nested video shape the front-end expects.
 */
function rowToVideo(row) {
    if (!row) return null;
    return {
        id: row.id,
        info: {
            title:       row.title       || '',
            slug:        row.slug        || '',
            subtitle:    row.subtitle    || '',
            // Mốc OP/ED để hiện nút bỏ qua: { op?: {start, end}, ep?: {start, end} }.
            // Không phải video nào cũng có, nên field này có thể không tồn tại -> null
            speciallist: row.speciallist || null,
            description: row.description || '',
            uploadedAt:  row.uploadAt    || null,
        },
        media: {
            src:   row.src       || '',
            thumb: row.thumbnail || '',
        },
        uploader: {
            user_id:     row.user_id,
            name:        row.username    || '',
            avatar:      row.avatar  || '',
        },
        stats: {
            like:    row.like    || 0,
            dislike: row.dislike || 0,
            view:    row.view    || 0,
        },
        tags:        [], // gắn sau bằng tagService.attachTags
        video_group: row.video_group || 'main',
        status:      row.status,
    };
}

/**
 * Fuzzy search theo tiêu đề và tag: bỏ dấu, chịu được gõ sai chính tả,
 * xếp kết quả theo điểm giống nhau (cao trước). Tối đa SEARCH_LIMIT video.
 * Chấm điểm trong Node nên chỉ lấy id/title/tag (projection nhỏ).
 */
async function fuzzySearchRows(keyword) {
    const queryTokens = tokenize(keyword);
    if (!queryTokens.length) return [];

    const scores = new Map(); // video id -> điểm
    const bump = (id, s) => { if (s > (scores.get(id) || 0)) scores.set(id, s); };

    const videos = await col('videos').find({ status: 1 }, { projection: { _id: 0, id: 1, title: 1 } }).toArray();
    for (const v of videos) {
        const s = fuzzyScore(queryTokens, v.title);
        if (s >= MIN_SCORE) bump(v.id, s);
    }

    // Khớp tag thì điểm thấp hơn khớp tiêu đề một chút
    const tagScores = new Map();
    const tags = await col('tags').find({}, { projection: { _id: 0, id: 1, name: 1, slug: 1 } }).toArray();
    for (const t of tags) {
        const s = Math.max(fuzzyScore(queryTokens, t.name), fuzzyScore(queryTokens, t.slug));
        if (s >= MIN_SCORE) tagScores.set(t.id, s * 0.9);
    }
    if (tagScores.size) {
        const visible = new Set(videos.map((v) => v.id));
        const links = await col('video_tags')
            .find({ tag_id: { $in: [...tagScores.keys()] } }, { projection: { _id: 0, video_id: 1, tag_id: 1 } })
            .toArray();
        for (const l of links) {
            if (visible.has(l.video_id)) bump(l.video_id, tagScores.get(l.tag_id));
        }
    }

    const ranked = [...scores.entries()].sort((a, b) => b[1] - a[1]).slice(0, SEARCH_LIMIT).map(([id]) => id);
    if (!ranked.length) return [];
    const rows = await col('videos').find({ id: { $in: ranked }, status: 1 }, NO_ID).toArray();
    const order = new Map(ranked.map((id, i) => [id, i]));
    return rows.sort((a, b) => order.get(a.id) - order.get(b.id));
}

function parseJSON(val, fallback) {
    if (!val) return fallback;
    try { return typeof val === 'string' ? JSON.parse(val) : val; }
    catch { return fallback; }
}

// ---------- VideoService class ----------
class VideoService {

    // ------------------------------------------------------------------
    // READ
    // ------------------------------------------------------------------

    /** Returns { Main: [...], Short: [...] } */
    async getAllVideos() {
        const rows = await joinUploaders(await col('videos').find({ status: 1 }, NO_ID).toArray());
        const videos = await tagService.attachTags(rows.map(rowToVideo));
        return {
            Main:  videos.filter(v => v.video_group === 'main'),
            Short: videos.filter(v => v.video_group === 'short'),
        };
    }

    /** Returns { Main: [...], Short: [...] } các video có gắn tag `tagId` */
    async getVideosByTag(tagId) {
        const links = await col('video_tags')
            .find({ tag_id: String(tagId) }, { projection: { _id: 0, video_id: 1 } })
            .toArray();
        const rows = await findVisibleVideosByIds(links.map((l) => l.video_id));
        const videos = await tagService.attachTags(rows.map(rowToVideo));
        return {
            Main:  videos.filter(v => v.video_group !== 'short'),
            Short: videos.filter(v => v.video_group === 'short'),
        };
    }

    /**
     * Tìm video theo tiêu đề hoặc tag (không phân biệt hoa thường).
     * q = "random" -> lấy ngẫu nhiên 3 video dài + 6 short (giữ hành vi của API cũ).
     * Returns { Main: [...], Short: [...] }
     */
    async searchVideos(q) {
        const keyword = String(q || '').trim();
        if (!keyword) return { Main: [], Short: [] };

        let rows;
        if (keyword.toLowerCase() === 'random') {
            const sample = (group, size) => col('videos').aggregate([
                { $match: { status: 1, video_group: group } },
                { $sample: { size } },
                { $project: { _id: 0 } },
            ]).toArray();
            rows = [...await sample('main', 3), ...await sample('short', 6)];
        } else {
            rows = await fuzzySearchRows(keyword);
        }

        const videos = await tagService.attachTags((await joinUploaders(rows)).map(rowToVideo));
        return {
            Main:  videos.filter(v => v.video_group !== 'short'),
            Short: videos.filter(v => v.video_group === 'short'),
        };
    }

    /** Get all videos uploaded by a specific user */
    async getAllVideosByUser(userId) {
        const rows = await col('videos').find({ user_id: String(userId), status: 1 }, NO_ID).toArray();
        return tagService.attachTags(rows.map(rowToVideo));
    }

    /**
     * Find a single video by id or slug.
     * @param {string} slug - optional slug search
     * @param {string} id    - optional id search
     */
    async getVideo(slug, id) {
        let filter = null;
        if (id) filter = { id: String(id) };
        else if (slug) filter = { slug: String(slug) };
        if (!filter) return null;

        const video = await col('videos').findOne(filter, NO_ID);
        if (!video) return null;
        const [row] = await joinUploaders([video]);
        if (!row) return null;

        // Thay cho COUNT(IF(ACTION_VIDEO.action = 'like', 1, NULL)) ... GROUP BY
        const [like, dislike] = await Promise.all([
            col('action_video').countDocuments({ video_id: row.id, action: 'like' }),
            col('action_video').countDocuments({ video_id: row.id, action: 'dislike' }),
        ]);
        return this.withTags(rowToVideo({ ...row, like, dislike }));
    }

    async withTags(video) {
        if (!video) return null;
        await tagService.attachTags([video]);
        return video;
    }

    /** Video dài đang hiển thị, sắp theo thứ tự thêm vào (thay cho thứ tự mặc định của MySQL) */
    async _mainVideos() {
        const rows = await col('videos')
            .find({ status: 1, video_group: 'main' }, { ...NO_ID, sort: { _id: 1 } })
            .toArray();
        return rows.map(rowToVideo);
    }

    /**
     * Chọn video liên quan nhất theo hướng `direction` (1 = next, -1 = prev).
     * Điểm: mỗi tag trùng +10, cùng người đăng +1. Bằng điểm thì lấy video gần nhất
     * theo thứ tự thêm vào (đi theo hướng), nên các video cùng chủ đề sẽ xoay vòng với nhau.
     * `exclude`: id video vừa xem, bỏ qua để không bị lặp A -> B -> A.
     */
    async _pickRelated(currentId, direction, exclude = []) {
        const videos = await this._mainVideos();
        if (!videos.length) return null;

        const idx = videos.findIndex(v => String(v.id) === String(currentId));
        const others = videos.filter(v => String(v.id) !== String(currentId));
        if (!others.length) return null;
        if (idx === -1) return others[Math.floor(Math.random() * others.length)];

        await tagService.attachTags(videos);
        const current = videos[idx];
        const tagSet = new Set(current.tags.map(t => t.slug));
        const score = v =>
            v.tags.filter(t => tagSet.has(t.slug)).length * 10 +
            (v.uploader.user_id === current.uploader.user_id ? 1 : 0);

        const pos = new Map(videos.map((v, i) => [String(v.id), i]));
        const dist = v => ((pos.get(String(v.id)) - idx) * direction + videos.length) % videos.length;

        // Xem hết cả rồi thì bỏ qua exclude
        const skip = new Set(exclude.map(String));
        const fresh = others.filter(v => !skip.has(String(v.id)));
        const candidates = fresh.length ? fresh : others;

        candidates.sort((a, b) => score(b) - score(a) || dist(a) - dist(b));
        return candidates[0];
    }

    /** Video dài tiếp theo, ưu tiên cùng chủ đề. Short có trang /shorts riêng nên bỏ qua. */
    async getNextVideo(currentId, exclude = []) {
        return this._pickRelated(currentId, 1, exclude);
    }

    /** Video dài trước đó, ưu tiên cùng chủ đề */
    async getPrevVideo(currentId, exclude = []) {
        return this._pickRelated(currentId, -1, exclude);
    }

    // ------------------------------------------------------------------
    // REACTIONS  (like / dislike)
    // ------------------------------------------------------------------

    /** Mỗi user chỉ 1 cảm xúc trên 1 video (unique index video_id + user_id) */
    async _setReaction(videoId, userId, action) {
        await ignoreDuplicate(col('action_video').updateOne(
            { video_id: String(videoId), user_id: String(userId) },
            { $set: { action }, $setOnInsert: { id: crypto.randomUUID() } },
            { upsert: true }
        ));
        return this.getVideo('', videoId);
    }

    async likeVideo(videoId, userId) {
        return this._setReaction(videoId, userId, 'like');
    }

    async dislikeVideo(videoId, userId) {
        return this._setReaction(videoId, userId, 'dislike');
    }

    async removeLike(videoId, userId) {
        await col('action_video').deleteMany({ video_id: String(videoId), user_id: String(userId), action: 'like' });
        return this.getVideo('', videoId);
    }

    async removeDislike(videoId, userId) {
        await col('action_video').deleteMany({ video_id: String(videoId), user_id: String(userId), action: 'dislike' });
        return this.getVideo('', videoId);
    }

    async getUserReaction(videoId, userId) {
        if (!videoId || !userId) return null;
        const row = await col('action_video').findOne(
            { video_id: String(videoId), user_id: String(userId) },
            { projection: { _id: 0, action: 1 } }
        );
        return row ? row.action : null;
    }


    // ------------------------------------------------------------------
    // VIEW COUNT
    // ------------------------------------------------------------------

    async incrementViewCount(videoId) {
        if (!videoId) return null;
        // $inc se loi neu view dang la null (du lieu cu), nen dung pipeline: view = (view ?? 0) + 1
        await col('videos').updateOne(
            { id: String(videoId) },
            [{ $set: { view: { $add: [{ $ifNull: ['$view', 0] }, 1] } } }]
        );
        return this.getVideo('', videoId);
    }

    // ------------------------------------------------------------------
    // UPLOAD
    // ------------------------------------------------------------------

    async uploadVideo(title, description, files, user, group = 'main', tags = []) {
        const id = crypto.randomUUID();
        const slug = slugifyTitle(title);
        const videoGroup = group === 'short' ? 'short' : 'main';
        // Local -> "/video/123.mp4", có Firebase -> URL Firebase Storage (xem utils/fileStorage.js)
        const src = files?.video?.[0] ? await storeUpload(files.video[0], 'video') : '';
        let thumb = '';
        try {
            thumb = files?.thumb?.[0] ? await storeUpload(files.thumb[0], 'thumb') : '';
        } catch (err) {
            removeStored(src);
            throw err;
        }

        // Thông tin người đăng (tên, avatar) lấy từ users qua user_id, like/dislike nằm ở action_video.
        // Ghi đủ mọi field (null nếu chưa có) để document giống hệt row MySQL cũ, trừ `speciallist`.
        await col('videos').insertOne({
            id,
            src,
            title,
            slug,
            subtitle: null,
            thumbnail: thumb,
            user_id: user?.id ? String(user.id) : null,
            view: 0,
            status: 1,
            // Truoc la DATE (chi co ngay), gio luu ca gio de sap xep "moi nhat" chinh xac hon
            uploadAt: new Date(),
            description: description || 'No description',
            video_group: videoGroup,
            // Không ghi `speciallist`: chỉ video có mốc OP/ED mới có field này
        });
        await tagService.setVideoTags(id, tags);

        return this.getVideo('', id);
    }

    // ------------------------------------------------------------------
    // LIBRARY  (library + value_in_library collections)
    // ------------------------------------------------------------------

    /** Lấy id thư viện mặc định của user, tạo mới nếu chưa có (user cũ). */
    async getDefaultLibraryId(user) {
        const row = await col('library').findOne(
            { user_id: String(user.id) },
            { projection: { _id: 0, id: 1 }, sort: { id: 1 } }
        );
        if (row) return row.id;

        const id = crypto.randomUUID();
        await col('library').insertOne({
            id,
            user_id: String(user.id),
            library_name: `Thư viện của ${user.username || ''}`.trim(),
        });
        return id;
    }

    /** id các thư viện của user (thay cho JOIN LIBRARY) */
    async _libraryIds(userId) {
        const libs = await col('library').find({ user_id: String(userId) }, { projection: { _id: 0, id: 1 } }).toArray();
        return libs.map((l) => l.id);
    }

    async addVideoToLibrary(user, videoId) {
        if (!user?.id || !videoId) return { success: false, reason: 'INVALID_INPUT' };

        const video = await col('videos').findOne({ id: String(videoId), status: 1 }, { projection: { _id: 1 } });
        if (!video) return { success: false, reason: 'VIDEO_NOT_FOUND' };

        const libraryId = await this.getDefaultLibraryId(user);
        // Đã có thì giữ nguyên (unique index library_id + video_id)
        await ignoreDuplicate(col('value_in_library').updateOne(
            { library_id: libraryId, video_id: String(videoId) },
            { $setOnInsert: { id: crypto.randomUUID(), createdAt: new Date() } },
            { upsert: true }
        ));
        // Bản ghi cũ (lưu trước khi có createdAt) -> bổ sung theo thời gian trong _id
        const row = await col('value_in_library').findOne({ library_id: libraryId, video_id: String(videoId) });
        if (row && !row.createdAt) {
            await col('value_in_library').updateOne({ _id: row._id }, { $set: { createdAt: row._id.getTimestamp() } });
        }
        return { success: true };
    }

    async removeVideoFromLibrary(user, videoId) {
        if (!user?.id || !videoId) return { success: false, reason: 'INVALID_INPUT' };
        const libraryIds = await this._libraryIds(user.id);
        await col('value_in_library').deleteMany({ library_id: { $in: libraryIds }, video_id: String(videoId) });
        return { success: true };
    }

    async isVideoInLibrary(user, videoId) {
        if (!user?.id || !videoId) return false;
        const libraryIds = await this._libraryIds(user.id);
        const row = await col('value_in_library').findOne(
            { library_id: { $in: libraryIds }, video_id: String(videoId) },
            { projection: { _id: 1 } }
        );
        return !!row;
    }

    /** Returns { Main: [...], Short: [...] } các video user đã lưu */
    async getLibraryVideos(user) {
        if (!user?.id) return { Main: [], Short: [] };
        const libraryIds = await this._libraryIds(user.id);
        // Sắp theo thời gian lưu để next/prev trong playlist ổn định.
        // Bản ghi cũ chưa có createdAt -> rơi về _id (ObjectId cũng tăng theo thời gian insert)
        const links = libraryIds.length
            ? await col('value_in_library')
                .find({ library_id: { $in: libraryIds } }, { projection: { _id: 1, video_id: 1, createdAt: 1 } })
                .sort({ createdAt: 1, _id: 1 })
                .toArray()
            : [];
        const videoIds = [...new Set(links.map((l) => l.video_id))];
        const order = new Map(videoIds.map((id, i) => [id, i]));
        const rows = (await findVisibleVideosByIds(videoIds))
            .sort((a, b) => order.get(a.id) - order.get(b.id));
        const videos = await tagService.attachTags(rows.map(rowToVideo));
        return {
            Main:  videos.filter(v => v.video_group !== 'short'),
            Short: videos.filter(v => v.video_group === 'short'),
        };
    }
}

module.exports = VideoService;
