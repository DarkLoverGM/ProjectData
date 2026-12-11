// Seed ~66 video demo (kem kenh, tag, like/dislike) dung lai 4 file co san trong uploads/video.
//   npm run db:seed:videos              -> them/cap nhat du lieu seed, chay lai bao nhieu lan cung khong bi trung
//   npm run db:seed:videos -- --remove  -> xoa toan bo du lieu do script nay tao ra (video, user, tag link, like, thumbnail)
//
// De du lieu nhat quan:
// - Moi kenh chi dang 1 chu de, gan voi dung 1 file video nguon -> tieu de / mo ta / tag khop noi dung.
// - Thumbnail cat tu chinh video nguon (moi video 1 moc thoi gian khac nhau) bang ffmpeg.
// - Video danh so (#1, #2...) duoc dang theo dung thu tu thoi gian; kenh tao truoc video dau tien.
// - View tang theo tuoi video; like/dislike la row that trong action_video (~2-6% view).
// - Random dung PRNG co seed co dinh -> chay lai ra dung du lieu cu.
// Mat khau cac tai khoan seed: 123456
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');
const { client, col, ensureIndexes, MONGO_URI } = require('../models/connectDB');
const { slugifyTag } = require('../services/TagServices');
const { slugifyTitle } = require('../utils/slug');

const PASSWORD_123456 = '$2b$10$Loy0TxdhoRMRArdjIftFDO8QjgLK1/Sy85yqfMcPVvfIriNq4uuOe';
const UPLOADS = path.join(__dirname, '../uploads');
const DAY = 24 * 60 * 60 * 1000;

// Id co dinh, nhan dien duoc bang prefix -> --remove xoa chinh xac
const CHANNEL_PREFIX = '00000000-0000-0000-0001-';
const VIEWER_PREFIX = '00000000-0000-0000-0002-';
const VIDEO_PREFIX = '00000000-0000-0000-0003-';
const seedId = (prefix, n) => prefix + String(n).padStart(12, '0');
const SEED_FILE_PREFIX = 'seed-';

// Moc "bay gio" co dinh theo ngay chay -> trong 1 ngay chay lai van ra dung ngay cu
const NOW = new Date(new Date().toISOString().slice(0, 10) + 'T12:00:00Z').getTime();

