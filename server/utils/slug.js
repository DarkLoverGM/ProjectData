// Slug cua video nam trong URL /watch/:slug/:id, nen chi duoc chua a-z, 0-9 va dau "-".
// Truoc day chi thay khoang trang bang "-" -> tieu de co "#" hay "?" lam vo link
// ("/watch/edit-#1/<id>": trinh duyet coi "#1/<id>" la fragment, route mat :id).
const MAX_SLUG_LENGTH = 80;

/** "Chó hài hước #1?" -> "cho-hai-huoc-1". Khong con ky tu nao dung duoc thi tra "video". */
function slugifyTitle(title) {
  const slug = String(title || '')
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'D')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, MAX_SLUG_LENGTH)
    .replace(/-+$/, '');
  return slug || 'video';
}

module.exports = { slugifyTitle };
