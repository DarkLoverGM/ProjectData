// Don du lieu "mo coi": document tro toi user / video / binh luan da bi xoa tay khoi DB.
// MongoDB khong co ON DELETE CASCADE nhu MySQL nen xoa 1 user trong Compass/mongosh thi
// video, binh luan, follow... cua user do van con. Xoa qua trang admin thi khong bi (AdminServices.deleteUser).
//   node server/mongo/cleanup-orphans.js           -> chi liet ke, KHONG xoa gi
//   node server/mongo/cleanup-orphans.js --apply   -> xoa that
const { client, col } = require('../models/connectDB');
const AdminServices = require('../services/AdminServices');

// Cac field tro toi users.id
const USER_REFS = [
  ['videos', 'user_id'],
  ['comments', 'user_id'],
  ['action_video', 'user_id'],
  ['action_comment', 'user_id'],
  ['followers', 'follower_id'],
  ['followers', 'following_id'],
  ['blocked_users', 'user_id'],
  ['blocked_users', 'blocked_id'],
  ['library', 'user_id'],
  ['notifications', 'user_id'],
  ['reports', 'reporter'],
  ['reports', 'reported_user'],
  ['report_comment', 'user_id'],
  ['user_resetpass', 'user_id'],
];

// Cac field tro toi videos.id
const VIDEO_REFS = [
  ['comments', 'video_id'],
  ['action_video', 'video_id'],
  ['video_tags', 'video_id'],
  ['subtitles', 'video_id'],
  ['video_messages', 'video_id'],
  ['value_in_library', 'video_id'],
  ['report_comment', 'video_id'],
];

// Gia tri cua field `field` trong `name` khong co trong `existing` (bo qua null: vd. video khong co nguoi dang)
async function missingRefs(refs, existing) {
  const missing = new Set();
  for (const [name, field] of refs) {
    for (const value of await col(name).distinct(field)) {
      if (value != null && value !== '' && !existing.has(String(value))) missing.add(String(value));
    }
  }
  return [...missing];
}

async function report(title, refs, ids) {
  console.log(`\n${title}: ${ids.length}`);
  if (!ids.length) return;
  console.log(`  ${ids.slice(0, 10).join(', ')}${ids.length > 10 ? ', ...' : ''}`);
  for (const [name, field] of refs) {
    const n = await col(name).countDocuments({ [field]: { $in: ids } });
    if (n) console.log(`  ${name}.${field}: ${n}`);
  }
}

async function main() {
  await client.connect();
  const apply = process.argv.includes('--apply');
  const admin = new AdminServices();

  const userIds = new Set((await col('users').distinct('id')).map(String));
  const deadUsers = await missingRefs(USER_REFS, userIds);
  await report('User da bi xoa nhung con du lieu', USER_REFS, deadUsers);

  // Video cua user da xoa cung se bi xoa o buoc tren, nen chi tinh video tu ban dau da mat
  const videoIds = new Set((await col('videos').distinct('id')).map(String));
  const deadVideos = await missingRefs(VIDEO_REFS, videoIds);
  await report('Video da bi xoa nhung con du lieu', VIDEO_REFS, deadVideos);

  const commentIds = new Set((await col('comments').distinct('id')).map(String));
  const deadComments = await missingRefs([['comments', 'parent_id'], ['action_comment', 'comment_id']], commentIds);
  const libraryIds = new Set((await col('library').distinct('id')).map(String));
  const deadLibraries = await missingRefs([['value_in_library', 'library_id']], libraryIds);
  console.log(`\nReply / like cua binh luan da xoa: ${deadComments.length} binh luan`);
  console.log(`Muc thu vien cua thu vien da xoa: ${deadLibraries.length} thu vien`);

  if (!apply) {
    console.log('\nChua xoa gi. Chay lai voi --apply de xoa.');
    return;
  }

  for (const id of deadUsers) await admin.purgeUserData(id);
  await admin.deleteVideos(deadVideos);
  // Reply mo coi -> xoa ca cay reply ben duoi
  await admin._deleteCommentTrees(await col('comments').distinct('id', { parent_id: { $in: deadComments } }));
  await col('action_comment').deleteMany({ comment_id: { $in: deadComments } });
  await col('value_in_library').deleteMany({ library_id: { $in: deadLibraries } });
  console.log('\nDa xoa xong.');
}

main()
  .catch((err) => {
    console.error(err);
    process.exitCode = 1;
  })
  .finally(() => client.close());