// ---------- PRNG (mulberry32) ----------
function mulberry32(seed) {
  return () => {
    seed |= 0; seed = (seed + 0x6d2b79f5) | 0;
    let t = Math.imul(seed ^ (seed >>> 15), 1 | seed);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}
const rand = mulberry32(20261026);
const between = (min, max) => min + rand() * (max - min);
const intBetween = (min, max) => Math.floor(between(min, max + 1));
const pick = (arr) => arr[Math.floor(rand() * arr.length)];
function shuffle(arr) {
  const a = [...arr];
  for (let i = a.length - 1; i > 0; i--) {
    const j = Math.floor(rand() * (i + 1));
    [a[i], a[j]] = [a[j], a[i]];
  }
  return a;
}

// ---------- Kenh + noi dung theo chu de ----------
const CHANNELS = [
  {
    n: 1,
    username: 'Doggo Daily',
    email: 'doggo.daily@seed.local',
    src: '/video/1792735994857.mp4', // meme cho, 640x360, 66s
    avatarAt: 5,
    thumbUntil: 64, // tu 64.4s la man hinh den ket thuc video
    tags: ['meme', 'funny', 'hài', 'dog', 'chó'],
    titles: [
      'Dog Memes Daily #1', 'Dog Memes Daily #2', 'Dog Memes Daily #3', 'Dog Memes Daily #4',
      'Dog Memes Daily #5', 'Dog Memes Daily #6', 'Dog Memes Daily #7', 'Dog Memes Daily #8',
      'Chó hài hước tổng hợp #1', 'Chó hài hước tổng hợp #2', 'Chó hài hước tổng hợp #3', 'Chó hài hước tổng hợp #4',
      'Try Not To Laugh - Dog Edition', 'Try Not To Laugh - Dog Edition 2',
      'Dog meme phông xanh', 'Dog Memes cười không nhặt được mồm', 'Dog Memes xả stress cuối tuần',
      'Cún cưng và những pha xử lý cồng kềnh', 'Dog Memes nhưng càng lúc càng lầy',
      'Dog Memes xem trước khi ngủ', 'Top Dog Memes trên TikTok', 'Dog Memes huyền thoại',
    ],
    describe: (t) => `${t} - 1 phút toàn meme cún lầy lội. Xem xong nhớ like và follow kênh để không bỏ lỡ tập sau nha 🐶`,
  },
  {
    n: 2,
    username: 'NTE Việt Nam',
    email: 'nte.vietnam@seed.local',
    src: '/video/1792990005340.webm', // Zankou preview, 1280x720, 15s
    avatarAt: 7,
    tags: ['game', 'anime', 'neverness to everness', 'zankou', 'trailer'],
    titles: [
      'Zankou Edit #1', 'Zankou Edit #2', 'Zankou Edit #3', 'Zankou Edit #4', 'Zankou Edit #5', 'Zankou Edit #6',
      'NTE Clip ngắn #1', 'NTE Clip ngắn #2', 'NTE Clip ngắn #3', 'NTE Clip ngắn #4',
      'Zankou | Neverness to Everness Character Preview', 'Neverness to Everness - Zankou Teaser',
      'Zankou dưới trăng máu', 'Ngắm Zankou 15 giây', 'Zankou Showcase 720p',
      'Neverness to Everness - Hình nền động Zankou', 'Zankou cánh hoa hồng', 'Zankou x Huyết nguyệt',
      'Neverness to Everness đẹp cỡ nào?', 'Zankou - nhân vật đáng mong chờ nhất NTE', 'NTE Preview: Zankou',
      'Zankou Wallpaper Engine',
    ],
    describe: (t) => `${t} - đoạn preview ngắn về Zankou trong Neverness to Everness. Kênh tổng hợp tin tức và clip NTE tiếng Việt.`,
  },
  {
    n: 3,
    username: 'Wuwa Clips',
    email: 'wuwa.clips@seed.local',
    src: '/video/1792990056951.mp4', // Phrolova Crimson Bloom, 3840x2160, 25s
    avatarAt: 12,
    tags: ['game', 'anime', 'wuthering waves', 'phrolova', '4k'],
    titles: [
      'Phrolova Live Wallpaper 4K #1', 'Phrolova Live Wallpaper 4K #2', 'Phrolova Live Wallpaper 4K #3',
      'Phrolova Live Wallpaper 4K #4', 'Phrolova Live Wallpaper 4K #5',
      'Phrolova Edit #1', 'Phrolova Edit #2', 'Phrolova Edit #3', 'Phrolova Edit #4',
      'Phrolova Crimson Bloom 4K', 'Wuthering Waves - Phrolova hoa bỉ ngạn', 'Phrolova giữa vườn hoa đỏ',
      'Wuthering Waves - Phrolova Showcase 4K', 'Phrolova 4K không che', 'Phrolova - Crimson Bloom (Loop)',
      'Wuwa: Phrolova đẹp đến nghẹt thở', 'Phrolova 25 giây chữa lành', 'Phrolova Wallpaper Engine 4K',
      'Wuthering Waves - Phrolova Teaser', 'Phrolova Crimson Bloom (bản đầy đủ)', 'Phrolova Edit - Bỉ ngạn',
      'Wuwa Clips: Phrolova',
    ],
    describe: (t) => `${t} - Phrolova trong Wuthering Waves, chất lượng 4K. Thích thì lưu vào thư viện để làm hình nền nhé.`,
  },
];

const VIEWER_NAMES = [
  'minh.tran', 'thao_nguyen', 'hoanglong99', 'baongoc', 'kenzie.vn', 'quanghuy',
  'lananh_2k', 'tuan.pham', 'mai.chi', 'ducanh.gamer', 'phuonglinh', 'khoa.le',
  // Them nguoi xem de so like theo dung ti le view (truoc chi co 12 nguoi -> like bi chan o ~14)
  ...['an', 'binh', 'chau', 'dung', 'giang', 'hai', 'hieu', 'hung', 'huong', 'khanh', 'linh', 'loan',
    'my', 'nam', 'ngan', 'nhi', 'phat', 'phong', 'quan', 'quynh', 'son', 'tam', 'thanh', 'trang']
    .flatMap((name, i) => [`${name}.${['le', 'vo', 'do', 'bui'][i % 4]}`, `${name}${90 + (i % 10)}`]),
];

// ---------- media ----------
function probeDuration(file) {
  const out = execFileSync('ffprobe', ['-v', 'error', '-show_entries', 'format=duration', '-of', 'csv=p=0', file]);
  return parseFloat(String(out));
}

// Cat 1 frame tu video lam anh (thumbnail 16:9 hoac avatar vuong). Da co file thi bo qua.
function extractFrame(videoFile, atSec, outFile, filter) {
  if (fs.existsSync(outFile)) return;
  fs.mkdirSync(path.dirname(outFile), { recursive: true });
  execFileSync('ffmpeg', ['-v', 'error', '-y', '-ss', atSec.toFixed(2), '-i', videoFile,
    '-frames:v', '1', '-vf', filter, '-q:v', '3', outFile]);
}
const THUMB_FILTER = 'scale=1280:720:force_original_aspect_ratio=decrease,pad=1280:720:(ow-iw)/2:(oh-ih)/2';
const AVATAR_FILTER = 'crop=min(iw\\,ih):min(iw\\,ih),scale=256:256';

// ---------- build ----------
function buildData() {
  const users = [];
  const videos = [];

  const viewers = VIEWER_NAMES.map((username, i) => ({
    id: seedId(VIEWER_PREFIX, i + 1),
    username,
    email: `${username.replace(/[^a-z0-9]/g, '')}@seed.local`,
    password: PASSWORD_123456,
    role: 'user',
    avatar: '/default-avatar.png',
    banner: null,
    created_at: new Date(NOW - intBetween(200, 400) * DAY),
  }));

  // Ngay dang cua tung kenh: rai deu trong 150 ngay qua, sap xep tang dan de so thu tu dung
  let videoNo = 0;
  for (const ch of CHANNELS) {
    const channelId = seedId(CHANNEL_PREFIX, ch.n);
    const srcFile = path.join(UPLOADS, ch.src);
    if (!fs.existsSync(srcFile)) throw new Error(`Thieu file nguon ${srcFile}`);
    const duration = Math.min(probeDuration(srcFile), ch.thumbUntil ?? Infinity);

    const dates = ch.titles
      .map(() => NOW - between(1, 150) * DAY)
      .sort((a, b) => a - b);
    const titlesByDate = interleaveSeries(ch.titles);

    const avatarRel = `/avatar/${SEED_FILE_PREFIX}channel-${ch.n}.jpg`;
    extractFrame(srcFile, ch.avatarAt, path.join(UPLOADS, avatarRel), AVATAR_FILTER);
    users.push({
      id: channelId,
      username: ch.username,
      email: ch.email,
      password: PASSWORD_123456,
      role: 'user',
      avatar: avatarRel,
      banner: null,
      created_at: new Date(dates[0] - intBetween(10, 60) * DAY),
    });

    titlesByDate.forEach((title, i) => {
      videoNo += 1;
      const uploadAt = new Date(dates[i]);
      // Moi video 1 moc thumbnail khac nhau, tranh 0.5s dau/cuoi (hay bi den)
      const at = 0.5 + ((i + 0.5) / titlesByDate.length) * (duration - 1);
      const thumbRel = `/thumb/${SEED_FILE_PREFIX}${String(videoNo).padStart(3, '0')}.jpg`;
      extractFrame(srcFile, at, path.join(UPLOADS, thumbRel), THUMB_FILTER);

      const ageDays = (NOW - uploadAt.getTime()) / DAY;
      const popularity = between(0.4, 1.8);
      const view = Math.max(5, Math.round((15 + ageDays * 2.2) * popularity));

      videos.push({
        id: seedId(VIDEO_PREFIX, videoNo),
        src: ch.src,
        title,
        slug: slugifyTitle(title), // cung cong thuc voi VideoServices.uploadVideo
        subtitle: null,
        thumbnail: thumbRel,
        user_id: channelId,
        view,
        status: 1,
        uploadAt,
        description: ch.describe(title),
        video_group: 'main',
        _tags: pickTags(ch.tags),
      });
    });
  }

  users.push(...viewers);
  return { users, videos, viewers };
}

// Tra ve title theo thu tu ngay dang: cac series (#n) giu thu tu tang dan, xen ke voi title le
function interleaveSeries(titles) {
  const numbered = titles.filter((t) => /#\d+$/.test(t));
  const loose = titles.filter((t) => !/#\d+$/.test(t));
  const series = new Map();
  for (const t of numbered) {
    const key = t.replace(/\s*#\d+$/, '');
    if (!series.has(key)) series.set(key, []);
    series.get(key).push(t);
  }
  for (const list of series.values()) list.sort((a, b) => +a.match(/\d+$/)[0] - +b.match(/\d+$/)[0]);

  // Rai tung title le va tung series vao cac slot, lay theo ti le con lai -> phan bo deu
  const queues = [...series.values(), ...loose.map((t) => [t])];
  const result = [];
  while (result.length < titles.length) {
    const remaining = queues.filter((q) => q.length);
    const total = remaining.reduce((s, q) => s + q.length, 0);
    let r = rand() * total;
    const q = remaining.find((x) => (r -= x.length) < 0) || remaining[remaining.length - 1];
    result.push(q.shift());
  }
  return result;
}

// Tag chu de luon co (2 tag cuoi la ten game/nhan vat...) + vai tag chung ngau nhien
function pickTags(themeTags) {
  return themeTags.filter((_, i) => i >= themeTags.length - 3 || rand() < 0.6);
}

// Like/dislike: chon ngau nhien trong cac tai khoan seed (tru chinh kenh dang video)
function buildReactions(videos, users) {
  const rows = [];
  for (const v of videos) {
    const pool = shuffle(users.filter((u) => u.id !== v.user_id && u.created_at < v.uploadAt));
    const likes = Math.min(pool.length, Math.round(v.view * between(0.02, 0.06)));
    const dislikes = Math.min(pool.length - likes, rand() < 0.35 ? intBetween(1, 2) : 0);
    pool.slice(0, likes + dislikes).forEach((u, i) => {
      rows.push({
        id: `${v.id}:${u.id}`,
        video_id: v.id,
        user_id: u.id,
        action: i < likes ? 'like' : 'dislike',
      });
    });
  }
  return rows;
}

// ---------- write ----------
async function upsertTags(names) {
  const bySlug = new Map();
  for (const name of new Set(names)) {
    const slug = slugifyTag(name);
    await col('tags').updateOne(
      { slug },
      { $setOnInsert: { id: `seed-tag-${slug}`, name, slug, created_at: new Date(NOW) } },
      { upsert: true }
    );
    bySlug.set(name, (await col('tags').findOne({ slug }, { projection: { _id: 0, id: 1 } })).id);
  }
  return bySlug;
}

async function seed() {
  const { users, videos } = buildData();

  // Slug trung voi video that da co -> doi tieu de trong CHANNELS, khong ghi de
  const clash = await col('videos').findOne({
    slug: { $in: videos.map((v) => v.slug) },
    id: { $not: { $regex: `^${VIDEO_PREFIX}` } },
  }, { projection: { _id: 0, slug: 1 } });
  if (clash) throw new Error(`Slug "${clash.slug}" da co o video khac, hay doi tieu de seed`);

  for (const u of users) {
    await col('users').replaceOne({ id: u.id }, u, { upsert: true });
    await col('library').updateOne(
      { user_id: u.id },
      { $setOnInsert: { id: `seed-lib-${u.id}`, user_id: u.id, library_name: `Thư viện của ${u.username}` } },
      { upsert: true }
    );
  }
  console.log(`- users: ${users.length} (3 kenh + ${users.length - 3} nguoi xem)`);

  const admin = await col('users').findOne({ role: 'admin' }, { projection: { _id: 0, id: 1, username: 1 } });
  const tagIds = await upsertTags(videos.flatMap((v) => v._tags));

  // Them theo thu tu ngay dang: _mainVideos() sap theo _id (thu tu insert)
  const ordered = [...videos].sort((a, b) => a.uploadAt - b.uploadAt);
  for (const { _tags, ...v } of ordered) {
    const doc = {
      ...v,
      // Da duyet -> khong lam ngap hang doi "Cho duyet" cua admin
      moderation: {
        state: 'approved', rules: [], note: '', at_time: null,
        by: admin?.id ?? null, by_name: admin?.username ?? null,
        at: new Date(v.uploadAt.getTime() + intBetween(1, 12) * 60 * 60 * 1000),
      },
    };
    await col('videos').replaceOne({ id: v.id }, doc, { upsert: true });
    await col('video_tags').deleteMany({ video_id: v.id });
    await col('video_tags').insertMany(_tags.map((t) => ({ video_id: v.id, tag_id: tagIds.get(t) })));
  }
  console.log(`- videos: ${videos.length}`);

  const reactions = buildReactions(videos, users);
  await col('action_video').deleteMany({ video_id: { $regex: `^${VIDEO_PREFIX}` } });
  await col('action_video').insertMany(reactions);
  const likeCount = reactions.filter((r) => r.action === 'like').length;
  console.log(`- action_video: ${likeCount} like, ${reactions.length - likeCount} dislike`);
}

async function remove() {
  const videoFilter = { $regex: `^${VIDEO_PREFIX}` };
  const userFilter = { $regex: `^(${CHANNEL_PREFIX}|${VIEWER_PREFIX})` };
  const ids = (await col('videos').find({ id: videoFilter }, { projection: { _id: 0, id: 1 } }).toArray()).map((v) => v.id);
  const commentIds = (await col('comments').find({ video_id: { $in: ids } }, { projection: { _id: 0, id: 1 } }).toArray()).map((c) => c.id);

  const results = await Promise.all([
    col('videos').deleteMany({ id: videoFilter }),
    col('video_tags').deleteMany({ video_id: videoFilter }),
    col('action_video').deleteMany({ $or: [{ video_id: videoFilter }, { user_id: userFilter }] }),
    col('comments').deleteMany({ $or: [{ video_id: videoFilter }, { user_id: userFilter }] }),
    col('action_comment').deleteMany({ $or: [{ comment_id: { $in: commentIds } }, { user_id: userFilter }] }),
    col('value_in_library').deleteMany({ video_id: videoFilter }),
    col('library').deleteMany({ user_id: userFilter }),
    col('followers').deleteMany({ $or: [{ follower_id: userFilter }, { following_id: userFilter }] }),
    col('users').deleteMany({ id: userFilter }),
  ]);
  // Tag do seed tao ma khong con video nao dung thi xoa luon
  const usedTagIds = await col('video_tags').distinct('tag_id');
  await col('tags').deleteMany({ id: { $regex: '^seed-tag-', $nin: usedTagIds } });

  for (const dir of ['thumb', 'avatar']) {
    const full = path.join(UPLOADS, dir);
    if (!fs.existsSync(full)) continue;
    for (const f of fs.readdirSync(full)) if (f.startsWith(SEED_FILE_PREFIX)) fs.unlinkSync(path.join(full, f));
  }
  console.log(`Da xoa ${results[0].deletedCount} video, ${results[8].deletedCount} user seed.`);
}

async function main() {
  await client.connect();
  console.log(`MongoDB: ${MONGO_URI.replace(/\/\/[^@]*@/, '//***@')}`);
  await ensureIndexes();
  if (process.argv.includes('--remove')) await remove();
  else await seed();
  console.log('Xong.');
}

main()
  .catch((err) => {
    console.error('Seed video loi:', err.message);
    process.exitCode = 1;
  })
  .finally(() => client.close());
