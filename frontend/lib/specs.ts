import type { ProductSpecs, SpecField, SpecValue } from './types';

/** Giá trị đang nhập trong form (luôn là chuỗi; boolean là 'true' / 'false') */
export type SpecDraft = Record<string, string>;

/** Hiển thị giá trị thông số kèm đơn vị: 6.7 -> "6,7 inch", true -> "Có" */
export function formatSpecValue(field: SpecField, value: SpecValue): string {
  if (field.type === 'boolean') return value ? 'Có' : 'Không';
  if (typeof value === 'number') {
    const n = value.toLocaleString('vi-VN');
    return field.unit ? `${n} ${field.unit}` : n;
  }
  return String(value);
}

/** Bỏ ô trống trước khi gửi lên server (server tự ép kiểu và kiểm tra) */
export function specDraftToPayload(
  fields: SpecField[],
  draft: SpecDraft,
): ProductSpecs {
  const out: ProductSpecs = {};
  for (const f of fields) {
    const v = draft[f.key]?.trim();
    if (!v) continue;
    out[f.key] = f.type === 'boolean' ? v === 'true' : v;
  }
  return out;
}
