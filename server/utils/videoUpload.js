const fs = require('fs');
const path = require('path');
const multer = require('multer');
const { removeStored } = require('./fileStorage');

// ====== Multer Configuration for Video and Thumbnail upload ======
// Dùng chung cho đăng video mới (controllers/video/videoCoreController.js) và Studio (controllers/StudioController.js).
// Lưu vào server/uploads chứ không phải public/: dev server của CRA theo dõi public/,
// có file mới là reload trang ngay giữa lúc upload nên FE không nhận được kết quả.
// Servertest.js phục vụ thư mục này ở /video và /thumb, src/setupProxy.js chuyển tiếp khi dev.
const UPLOAD_DIR = path.join(__dirname, '../uploads');
const storage = multer.diskStorage({
  destination: (req, file, cb) => {
    let destDir = '';
    if (file.fieldname === 'video') {
      destDir = path.join(UPLOAD_DIR, 'video');
    } else if (file.fieldname === 'thumb') {
      destDir = path.join(UPLOAD_DIR, 'thumb');
    } else {
      return cb(new Error('❌ Invalid field name'), null);
    }
    if (!fs.existsSync(destDir)) fs.mkdirSync(destDir, { recursive: true });
    cb(null, destDir);
  },
  filename: (req, file, cb) => {
    cb(null, Date.now() + path.extname(file.originalname));
  }
});
// Giới hạn dung lượng theo định dạng (FE cũng kiểm tra giống vậy trong AddVideo.js, Studio.js)
const MB = 1024 * 1024;
const MAX_VIDEO_SIZE = { short: 200 * MB, main: 2048 * MB };
const MAX_THUMB_SIZE = 5 * MB;

// Multer chỉ nhận 1 limit chung nên đặt theo mức lớn nhất (2GB), còn lại kiểm tra sau khi nhận file
// fieldSize: field `subtitles` (JSON phụ đề) có thể lớn hơn mức mặc định 1MB của multer
const upload = multer({ storage, limits: { fileSize: MAX_VIDEO_SIZE.main, fieldSize: 2 * MB } });

const removeUploadedFiles = (files) => {
  Object.values(files || {}).flat().forEach((f) => fs.unlink(f.path, () => {}));
};

const uploadFields = (req, res, next) => {
  upload.fields([
    { name: 'video', maxCount: 1 },
    { name: 'thumb', maxCount: 1 }
  ])(req, res, (err) => {
    if (!err) return next();
    removeUploadedFiles(req.files);
    if (err.code === 'LIMIT_FILE_SIZE')
      return res.status(413).json({ message: 'File quá lớn (video dài tối đa 2GB)' });
    return res.status(400).json({ message: err.message || 'Upload lỗi' });
  });
};

/**
 * Kiểm tra dung lượng file đã nhận. @returns {string|null} thông báo lỗi
 * @param {'short'|'main'} group
 */
function checkSizes(files, group) {
  if (files?.video?.[0] && files.video[0].size > MAX_VIDEO_SIZE[group]) {
    return group === 'short' ? 'Short tối đa 200MB' : 'Video dài tối đa 2GB';
  }
  if (files?.thumb?.[0] && files.thumb[0].size > MAX_THUMB_SIZE) return 'Thumbnail tối đa 5MB';
  return null;
}

/**
 * Xoá file cũ (uploads/ hoặc Firebase Storage) khi đã được thay bằng file mới.
 * @param {string} publicPath - giá trị lưu trong DB, vd. "/video/123.mp4" hoặc URL Firebase
 */
function removePublicFile(publicPath) {
  // File cũ nằm ở public/ (dữ liệu mẫu) hoặc link ngoài -> fileStorage bỏ qua
  removeStored(publicPath);
}

module.exports = { uploadFields, removeUploadedFiles, checkSizes, removePublicFile, MAX_VIDEO_SIZE, MAX_THUMB_SIZE };
