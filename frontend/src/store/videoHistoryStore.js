import { create } from 'zustand'

const HISTORY_MAX = 50

/**
 * Hàng đợi video đã xem trong phiên (chỉ trong bộ nhớ, F5 là reset), hoạt động như back/forward của trình duyệt:
 *   queue  = [A, B, C], cursor trỏ vào video đang xem.
 *   prev   -> lùi cursor (không đổi thứ tự mảng). Đang ở đầu thì lấy video mới chèn vào đầu.
 *   next   -> tiến cursor. Đang ở cuối thì lấy video mới nối vào cuối.
 *   mở video khác (click link) -> bỏ phần phía sau cursor rồi nối video mới vào.
 * Mỗi phần tử: { id, slug }
 */
export const useVideoStore = create((set) => ({
  queue: [],
  cursor: -1,

  // Video đang mở bằng cách khác next/prev (click link, F5...)
  visit: (entry) => set((state) => {
    const id = String(entry.id)
    if (state.queue[state.cursor]?.id === id) return state
    const queue = [...state.queue.slice(0, state.cursor + 1), { id, slug: entry.slug }].slice(-HISTORY_MAX)
    return { queue, cursor: queue.length - 1 }
  }),

  // Đi tới vị trí có sẵn trong hàng đợi
  moveTo: (cursor) => set({ cursor }),

  // Next ở cuối hàng đợi: nối video mới vào cuối
  append: (entry) => set((state) => {
    const queue = [...state.queue, { id: String(entry.id), slug: entry.slug }].slice(-HISTORY_MAX)
    return { queue, cursor: queue.length - 1 }
  }),

  // Prev ở đầu hàng đợi: chèn video mới vào đầu
  prepend: (entry) => set((state) => ({
    queue: [{ id: String(entry.id), slug: entry.slug }, ...state.queue].slice(0, HISTORY_MAX),
    cursor: 0,
  })),

  clearHistory: () => set({ queue: [], cursor: -1 }),
}))
