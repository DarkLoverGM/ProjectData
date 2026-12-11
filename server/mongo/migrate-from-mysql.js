// Chuyen toan bo du lieu tu MySQL (DB cu) sang MongoDB.
//   node server/mongo/migrate-from-mysql.js          -> dung lai neu collection dich da co du lieu
//   node server/mongo/migrate-from-mysql.js --drop   -> XOA collection dich roi chep lai tu dau
// Doc MySQL bang DB_HOST/DB_USER/DB_PASS/DB_NAME, ghi Mongo bang MONGO_URI (server/.env).
// MySQL chi bi DOC, khong bi sua gi.
const path = require('path');
require('dotenv').config({ path: path.join(__dirname, '../.env') });
const mysql = require('mysql2/promise');
const { client, col, ensureIndexes, MONGO_URI } = require('../models/connectDB');

// bang MySQL -> collection Mongo, kem cac field la id (ep ve chuoi cho chac)
const TABLES = [
  ['USERS', 'users', ['id']],
  ['VIDEO', 'videos', ['id', 'user_id']],
  ['TAG', 'tags', ['id']],
  ['VIDEO_TAG', 'video_tags', ['video_id', 'tag_id']],
  ['ACTION_VIDEO', 'action_video', ['id', 'user_id', 'video_id']],
  ['ACTION_COMMENT', 'action_comment', ['id', 'user_id', 'comment_id']],
  ['COMMENT', 'comments', ['id', 'user_id', 'video_id', 'parent_id', 'report_id']],
  ['FOLLOWERS', 'followers', ['id', 'follower_id', 'following_id']],
  ['BLOCKED_USERS', 'blocked_users', ['user_id', 'blocked_id']],
  ['LIBRARY', 'library', ['id', 'user_id']],
  ['VALUE_IN_LIBRARY', 'value_in_library', ['id', 'library_id', 'video_id']],
  ['NOTIFICATION', 'notifications', ['id', 'user_id']],
  ['REPORTS', 'reports', ['id', 'comment_id', 'reported_user', 'reporter']],
  ['REPORT_COMMENT', 'report_comment', ['id', 'user_id', 'comment_id', 'video_id']],
  ['USER_RESETPASS', 'user_resetpass', ['id', 'user_id']],
  ['EMAIL_VERIFICATION', 'email_verification', []],
  // LOGS khong chuyen: code hien tai ghi log vao server/data/log.json, khong doc bang nay
];

// 1 cap moc (giay) chi hop le khi ca 2 deu la so va end > start; cot cu hay de NULL hoac end = 0
function timeRange(start, end) {
  return Number.isFinite(start) && Number.isFinite(end) && end > start ? { start, end } : null;
}

function transform(table, row, idFields) {
  const doc = { ...row };
  for (const f of idFields) {
    if (doc[f] !== null && doc[f] !== undefined) doc[f] = String(doc[f]);
  }
  if (table === 'VIDEO') {
    // VIDEO.view co the NULL; de 0 cho dem luot xem/thong ke khong bi sai
    if (doc.view === null || doc.view === undefined) doc.view = 0;
    // Cot `type` cu da duoc thay bang tag (migrations/001_add_tags.sql)
    delete doc.type;
    // 4 cot start/end_op/ep_time -> 1 field `speciallist`, chi video nao co moc OP/ED moi co field nay
    const op = timeRange(doc.start_op_time, doc.end_op_time);
    const ep = timeRange(doc.start_ep_time, doc.end_ep_time);
    if (op || ep) doc.speciallist = { ...(op && { op }), ...(ep && { ep }) };
    delete doc.start_op_time;
    delete doc.end_op_time;
    delete doc.start_ep_time;
    delete doc.end_ep_time;
  }
  return doc;
}

let mysqlConn = null;

async function main() {
  const drop = process.argv.includes('--drop');

  mysqlConn = await mysql.createConnection({
    host: process.env.DB_HOST,
    user: process.env.DB_USER,
    password: process.env.DB_PASS,
    database: process.env.DB_NAME,
    // DATETIME -> Date theo gio local cua may (giong cach server cu doc/ghi)
    dateStrings: false,
  });
  await client.connect();
  console.log(`MySQL: ${process.env.DB_NAME}@${process.env.DB_HOST}  ->  MongoDB: ${MONGO_URI.replace(/\/\/[^@]*@/, '//***@')}`);

  // Kiem tra truoc, chua ghi gi: tranh chep 2 lan thanh du lieu trung
  if (!drop) {
    for (const [, name] of TABLES) {
      const n = await col(name).estimatedDocumentCount();
      if (n > 0) {
        throw new Error(`Collection "${name}" da co ${n} document. Chay lai voi --drop neu muon xoa va chep lai.`);
      }
    }
  } else {
    for (const [, name] of TABLES) await col(name).deleteMany({});
  }

  // Tao unique index TRUOC khi chep: ban ghi trung (neu MySQL co) se bi bo qua thay vi lam hong index
  await ensureIndexes();

  for (const [table, name, idFields] of TABLES) {
    let rows;
    try {
      [rows] = await mysqlConn.query(`SELECT * FROM \`${table}\``);
    } catch (err) {
      if (err.code === 'ER_NO_SUCH_TABLE') {
        console.warn(`- ${table}: khong co bang nay trong MySQL, bo qua`);
        continue;
      }
      throw err;
    }
    if (!rows.length) {
      console.log(`- ${table} -> ${name}: 0 dong`);
      continue;
    }

    const docs = rows.map((r) => transform(table, r, idFields));
    let inserted = 0;
    let duplicates = 0;
    try {
      const res = await col(name).insertMany(docs, { ordered: false });
      inserted = res.insertedCount;
    } catch (err) {
      // ordered:false -> van chep het cac dong khac, chi bo nhung dong trung unique index
      const writeErrors = err.writeErrors ? [].concat(err.writeErrors) : [];
      if (!writeErrors.length || writeErrors.some((e) => e.code !== 11000)) throw err;
      inserted = err.result?.insertedCount ?? docs.length - writeErrors.length;
      duplicates = writeErrors.length;
    }
    console.log(`- ${table} -> ${name}: ${inserted}/${rows.length} dong${duplicates ? ` (bo ${duplicates} dong trung)` : ''}`);
  }

  console.log('Xong.');
}

main()
  .catch((err) => {
    console.error('Migrate loi:', err.message);
    process.exitCode = 1;
  })
  // Dong ca 2 ket noi ke ca khi loi, neu khong process se treo mai khong thoat
  .finally(() => Promise.all([client.close(), mysqlConn && mysqlConn.end()]));
