import { create } from 'zustand';
import type { AxiosError } from 'axios';
import { toast } from 'sonner';
import { api } from '@/lib/api';
import { Product } from '@/lib/types';

export interface CartItem {
  productId: string;
  name: string;
  slug: string;
  price: number;
  image?: string | null;
  stock: number;
  quantity: number;
}

/**
 * - guest: chưa đăng nhập, giỏ chỉ nằm trong localStorage.
 * - server: đã đăng nhập, giỏ trên server là nguồn chính; store chỉ giữ bản sao để hiển thị,
 *   không ghi localStorage.
 */
type CartMode = 'guest' | 'server';

interface CartState {
  items: CartItem[];
  mode: CartMode;
  /** Đã tải xong giỏ (guest: đọc localStorage; server: nhận phản hồi đầu tiên) */
  loaded: boolean;
  initialize: () => void;
  /** Gọi khi đăng nhập (hoặc mở trang với phiên đăng nhập sẵn có) */
  enterServerMode: () => Promise<void>;
  /** Gọi khi đăng xuất */
  leaveServerMode: () => void;
  /** Tải lại giỏ từ server (giá, tồn kho mới nhất) */
  refresh: () => Promise<void>;
  /** Giỏ do server đẩy về qua WebSocket */
  applyServerCart: (items: CartItem[]) => void;
  addItem: (product: Product, quantity?: number) => Promise<boolean>;
  updateQuantity: (productId: string, quantity: number) => Promise<boolean>;
  removeItem: (productId: string) => Promise<boolean>;
  clearCart: () => Promise<boolean>;
}

const GUEST_STORAGE_KEY = 'shopnova_cart';

function readGuestCart(): CartItem[] {
  if (typeof window === 'undefined') return [];
  try {
    const raw = localStorage.getItem(GUEST_STORAGE_KEY);
    const parsed: unknown = raw ? JSON.parse(raw) : [];
    return Array.isArray(parsed) ? (parsed as CartItem[]) : [];
  } catch {
    return [];
  }
}

function writeGuestCart(items: CartItem[]) {
  if (typeof window === 'undefined') return;
  if (items.length) localStorage.setItem(GUEST_STORAGE_KEY, JSON.stringify(items));
  else localStorage.removeItem(GUEST_STORAGE_KEY);
}

function errorMessage(err: unknown, fallback: string) {
  const m = (err as AxiosError<{ message?: string | string[] }>).response?.data?.message;
  return (Array.isArray(m) ? m[0] : m) || fallback;
}

/**
 * Các thay đổi gửi lên server được xếp hàng chạy lần lượt, để request sau luôn tới sau request trước.
 * Chỉ phản hồi của request cuối cùng được áp vào store: tránh giỏ "nhảy" về giá trị cũ khi bấm +/- liên tục.
 */
let queue: Promise<unknown> = Promise.resolve();
let pending = 0;

