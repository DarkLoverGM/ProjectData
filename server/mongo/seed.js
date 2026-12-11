// Tao index + tai khoan test cho MongoDB (thay cho server/database.sql).
//   node server/mongo/seed.js           -> chi them/cap nhat du lieu seed, KHONG dong vao du lieu khac
//   node server/mongo/seed.js --reset   -> XOA TOAN BO database roi seed lai (mat het du lieu!)
// Mat khau tat ca tai khoan: 123456
const { client, db, col, ensureIndexes, ignoreDuplicate, MONGO_URI } = require('../models/connectDB');

const PASSWORD_123456 = '$2b$10$Loy0TxdhoRMRArdjIftFDO8QjgLK1/Sy85yqfMcPVvfIriNq4uuOe';
const ADMIN = '00000000-0000-0000-0000-000000000001';
const USER1 = '00000000-0000-0000-0000-000000000002';
const USER2 = '00000000-0000-0000-0000-000000000003';

const SEED = {
  users: [
    { id: ADMIN, username: 'admin', email: 'admin@test.local', password: PASSWORD_123456, role: 'admin', avatar: '/default-avatar.png', banner: null },
    { id: USER1, username: 'user1', email: 'user1@test.local', password: PASSWORD_123456, role: 'user', avatar: '/default-avatar.png', banner: null },
    { id: USER2, username: 'user2', email: 'user2@test.local', password: PASSWORD_123456, role: 'user', avatar: '/default-avatar.png', banner: null },
  ],
  library: [
    { id: 'seed-lib-1', user_id: ADMIN, library_name: 'Thư viện của admin' },
    { id: 'seed-lib-2', user_id: USER1, library_name: 'Thư viện của user1' },
    { id: 'seed-lib-3', user_id: USER2, library_name: 'Thư viện của user2' },
  ],
  // user1 va user2 follow admin (de test thong bao video moi)
  followers: [
    { id: 'seed-follow-1', follower_id: USER1, following_id: ADMIN },
    { id: 'seed-follow-2', follower_id: USER2, following_id: ADMIN },
  ],
};

async function main() {
  await client.connect();
  console.log(`MongoDB: ${MONGO_URI.replace(/\/\/[^@]*@/, '//***@')}`);

  if (process.argv.includes('--reset')) {
    await db.dropDatabase();
    console.log('Da xoa toan bo database.');
  }

  await ensureIndexes();

  for (const [name, docs] of Object.entries(SEED)) {
    for (const doc of docs) {
      // ignoreDuplicate: vd. user1 da tu follow admin tu truoc (khac id) thi giu ban cu
      await ignoreDuplicate(col(name).replaceOne({ id: doc.id }, doc, { upsert: true }));
    }
    console.log(`- ${name}: ${docs.length} document`);
  }
  console.log('Xong. Dang nhap: admin@test.local / 123456');
}

main()
  .catch((err) => {
    console.error('Seed loi:', err.message);
    process.exitCode = 1;
  })
  .finally(() => client.close());
