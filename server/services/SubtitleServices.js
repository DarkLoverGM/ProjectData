const { col, NO_ID } = require('../models/connectDB');

// Ngôn ngữ phụ đề được hỗ trợ (thứ tự này là thứ tự hiện trong player / trang soạn)
const SUBTITLE_LANGS = {
    vi: 'Tiếng Việt',
    en: 'English',
};

const MAX_CUES = 5000;      // ~ video 3-4 tiếng
const MAX_TEXT_LENGTH = 500;

/**
 * Kiểm tra + chuẩn hoá danh sách dòng phụ đề do client gửi lên.
 * @param {Array<{start: number, end: number, text: string}>} cues thời gian tính bằng giây
 * @returns {{ cues?: Array, error?: string }} cues đã sắp theo thời gian bắt đầu
 */
function normalizeCues(cues) {
    if (!Array.isArray(cues)) return { error: 'Dữ liệu phụ đề không hợp lệ' };
    if (cues.length > MAX_CUES) return { error: `Tối đa ${MAX_CUES} dòng phụ đề` };

    const result = [];
    for (let i = 0; i < cues.length; i++) {
        const start = Number(cues[i]?.start);
        const end = Number(cues[i]?.end);
        const text = String(cues[i]?.text ?? '').trim();
        if (!text) continue; // dòng trống: bỏ qua thay vì báo lỗi
        if (!Number.isFinite(start) || !Number.isFinite(end) || start < 0 || end <= start) {
            return { error: `Dòng ${i + 1}: thời gian kết thúc phải lớn hơn thời gian bắt đầu` };
        }
        if (text.length > MAX_TEXT_LENGTH) {
            return { error: `Dòng ${i + 1}: tối đa ${MAX_TEXT_LENGTH} ký tự` };
        }
        // Làm tròn tới mili giây cho gọn DB
        result.push({ start: Math.round(start * 1000) / 1000, end: Math.round(end * 1000) / 1000, text });
    }
    result.sort((a, b) => a.start - b.start || a.end - b.end);
    return { cues: result };
}

class SubtitleServices {

    /** @returns {Promise<Array<{ lang, label, cues, updated_at }>>} theo thứ tự SUBTITLE_LANGS */
    async getSubtitles(videoId) {
        const docs = await col('subtitles').find({ video_id: String(videoId) }, NO_ID).toArray();
        return Object.keys(SUBTITLE_LANGS)
            .map((lang) => docs.find((d) => d.lang === lang))
            .filter(Boolean)
            .map((d) => ({ lang: d.lang, label: SUBTITLE_LANGS[d.lang], cues: d.cues, updated_at: d.updated_at }));
    }

    /**
     * Ghi đè phụ đề 1 ngôn ngữ. Danh sách rỗng = xoá phụ đề ngôn ngữ đó.
     * @returns {{ success: boolean, status?: number, message?: string, count?: number }}
     */
    async saveSubtitles(videoId, lang, cues, userId) {
        if (!SUBTITLE_LANGS[lang]) return { success: false, status: 400, message: 'Ngôn ngữ không được hỗ trợ' };

        const normalized = normalizeCues(cues);
        if (normalized.error) return { success: false, status: 400, message: normalized.error };

        if (!normalized.cues.length) {
            await this.deleteSubtitles(videoId, lang);
            return { success: true, count: 0 };
        }

        await col('subtitles').updateOne(
            { video_id: String(videoId), lang },
            {
                $set: { cues: normalized.cues, updated_at: new Date(), updated_by: String(userId) },
                $setOnInsert: { video_id: String(videoId), lang },
            },
            { upsert: true }
        );
        return { success: true, count: normalized.cues.length };
    }

    async deleteSubtitles(videoId, lang) {
        await col('subtitles').deleteOne({ video_id: String(videoId), lang });
    }

    /**
     * Chỉ người đăng video hoặc admin được sửa phụ đề.
     * @returns {Promise<'ok'|'not_found'|'forbidden'>}
     */
    async checkEditPermission(videoId, user) {
        const video = await col('videos').findOne({ id: String(videoId) }, { projection: { _id: 0, user_id: 1 } });
        if (!video) return 'not_found';
        if (user?.role === 'admin') return 'ok';
        // Thiếu id ở 1 trong 2 phía thì không cho (tránh String(undefined) === String(undefined))
        if (user?.id != null && video.user_id != null && String(video.user_id) === String(user.id)) return 'ok';
        return 'forbidden';
    }
}

module.exports = SubtitleServices;
module.exports.SUBTITLE_LANGS = SUBTITLE_LANGS;
