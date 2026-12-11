const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const multer = require('multer');
const { storeUpload, removeStored } = require('./fileStorage');

// Multer ghi tạm vào server/uploads/<field>, storeImage() mới quyết định lưu local
// (/avatar/123.png, Servertest.js phục vụ) hay đẩy lên Firebase Storage (xem fileStorage.js)
const UPLOAD_DIR = path.join(__dirname, '../uploads');
const DEFAULT_AVATAR = '/default-avatar.png';
const MB = 1024 * 1024;

// Mỗi loại ảnh 1 thư mục + giới hạn dung lượng riêng
const IMAGE_FIELDS = {
    avatar: { maxSize: 2 * MB, label: 'Avatar' },
    banner: { maxSize: 5 * MB, label: 'Ảnh bìa' },
};
const ALLOWED_TYPES = {
    'image/jpeg': '.jpg',
    'image/png': '.png',
    'image/webp': '.webp',
    'image/gif': '.gif',
};

const storage = multer.diskStorage({
    destination: (req, file, cb) => {
        const dir = path.join(UPLOAD_DIR, file.fieldname);
        fs.mkdirSync(dir, { recursive: true });
        cb(null, dir);
    },
    // Không dùng tên/đuôi file người dùng gửi lên, chỉ lấy đuôi theo mimetype đã kiểm tra
    filename: (req, file, cb) => {
        cb(null, `${Date.now()}-${crypto.randomBytes(4).toString('hex')}${ALLOWED_TYPES[file.mimetype]}`);
    },
});

/** Danh sách file multer đã nhận (req.files dạng { field: [file] }) */
const uploadedFiles = (req) => Object.values(req.files || {}).flat();

/** Xoá mọi file vừa nhận trong request (khi request bị từ chối) */
function removeUploadedImages(req) {
    uploadedFiles(req).forEach((f) => fs.unlink(f.path, () => {}));
}

/**
 * Nhận các field ảnh (không bắt buộc) trong form multipart, vd. imageUpload(['avatar', 'banner']).
 * Request JSON thì multer bỏ qua nên route vẫn dùng như cũ.
 */
function imageUpload(fields) {
    const maxSize = Math.max(...fields.map((f) => IMAGE_FIELDS[f].maxSize));
    const upload = multer({
        storage,
        // Multer chỉ có 1 limit chung -> đặt theo field lớn nhất, kiểm tra từng field sau khi nhận
        limits: { fileSize: maxSize, files: fields.length },
        fileFilter: (req, file, cb) => {
            if (!ALLOWED_TYPES[file.mimetype]) {
                return cb(new Error(`${IMAGE_FIELDS[file.fieldname]?.label || 'Ảnh'} chỉ nhận JPG, PNG, WEBP hoặc GIF`));
            }
            cb(null, true);
        },
    }).fields(fields.map((name) => ({ name, maxCount: 1 })));

    return (req, res, next) => {
        upload(req, res, (err) => {
            if (err) {
                removeUploadedImages(req);
                if (err.code === 'LIMIT_FILE_SIZE') {
                    return res.status(413).json({ success: false, message: `Ảnh tối đa ${maxSize / MB}MB` });
                }
                if (err.code === 'LIMIT_UNEXPECTED_FILE') {
                    return res.status(400).json({ success: false, message: `Không nhận file ở field "${err.field}"` });
                }
                return res.status(400).json({ success: false, message: err.message || 'Upload ảnh lỗi' });
            }

            const tooBig = uploadedFiles(req).find((f) => f.size > IMAGE_FIELDS[f.fieldname].maxSize);
            if (tooBig) {
                removeUploadedImages(req);
                const { label, maxSize: limit } = IMAGE_FIELDS[tooBig.fieldname];
                return res.status(413).json({ success: false, message: `${label} tối đa ${limit / MB}MB` });
            }
            next();
        });
    };
}

/**
 * Lưu ảnh vừa nhận ở field `field` (local hoặc Firebase, xem fileStorage.js).
 * Chỉ gọi sau khi request đã hợp lệ, không thì ảnh bị đẩy lên rồi mới bị từ chối.
 * @returns {Promise<string|null>} đường dẫn/URL lưu vào DB, không có ảnh thì null
 */
async function storeImage(req, field) {
    const file = req.files?.[field]?.[0];
    return file ? storeUpload(file, field) : null;
}

/** Xoá ảnh cũ đã upload; ảnh mặc định, ảnh Google... nằm ngoài uploads/bucket nên được bỏ qua */
function removeStoredImage(url) {
    removeStored(url);
}

module.exports = {
    imageUpload,
    storeImage,
    removeUploadedImages,
    removeStoredImage,
    DEFAULT_AVATAR,
};
