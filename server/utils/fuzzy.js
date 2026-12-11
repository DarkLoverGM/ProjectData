// Fuzzy search don gian, khong can thu vien ngoai.
// Bo dau tieng Viet + chia thanh tu, roi cham diem tung tu cua query voi tu gan nhat trong text:
//   khop hoan toan 1, khop dau tu 0.9, nam trong tu 0.75, sai chinh ta (Levenshtein) 0.5 -> 0.8.
// -> "hai huoc" khop "Hài hước", "meo con" khop "Mèo con dễ thương", "dong vatt" khop "động vật".

const MIN_SCORE = 0.5;

/** "Chó HÀI hước #1" -> ["cho", "hai", "huoc", "1"] */
function tokenize(text) {
  return String(text || '')
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'D')
    .toLowerCase()
    .split(/[^a-z0-9]+/)
    .filter(Boolean);
}

// So loi chinh ta cho phep theo do dai tu: tu ngan phai go dung.
function maxTypos(len) {
  if (len <= 3) return 0;
  if (len <= 6) return 1;
  return 2;
}

/** Khoang cach Levenshtein, dung som (tra max + 1) khi chac chan vuot qua `max`. */
function levenshtein(a, b, max) {
  if (Math.abs(a.length - b.length) > max) return max + 1;
  let prev = Array.from({ length: b.length + 1 }, (_, j) => j);
  for (let i = 1; i <= a.length; i++) {
    const cur = [i];
    let rowMin = i;
    for (let j = 1; j <= b.length; j++) {
      const cost = a[i - 1] === b[j - 1] ? 0 : 1;
      cur[j] = Math.min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost);
      if (cur[j] < rowMin) rowMin = cur[j];
    }
    if (rowMin > max) return max + 1;
    prev = cur;
  }
  return prev[b.length];
}

function tokenScore(q, word) {
  if (q === word) return 1;
  if (word.startsWith(q)) return 0.9;
  if (q.length >= 3 && word.includes(q)) return 0.75;
  const max = maxTypos(q.length);
  if (max === 0) return 0;
  const d = levenshtein(q, word, max);
  return d <= max ? 0.8 - (d - 1) * 0.3 : 0;
}

/**
 * Diem 0..1 cua `text` voi query da tokenize. Trung binh diem tot nhat cua tung tu trong query,
 * nen query nhieu tu ma chi khop 1 tu se bi diem thap.
 */
function fuzzyScore(queryTokens, text) {
  if (!queryTokens.length) return 0;
  const words = tokenize(text);
  if (!words.length) return 0;
  let total = 0;
  for (const q of queryTokens) {
    let best = 0;
    for (const w of words) {
      const s = tokenScore(q, w);
      if (s > best) best = s;
      if (best === 1) break;
    }
    total += best;
  }
  return total / queryTokens.length;
}

module.exports = { tokenize, fuzzyScore, MIN_SCORE };
