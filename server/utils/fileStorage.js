const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
require('dotenv').config({ path: path.join(__dirname, '../.env') });
const { getFirebaseApp } = require('./firebase');

// Nơi lưu file người dùng đăng (video, thumbnail, avatar, ảnh bìa).
// - Có cấu hình Firebase (FIREBASE_STORAGE_BUCKET + service account) -> đẩy lên Firebase Storage,
//   DB lưu URL đầy đủ https://firebasestorage.googleapis.com/... nên deploy không cần mang theo uploads/.
// - Không có -> giữ nguyên như cũ: file nằm ở server/uploads, DB lưu "/video/123.mp4", Servertest.js phục vụ.
// Multer vẫn ghi file tạm vào uploads/ trước (xem videoUpload.js, imageUpload.js), lưu xong mới xoá bản tạm.
const UPLOAD_DIR = path.join(__dirname, '../uploads');
const FOLDERS = ['video', 'thumb', 'avatar', 'banner'];

const BUCKET = process.env.FIREBASE_STORAGE_BUCKET;

let bucket = null;
if (BUCKET) {
    const app = getFirebaseApp();
    if (app) {
        const { getStorage } = require('firebase-admin/storage');
        bucket = getStorage(app).bucket(BUCKET);
        console.log(`[storage] Lưu file lên Firebase Storage (${BUCKET})`);
    } else {
        console.warn('[storage] Có FIREBASE_STORAGE_BUCKET nhưng thiếu service account -> lưu local ở server/uploads');
    }
}

const isRemote = () => bucket !== null;

// URL tải kèm token: đọc được mà không cần mở public bucket hay sửa Security Rules
const downloadUrl = (objectPath, token) =>
    `https://firebasestorage.googleapis.com/v0/b/${BUCKET}/o/${encodeURIComponent(objectPath)}?alt=media&token=${token}`;

/**
 * Lưu file multer vừa nhận vào `folder`. @returns {Promise<string>} đường dẫn/URL để lưu vào DB
 * @param {{ path: string, filename: string, mimetype: string }} file
 * @param {'video'|'thumb'|'avatar'|'banner'} folder
 */
async function storeUpload(file, folder) {
    if (!bucket) return `/${folder}/${file.filename}`;

    const objectPath = `${folder}/${file.filename}`;
    const token = crypto.randomUUID();
    try {
        await bucket.upload(file.path, {
            destination: objectPath,
            // File > 5MB tự dùng resumable upload, video 2GB vẫn được
            metadata: {
                contentType: file.mimetype,
                cacheControl: 'public, max-age=86400',
                metadata: { firebaseStorageDownloadTokens: token },
            },
        });
    } finally {
        fs.unlink(file.path, () => {});
    }
    return downloadUrl(objectPath, token);
}

/** Đường dẫn object trong bucket của URL do storeUpload trả về, không phải thì null */
function objectPathOf(url) {
    const prefix = `https://firebasestorage.googleapis.com/v0/b/${BUCKET}/o/`;
    if (!BUCKET || !url.startsWith(prefix)) return null;
    return decodeURIComponent(url.slice(prefix.length).split('?')[0]);
}

/**
 * Xoá file đã lưu (khi bị thay bằng file mới). Chỉ đụng tới file trong uploads/<folder> hoặc bucket của mình,
 * bỏ qua ảnh mặc định, dữ liệu mẫu ở public/ và link ngoài.
 * @param {string} url - giá trị đang lưu trong DB
 */
async function removeStored(url) {
    url = String(url || '');
    const local = new RegExp(`^/(${FOLDERS.join('|')})/([\\w.-]+)$`).exec(url);
    if (local) {
        fs.unlink(path.join(UPLOAD_DIR, local[1], local[2]), () => {});
        return;
    }
    const objectPath = bucket && objectPathOf(url);
    if (!objectPath || !FOLDERS.includes(objectPath.split('/')[0])) return;
    try {
        await bucket.file(objectPath).delete({ ignoreNotFound: true });
    } catch (err) {
        console.error(`[storage] Không xoá được ${objectPath}:`, err.message);
    }
}

module.exports = { storeUpload, removeStored, isRemote, UPLOAD_DIR };
