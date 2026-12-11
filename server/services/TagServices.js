const crypto = require('crypto');
const { col, escapeRegex } = require('../models/connectDB');

// ORDER BY TAG.name cua MySQL khong phan biet hoa thuong -> sap theo ten viet thuong.
// (Khong dung collation cho ca aggregate vi nhu vay Mongo se khong dung duoc index cua id/video_id)
const byName = (field = '$name') => ({ $addFields: { _nameKey: { $toLower: field } } });

const MAX_TAGS_PER_VIDEO = 10;
const MAX_TAG_LENGTH = 30;

/** "Hành Động" -> "hanh-dong". Slug dùng để so trùng tag và làm URL. */
function slugifyTag(name) {
    return String(name || '')
        .normalize('NFD')
        .replace(/[̀-ͯ]/g, '')
        .replace(/đ/g, 'd')
        .replace(/Đ/g, 'D')
        .toLowerCase()
        .replace(/[^a-z0-9]+/g, '-')
        .replace(/^-+|-+$/g, '')
        .slice(0, 40);
}

/**
 * Nhận tag từ client (mảng, chuỗi JSON hoặc chuỗi cách nhau bởi dấu phẩy),
 * trả về [{ name, slug }] đã bỏ trùng, bỏ rỗng, tối đa MAX_TAGS_PER_VIDEO.
 */
function normalizeTags(input) {
    let list = input;
    if (typeof list === 'string') {
        try {
            list = JSON.parse(list);
        } catch {
            list = list.split(',');
        }
    }
    if (!Array.isArray(list)) return [];

    const seen = new Set();
    const result = [];
    for (const raw of list) {
        const name = String(raw || '').replace(/^#+/, '').replace(/\s+/g, ' ').trim().slice(0, MAX_TAG_LENGTH);
        const slug = slugifyTag(name);
        if (!slug || seen.has(slug)) continue;
        seen.add(slug);
        result.push({ name, slug });
        if (result.length >= MAX_TAGS_PER_VIDEO) break;
    }
    return result;
}

class TagService {
    /** Ghi đè toàn bộ tag của video; tag chưa có thì tạo mới. */
    async setVideoTags(videoId, input) {
        videoId = String(videoId);
        const tags = normalizeTags(input);
        await col('video_tags').deleteMany({ video_id: videoId });
        if (!tags.length) return [];

        // Slug trùng thì giữ tag cũ (unique index slug), thay cho INSERT IGNORE
        await col('tags').bulkWrite(
            tags.map((t) => ({
                updateOne: {
                    filter: { slug: t.slug },
                    update: { $setOnInsert: { id: crypto.randomUUID(), name: t.name, slug: t.slug, created_at: new Date() } },
                    upsert: true,
                },
            })),
            { ordered: false }
        ).catch((err) => {
            // 2 video cùng tạo 1 tag mới cùng lúc -> 1 cái trùng key, tag đã có nên bỏ qua
            if (err.code !== 11000 && !(err.writeErrors || []).every((e) => e.code === 11000)) throw err;
        });

        const rows = await col('tags')
            .find({ slug: { $in: tags.map((t) => t.slug) } }, { projection: { _id: 0, id: 1 } })
            .toArray();
        await col('video_tags').bulkWrite(
            rows.map((r) => ({
                updateOne: {
                    filter: { video_id: videoId, tag_id: r.id },
                    update: { $setOnInsert: { video_id: videoId, tag_id: r.id } },
                    upsert: true,
                },
            })),
            { ordered: false }
        );
        return this.getTagsByVideoIds([videoId]).then((map) => map[videoId] || []);
    }

    /** Trả về { [videoId]: [{ name, slug }] } */
    async getTagsByVideoIds(videoIds) {
        if (!videoIds.length) return {};
        const rows = await col('video_tags').aggregate([
            { $match: { video_id: { $in: videoIds.map(String) } } },
            { $lookup: { from: 'tags', localField: 'tag_id', foreignField: 'id', as: 'tag' } },
            { $unwind: '$tag' }, // bỏ link tới tag không còn tồn tại (như INNER JOIN)
            { $project: { _id: 0, video_id: 1, name: '$tag.name', slug: '$tag.slug' } },
            byName(),
            { $sort: { _nameKey: 1 } },
        ]).toArray();
        const map = {};
        for (const r of rows) {
            (map[r.video_id] = map[r.video_id] || []).push({ name: r.name, slug: r.slug });
        }
        return map;
    }

    /** Gắn mảng `tags` vào từng video (sửa trực tiếp và trả về chính mảng đó) */
    async attachTags(videos) {
        const list = videos.filter(Boolean);
        const map = await this.getTagsByVideoIds(list.map((v) => v.id));
        list.forEach((v) => { v.tags = map[v.id] || []; });
        return videos;
    }

    async getTagBySlug(slug) {
        const s = slugifyTag(slug);
        if (!s) return null;
        return col('tags').findOne({ slug: s }, { projection: { _id: 0, id: 1, name: 1, slug: 1 } });
    }

    /** Tag được dùng nhiều nhất (chỉ tính video đang hiển thị) */
    async getPopularTags(limit = 20) {
        return col('video_tags').aggregate([
            { $lookup: { from: 'videos', localField: 'video_id', foreignField: 'id', as: 'video' } },
            { $match: { 'video.status': 1 } },
            { $group: { _id: '$tag_id', count: { $sum: 1 } } },
            { $lookup: { from: 'tags', localField: '_id', foreignField: 'id', as: 'tag' } },
            { $unwind: '$tag' },
            { $project: { _id: 0, name: '$tag.name', slug: '$tag.slug', count: 1 } },
            byName(),
            { $sort: { count: -1, _nameKey: 1 } },
            { $limit: Math.max(parseInt(limit, 10) || 20, 1) },
            { $project: { _nameKey: 0 } },
        ]).toArray();
    }

    /** Gợi ý khi đang gõ tag: khớp đầu slug, tag dùng nhiều xếp trước */
    async suggestTags(text, limit = 8) {
        const slug = slugifyTag(text);
        if (!slug) return [];
        return col('tags').aggregate([
            { $match: { slug: { $regex: `^${escapeRegex(slug)}` } } }, // thay cho LIKE 'slug%'
            { $lookup: { from: 'video_tags', localField: 'id', foreignField: 'tag_id', as: 'links' } },
            { $project: { _id: 0, name: 1, slug: 1, count: { $size: '$links' } } },
            byName(),
            { $sort: { count: -1, _nameKey: 1 } },
            { $limit: Math.max(parseInt(limit, 10) || 8, 1) },
            { $project: { _nameKey: 0 } },
        ]).toArray();
    }
}

module.exports = TagService;
module.exports.slugifyTag = slugifyTag;
module.exports.normalizeTags = normalizeTags;
module.exports.MAX_TAGS_PER_VIDEO = MAX_TAGS_PER_VIDEO;
module.exports.MAX_TAG_LENGTH = MAX_TAG_LENGTH;
