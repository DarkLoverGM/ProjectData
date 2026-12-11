// Ket noi MongoDB (thay cho pool mysql2 truoc day).
// Moi bang MySQL cu = 1 collection cung ten (chu thuong), ten field giu nguyen nhu cot cu.
// Khoa chinh van la field `id` (chuoi UUID) -> frontend khong phai doi gi.
// `_id` (ObjectId) cua Mongo khong dung toi, moi query deu bo no di bang NO_ID.
const path = require('path');
const { MongoClient } = require('mongodb');
require('dotenv').config({ path: path.join(__dirname, '../.env') });

// Dung 127.0.0.1 thay vi localhost: Node 17+ co the hieu localhost la ::1 (IPv6),
// trong khi mongod mac dinh chi nghe 127.0.0.1 -> ECONNREFUSED
const MONGO_URI = process.env.MONGO_URI || `mongodb://127.0.0.1:27017/${process.env.DB_NAME || 'YT'}`;

// Driver tu ket noi o lan query dau tien, khong can await connect() truoc
const client = new MongoClient(MONGO_URI, { maxPoolSize: 10 });
const db = client.db();

const col = (name) => db.collection(name);

// Bo `_id` khoi ket qua de du lieu tra ve giong het row MySQL cu
const NO_ID = { projection: { _id: 0 } };

// MySQL (utf8mb4_general_ci) so sanh chuoi KHONG phan biet hoa/thuong, Mongo thi co.
// Dung collation nay cho email/username de "User1@Test.local" van dang nhap duoc nhu cu.
const CI = { locale: 'en', strength: 2 };

const isDuplicateKey = (err) => err && err.code === 11000;

// Tuong duong INSERT IGNORE: trung unique index thi bo qua, loi khac van nem ra
async function ignoreDuplicate(promise) {
  try {
    return await promise;
  } catch (err) {
    if (isDuplicateKey(err)) return null;
    throw err;
  }
}

// Escape chuoi nguoi dung nhap truoc khi dua vao $regex (thay cho LIKE '%...%')
const escapeRegex = (s) => String(s).replace(/[.*+?^${}()|[\]\\]/g, '\\$&');

// Thay cho subquery (SELECT COUNT(*) ... WHERE field = x): dem 1 lan cho nhieu gia tri.
// @returns {Map<value, number>}
async function countBy(name, field, values, extraFilter = {}) {
  if (!values.length) return new Map();
  const rows = await col(name).aggregate([
    { $match: { ...extraFilter, [field]: { $in: values } } },
    { $group: { _id: `$${field}`, n: { $sum: 1 } } },
  ]).toArray();
  return new Map(rows.map((r) => [r._id, r.n]));
}

// Tim nhieu ban ghi theo `id` (thay cho JOIN). @returns {Map<id, doc>}
async function mapById(name, ids, projection = {}) {
  const unique = [...new Set(ids.filter((x) => x != null))];
  if (!unique.length) return new Map();
  const docs = await col(name)
    .find({ id: { $in: unique } }, { projection: { _id: 0, id: 1, ...projection } })
    .toArray();
  return new Map(docs.map((d) => [d.id, d]));
}