export const useCartStore = create<CartState>((set, get) => {
  /** Đổi giỏ ngay trên giao diện (lạc quan), rồi gửi lên server; lỗi thì báo và tải lại giỏ thật */
  const mutate = (
    optimistic: (items: CartItem[]) => CartItem[],
    request: () => Promise<{ data: CartItem[] }>,
    failMessage: string,
  ): Promise<boolean> => {
    set({ items: optimistic(get().items) });
    pending++;
    const run = queue.then(async () => {
      let data: CartItem[] | null = null;
      try {
        data = (await request()).data;
      } catch (err) {
        toast.error(errorMessage(err, failMessage));
      }
      pending--;
      // Request cuối cùng trong hàng: lấy giỏ server trả về, hoặc tải lại nếu nó lỗi
      if (pending === 0 && get().mode === 'server') {
        if (data) set({ items: data });
        else await get().refresh();
      }
      return data !== null;
    });
    queue = run;
    return run;
  };

  const guestUpdate = (items: CartItem[]) => {
    writeGuestCart(items);
    set({ items });
    return Promise.resolve(true);
  };

  return {
    items: [],
    mode: 'guest',
    loaded: false,

    initialize: () => {
      if (get().mode === 'guest') set({ items: readGuestCart(), loaded: true });
    },

    enterServerMode: async () => {
      if (get().mode === 'server') return;
      set({ mode: 'server', loaded: false });
      const guestItems = readGuestCart();
      try {
        // Có giỏ của khách trên trình duyệt thì gộp vào giỏ tài khoản đúng một lần rồi xóa đi
        const res = guestItems.length
          ? await api.post<CartItem[]>('/customers/me/cart/sync', {
              items: guestItems.map((i) => ({ productId: i.productId, quantity: i.quantity })),
            })
          : await api.get<CartItem[]>('/customers/me/cart');
        if (guestItems.length) writeGuestCart([]);
        if (get().mode === 'server') set({ items: res.data, loaded: true });
      } catch {
        // Lỗi mạng: giữ giỏ khách trong localStorage để lần sau gộp lại
        if (get().mode === 'server') set({ items: [], loaded: true });
      }
    },

    leaveServerMode: () => {
      set({ mode: 'guest', items: readGuestCart(), loaded: true });
    },

    refresh: async () => {
      if (get().mode !== 'server') return;
      try {
        const res = await api.get<CartItem[]>('/customers/me/cart');
        if (get().mode === 'server' && pending === 0) set({ items: res.data, loaded: true });
      } catch {
        // giữ nguyên giỏ đang hiển thị
      }
    },

    applyServerCart: (items) => {
      // Đang có thay đổi chờ gửi thì bỏ qua: phản hồi của chính request đó sẽ cập nhật giỏ
      if (get().mode === 'server' && pending === 0) set({ items });
    },

    addItem: (product, quantity = 1) => {
      const unitPrice = Number(product.salePrice ?? product.price);
      const add = (items: CartItem[]) => {
        const max = product.stock || 999;
        const existing = items.find((i) => i.productId === product.id);
        if (existing) {
          return items.map((i) =>
            i.productId === product.id
              ? {
                  ...i,
                  quantity: Math.min(max, i.quantity + quantity),
                  price: unitPrice,
                  stock: product.stock,
                }
              : i,
          );
        }
        return [
          ...items,
          {
            productId: product.id,
            name: product.name,
            slug: product.slug,
            price: unitPrice,
            image: product.thumbnailUrl ?? product.images?.[0] ?? null,
            stock: product.stock,
            quantity: Math.min(max, quantity),
          },
        ];
      };
      if (get().mode === 'guest') return guestUpdate(add(get().items));
      return mutate(
        add,
        () => api.post('/customers/me/cart/items', { productId: product.id, quantity }),
        'Không thêm được vào giỏ hàng',
      );
    },

    updateQuantity: (productId, quantity) => {
      if (quantity <= 0) return get().removeItem(productId);
      const update = (items: CartItem[]) =>
        items.map((i) =>
          i.productId === productId
            ? { ...i, quantity: Math.min(i.stock || 999, quantity) }
            : i,
        );
      if (get().mode === 'guest') return guestUpdate(update(get().items));
      return mutate(
        update,
        () => api.patch(`/customers/me/cart/items/${productId}`, { quantity }),
        'Không cập nhật được số lượng',
      );
    },

    removeItem: (productId) => {
      const remove = (items: CartItem[]) => items.filter((i) => i.productId !== productId);
      if (get().mode === 'guest') return guestUpdate(remove(get().items));
      return mutate(
        remove,
        () => api.delete(`/customers/me/cart/items/${productId}`),
        'Không xóa được sản phẩm',
      );
    },

    clearCart: () => {
      if (get().mode === 'guest') return guestUpdate([]);
      return mutate(() => [], () => api.delete('/customers/me/cart'), 'Không xóa được giỏ hàng');
    },
  };
});
