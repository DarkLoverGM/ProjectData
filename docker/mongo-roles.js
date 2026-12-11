// =============================================================================
// Phan quyen MongoDB theo vai tro (least privilege). Chay lai bao nhieu lan cung duoc.
// Goi tu docker/mongo-entrypoint.sh ngay sau khi mongod --auth san sang (ket noi localhost).
//
// Voi moi database <db> (video_db, live_db):
//   <db>_read    find, list collection / index, thong ke
//   <db>_write   insert, update
//   <db>_delete  remove - CHI tren collection khai bao trong DELETABLE ben duoi
//   <db>_owner   tao collection / index (khong co drop collection, drop database, remove)
//
// User:
//   video_app / live_app           = read + write + delete cua DB minh (service dung)
//   video_db_owner / live_db_owner = owner (service dung luc khoi dong de tao index)
//   yt_readonly (admin)            = read ca 2 DB (debug, bao cao)
//   root (admin)                   = chi dung khi can cuu ho
// =============================================================================

const env = process.env;
function need(name) {
  const v = env[name];
  if (!v) throw new Error(`[mongo-roles] Thieu bien moi truong ${name}`);
  return v;
}

// Collection duoc phep xoa (khop voi code hien tai). Collection khong co ten o day: khong ai xoa duoc.
const DELETABLE = {
  video_db: ['videos', 'comments', 'action_video', 'action_comment', 'video_tags', 'subtitles',
             'video_messages', 'library', 'value_in_library', 'report_comment'],
  live_db: [],
};

const admin = db.getSiblingDB('admin');
const rootUser = need('MONGO_ROOT_USER');
const rootPw = need('MONGO_ROOT_PASSWORD');

// 1) Dang nhap root; chua co user nao -> localhost exception cho phep tao root dau tien
let authed = false;
try { authed = admin.auth(rootUser, rootPw).ok === 1; } catch (e) { authed = false; }
if (!authed) {
  admin.createUser({ user: rootUser, pwd: rootPw, roles: ['root'] });
  admin.auth(rootUser, rootPw);
  print(`[mongo-roles] Da tao user root '${rootUser}'`);
} else {
  admin.updateUser(rootUser, { pwd: rootPw });
}

function upsertRole(dbName, role, privileges, roles) {
  const d = db.getSiblingDB(dbName);
  if (d.getRole(role)) d.updateRole(role, { privileges, roles: roles || [] });
  else d.createRole({ role, privileges, roles: roles || [] });
}

function upsertUser(dbName, user, pwd, roles) {
  const d = db.getSiblingDB(dbName);
  if (d.getUser(user)) d.updateUser(user, { pwd, roles });
  else d.createUser({ user, pwd, roles });
}

const SERVICES = [
  { db: 'video_db', app: 'video_app', appPw: need('VIDEO_DB_APP_PASSWORD'), ownerPw: need('VIDEO_DB_OWNER_PASSWORD') },
  { db: 'live_db', app: 'live_app', appPw: need('LIVE_DB_APP_PASSWORD'), ownerPw: need('LIVE_DB_OWNER_PASSWORD') },
];

for (const s of SERVICES) {
  const all = { db: s.db, collection: '' };
  upsertRole(s.db, `${s.db}_read`, [
    { resource: all, actions: ['find', 'listCollections', 'listIndexes', 'collStats', 'dbStats'] },
  ]);
  upsertRole(s.db, `${s.db}_write`, [
    // createCollection: insert vao collection chua ton tai se tu tao collection
    { resource: all, actions: ['insert', 'update', 'createCollection'] },
  ]);
  upsertRole(s.db, `${s.db}_delete`,
    DELETABLE[s.db].map((c) => ({ resource: { db: s.db, collection: c }, actions: ['remove'] })));
  upsertRole(s.db, `${s.db}_owner`, [
    { resource: all, actions: ['createCollection', 'createIndex', 'dropIndex', 'collMod',
                               'listCollections', 'listIndexes', 'find', 'collStats', 'dbStats'] },
  ]);

  upsertUser(s.db, s.app, s.appPw, [`${s.db}_read`, `${s.db}_write`, `${s.db}_delete`]);
  upsertUser(s.db, `${s.db}_owner`, s.ownerPw, [`${s.db}_owner`]);
}

upsertUser('admin', 'yt_readonly', need('MONGO_READONLY_PASSWORD'),
  SERVICES.map((s) => ({ role: `${s.db}_read`, db: s.db })));

print(`[mongo-roles] OK: ${SERVICES.map((s) => s.db).join(', ')}; delete chi tren ${JSON.stringify(DELETABLE)}`);