// Thay cho PRIMARY KEY / UNIQUE KEY / INDEX cua MySQL.
// Unique index la thu giu cho INSERT IGNORE / ON DUPLICATE KEY khong tao ban ghi trung.
const INDEXES = {
  users: [
    [{ id: 1 }, { unique: true }],
    [{ banned_until: 1 }, { sparse: true }],
    [{ email: 1 }, { collation: CI }],
    [{ username: 1 }, { collation: CI }],
    // Chỉ user đăng nhập Google mới có google_id -> partial để user thường không bị coi là trùng
    [{ google_id: 1 }, { unique: true, partialFilterExpression: { google_id: { $type: 'string' } } }],
  ],
  videos: [
    [{ id: 1 }, { unique: true }],
    [{ slug: 1 }],
    [{ user_id: 1 }],
    [{ status: 1, video_group: 1 }],
    // Hàng đợi "Cần phản hồi" của admin
    [{ 'appeal.pending': 1 }, { sparse: true }],
  ],
  tags: [
    [{ id: 1 }, { unique: true }],
    [{ slug: 1 }, { unique: true }],
  ],
  video_tags: [
    [{ video_id: 1, tag_id: 1 }, { unique: true }],
    [{ tag_id: 1 }],
  ],
  action_video: [
    [{ id: 1 }, { unique: true }],
    [{ video_id: 1, user_id: 1 }, { unique: true }],
  ],
  action_comment: [
    [{ id: 1 }, { unique: true }],
    [{ comment_id: 1, user_id: 1 }, { unique: true }],
    [{ user_id: 1 }],
  ],
  comments: [
    [{ id: 1 }, { unique: true }],
    [{ video_id: 1, created_at: 1 }],
    [{ parent_id: 1 }],
  ],
  followers: [
    [{ id: 1 }, { unique: true }],
    [{ follower_id: 1, following_id: 1 }, { unique: true }],
    [{ following_id: 1 }],
  ],
  blocked_users: [
    [{ user_id: 1, blocked_id: 1 }, { unique: true }],
    [{ blocked_id: 1 }],
  ],
  library: [
    [{ id: 1 }, { unique: true }],
    [{ user_id: 1 }],
  ],
  value_in_library: [
    [{ id: 1 }, { unique: true }],
    [{ library_id: 1, video_id: 1 }, { unique: true }],
  ],
  notifications: [
    [{ id: 1 }, { unique: true }],
    [{ user_id: 1, created_at: -1 }],
  ],
  // FCM token cua tung trinh duyet (server/utils/push.js)
  push_tokens: [
    [{ token: 1 }, { unique: true }],
    [{ user_id: 1 }],
  ],
  reports: [
    [{ id: 1 }, { unique: true }],
    [{ reporter: 1, reported_user: 1, status: 1 }],
    [{ status: 1, created_at: -1 }],
  ],
  report_comment: [
    [{ id: 1 }, { unique: true }],
    [{ status: 1, created_at: -1 }],
    [{ comment_id: 1 }],
  ],
  user_resetpass: [
    [{ id: 1 }, { unique: true }],
    [{ user_id: 1, createAt: -1 }],
  ],
  // Mỗi video tối đa 1 bản phụ đề cho mỗi ngôn ngữ (xem services/SubtitleServices.js)
  subtitles: [
    [{ video_id: 1, lang: 1 }, { unique: true }],
  ],
  email_verification: [
    [{ email: 1 }, { unique: true }],
  ],
  // Trao đổi giữa người đăng và admin về 1 video (services/VideoMessageServices.js)
  video_messages: [
    [{ video_id: 1, created_at: 1 }],
  ],
  // Nhật ký thao tác của admin (services/AdminServices.js)
  admin_audit: [
    [{ created_at: -1 }],
    [{ target_id: 1, created_at: -1 }],
  ],
};

// Goi 1 lan khi khoi dong server (va trong script migrate/seed). Chay lai nhieu lan khong sao.
async function ensureIndexes() {
  for (const [name, specs] of Object.entries(INDEXES)) {
    for (const [keys, options = {}] of specs) {
      try {
        await col(name).createIndex(keys, options);
      } catch (err) {
        // Khong lam sap server: thuong la do du lieu cu dang bi trung, xem MONGODB.md
        console.error(`[mongo] Khong tao duoc index ${name} ${JSON.stringify(keys)}:`, err.message);
      }
    }
  }
}

module.exports = {
  client, db, col, NO_ID, CI, MONGO_URI,
  isDuplicateKey, ignoreDuplicate, escapeRegex, countBy, mapById, ensureIndexes,
};
