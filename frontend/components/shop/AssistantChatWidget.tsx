'use client';

import * as React from 'react';
import Link from 'next/link';
import { usePathname, useRouter } from 'next/navigation';
import { useQueryClient } from '@tanstack/react-query';
import { AnimatePresence, motion } from 'framer-motion';
import {
  Bot,
  Check,
  Headset,
  Package,
  RotateCcw,
  Send,
  ShoppingCart,
  Sparkles,
  TicketPercent,
  TriangleAlert,
  X,
  XCircle,
} from 'lucide-react';
import { toast } from 'sonner';
import { api } from '@/lib/api';
import {
  AssistantAction,
  AssistantChatMessage,
  AssistantProductCard,
  ChatConversation,
  Product,
} from '@/lib/types';
import { cn, formatCurrency } from '@/lib/utils';
import { useAuthStore } from '@/store/useAuthStore';
import { useCartStore } from '@/store/useCartStore';

const STORAGE_KEY = 'assistant-chat-history';
const MAX_HISTORY_SENT = 20;

const WELCOME: AssistantChatMessage = {
  role: 'model',
  text: 'Xin chào! Mình là **Nova** – trợ lý mua sắm của ShopNova. Mình có thể giúp bạn tìm sản phẩm, giải đáp về thanh toán, vận chuyển, mã giảm giá hoặc tra cứu đơn hàng.',
};

const SUGGESTIONS = [
  'Gợi ý sản phẩm bán chạy',
  'Có những cách thanh toán nào?',
  'Mã giảm giá đang có',
  'Đơn hàng gần nhất của tôi',
];

/** Ẩn widget ở các khu vực quản trị */
const HIDDEN_PREFIXES = ['/admin', '/seller', '/shipper'];

const API_URL = process.env.NEXT_PUBLIC_API_URL || 'http://localhost:3000/api';

type StreamEvent =
  | { type: 'status'; text: string }
  | { type: 'delta'; text: string }
  | { type: 'reset'; text: string }
  | {
      type: 'done';
      reply: string;
      products: AssistantProductCard[];
      actions?: AssistantAction[];
    }
  | { type: 'error'; message: string };

/** Gọi /assistant/chat/stream và đọc Server-Sent Events (axios không stream được trên trình duyệt) */
async function streamAssistant(
  messages: { role: string; text: string; productIds?: string[] }[],
  onEvent: (ev: StreamEvent) => void,
) {
  const token =
    useAuthStore.getState().accessToken ||
    (typeof window !== 'undefined'
      ? localStorage.getItem('accessToken')
      : null);
  const res = await fetch(`${API_URL}/assistant/chat/stream`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: JSON.stringify({ messages }),
    signal: AbortSignal.timeout(90_000),
  });
  if (!res.ok || !res.body) {
    const data = (await res.json().catch(() => ({}))) as { message?: string };
    throw new Error(data.message || 'Không kết nối được tới trợ lý');
  }
  const reader = res.body.getReader();
  const decoder = new TextDecoder();
  let buffer = '';
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    let sep: number;
    while ((sep = buffer.indexOf('\n\n')) >= 0) {
      const line = buffer.slice(0, sep).replace(/^data:\s*/, '');
      buffer = buffer.slice(sep + 2);
      if (line) onEvent(JSON.parse(line) as StreamEvent);
    }
  }
}

function loadHistory(): AssistantChatMessage[] {
  if (typeof window === 'undefined') return [WELCOME];
  try {
    const parsed = JSON.parse(
      sessionStorage.getItem(STORAGE_KEY) || '[]',
    ) as AssistantChatMessage[];
    return Array.isArray(parsed) && parsed.length ? parsed : [WELCOME];
  } catch {
    return [WELCOME];
  }
}

/** Định dạng inline: **đậm** và `code` */
function renderInline(text: string): React.ReactNode[] {
  return text.split(/(\*\*[^*]+\*\*|`[^`]+`)/g).map((p, i) => {
    if (p.startsWith('**') && p.endsWith('**') && p.length > 4) {
      return <strong key={i}>{p.slice(2, -2)}</strong>;
    }
    if (p.startsWith('`') && p.endsWith('`') && p.length > 2) {
      return (
        <code
          key={i}
          className="rounded bg-stone-100 px-1 text-[0.85em] dark:bg-stone-800"
        >
          {p.slice(1, -1)}
        </code>
      );
    }
    return <React.Fragment key={i}>{p}</React.Fragment>;
  });
}

/** Markdown tối giản: tiêu đề, gạch đầu dòng (lồng nhau), danh sách số, kẻ ngang */
function RichText({ text }: { text: string }) {
  const lines = text.replace(/\r/g, '').split('\n');
  return (
    <div className="space-y-1 break-words">
      {lines.map((line, i) => {
        if (!line.trim()) return <div key={i} className="h-1" />;
        if (/^\s*(-{3,}|\*{3,})\s*$/.test(line)) {
          return (
            <hr
              key={i}
              className="my-2 border-stone-200 dark:border-stone-700"
            />
          );
        }
        const heading = line.match(/^\s*#{1,6}\s+(.*)$/);
        if (heading) {
          return (
            <p key={i} className="pt-1 font-semibold">
              {renderInline(heading[1].replace(/\*\*/g, ''))}
            </p>
          );
        }
        const bullet = line.match(/^(\s*)[-*•]\s+(.*)$/);
        if (bullet) {
          const depth = Math.min(Math.floor(bullet[1].length / 2), 3);
          return (
            <div
              key={i}
              className="flex gap-1.5"
              style={{ paddingLeft: depth * 12 }}
            >
              <span className="select-none text-rose-500">
                {depth ? '◦' : '•'}
              </span>
              <span>{renderInline(bullet[2])}</span>
            </div>
          );
        }
        const numbered = line.match(/^(\s*)(\d+)[.)]\s+(.*)$/);
        if (numbered) {
          return (
            <div key={i} className="flex gap-1.5">
              <span className="select-none font-medium">{numbered[2]}.</span>
              <span>{renderInline(numbered[3])}</span>
            </div>
          );
        }
        return <p key={i}>{renderInline(line)}</p>;
      })}
    </div>
  );
}

function ProductMiniCard({ p }: { p: AssistantProductCard }) {
  const hasSale = p.salePrice !== null && p.salePrice < p.price;
  return (
    <Link
      href={`/products/${p.slug}`}
      className="flex w-40 shrink-0 flex-col overflow-hidden rounded-xl border border-stone-200 bg-white transition hover:border-rose-400 hover:shadow-sm dark:border-stone-700 dark:bg-stone-900"
    >
      <div className="flex h-24 items-center justify-center bg-stone-100 dark:bg-stone-800">
        {p.thumbnailUrl ? (
          // eslint-disable-next-line @next/next/no-img-element
          <img
            src={p.thumbnailUrl}
            alt={p.name}
            className="h-full w-full object-cover"
          />
        ) : (
          <Package className="h-8 w-8 text-stone-400" />
        )}
      </div>
      <div className="flex flex-1 flex-col gap-1 p-2">
        <span className="line-clamp-2 text-xs font-medium">{p.name}</span>
        <span className="price-num mt-auto text-sm font-bold text-rose-600">
          {formatCurrency(hasSale ? p.salePrice : p.price)}
        </span>
        {hasSale && (
          <span className="price-num text-[11px] text-stone-400 line-through">
            {formatCurrency(p.price)}
          </span>
        )}
        {p.stock <= 0 && (
          <span className="text-[11px] text-stone-500">Tạm hết hàng</span>
        )}
      </div>
    </Link>
  );
}

const ACTION_ICONS: Record<AssistantAction['type'], React.ElementType> = {
  add_to_cart: ShoppingCart,
  apply_coupon: TicketPercent,
  cancel_order: XCircle,
  create_complaint: TriangleAlert,
  contact_seller: Headset,
};

function errorMessage(err: unknown, fallback: string) {
  const e = err as { response?: { data?: { message?: string | string[] } } };
  const msg = e.response?.data?.message;
  return (Array.isArray(msg) ? msg[0] : msg) || fallback;
}

function ActionButton({
  action,
  onRun,
}: {
  action: AssistantAction;
  onRun: () => Promise<void>;
}) {
  const [busy, setBusy] = React.useState(false);
  const done = action.state === 'done';
  const Icon = done ? Check : ACTION_ICONS[action.type];
  const danger = action.type === 'cancel_order';
  return (
    <button
      type="button"
      disabled={busy || done}
      onClick={async () => {
        setBusy(true);
        try {
          await onRun();
        } finally {
          setBusy(false);
        }
      }}
      className={cn(
        'flex w-full items-center gap-2 rounded-xl border px-3 py-2 text-left text-xs font-medium transition disabled:cursor-default',
        done
          ? 'border-emerald-200 bg-emerald-50 text-emerald-700 dark:border-emerald-900 dark:bg-emerald-950/40 dark:text-emerald-300'
          : danger
            ? 'border-red-200 bg-white text-red-600 hover:bg-red-50 dark:border-red-900 dark:bg-stone-900'
            : 'border-rose-200 bg-white text-rose-700 hover:bg-rose-50 dark:border-rose-900 dark:bg-stone-900 dark:text-rose-300',
        busy && 'opacity-60',
      )}
    >
      <Icon className="h-4 w-4 shrink-0" />
      <span className="flex-1">{action.label}</span>
      {busy && <span className="text-[11px] text-stone-400">Đang xử lý…</span>}
      {done && <span className="text-[11px]">Đã thực hiện</span>}
    </button>
  );
}

export const AssistantChatWidget: React.FC = () => {
  const router = useRouter();
  const queryClient = useQueryClient();
  const addToCart = useCartStore((s) => s.addItem);
  const pathname = usePathname();
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated);

  const [open, setOpen] = React.useState(false);
  const [messages, setMessages] =
    React.useState<AssistantChatMessage[]>(loadHistory);
  const [input, setInput] = React.useState('');
  const [loading, setLoading] = React.useState(false);
  const [status, setStatus] = React.useState<string | null>(null);
  const bottomRef = React.useRef<HTMLDivElement | null>(null);

  React.useEffect(() => {
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify(messages));
  }, [messages]);

  React.useEffect(() => {
    if (open) bottomRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages, open, loading]);

  // Đăng xuất / đổi tài khoản thì xóa lịch sử để không lộ thông tin đơn hàng
  const [prevAuth, setPrevAuth] = React.useState(isAuthenticated);
  if (prevAuth !== isAuthenticated) {
    setPrevAuth(isAuthenticated);
    setMessages([WELCOME]);
  }

  if (HIDDEN_PREFIXES.some((p) => pathname?.startsWith(p))) return null;

  const send = async (raw: string) => {
    const text = raw.trim();
    if (!text || loading) return;
    const next: AssistantChatMessage[] = [...messages, { role: 'user', text }];
    // Thêm sẵn 1 tin trống của trợ lý để đổ chữ vào dần
    setMessages([...next, { role: 'model', text: '' }]);
    setInput('');
    setLoading(true);
    setStatus(null);

    const updateLast = (
      fn: (m: AssistantChatMessage) => AssistantChatMessage,
    ) =>
      setMessages((prev) => [...prev.slice(0, -1), fn(prev[prev.length - 1])]);

    try {
      const payload = next
        .slice(1) // bỏ lời chào mặc định
        .filter((m) => m.text.trim())
        .slice(-MAX_HISTORY_SENT)
        .map((m) => ({
          role: m.role,
          text: m.text.slice(0, 2000),
          // Sản phẩm trợ lý đã gợi ý -> backend hiểu câu hỏi tiếp nối đang nói về loại hàng nào
          ...(m.role === 'model' && m.products?.length
            ? { productIds: m.products.slice(0, 10).map((p) => p.id) }
            : {}),
        }));

      await streamAssistant(payload, (ev) => {
        if (ev.type === 'status') setStatus(ev.text);
        else if (ev.type === 'delta') {
          setStatus(null);
          updateLast((m) => ({ ...m, text: m.text + ev.text }));
        } else if (ev.type === 'reset') {
          // Câu trả lời bị ngắt và đang được tạo lại -> bỏ phần dở dang
          setStatus('Đang thử lại…');
          updateLast((m) => ({ ...m, text: ev.text }));
        } else if (ev.type === 'done') {
          updateLast(() => ({
            role: 'model',
            text: ev.reply,
            products: ev.products,
            actions: ev.actions?.length ? ev.actions : undefined,
          }));
        } else if (ev.type === 'error') {
          throw new Error(ev.message);
        }
      });
    } catch (err: unknown) {
      const message =
        err instanceof Error && err.message
          ? err.message
          : 'Xin lỗi, hiện mình không thể trả lời. Vui lòng thử lại sau.';
      updateLast((m) => ({
        role: 'model',
        text: m.text ? `${m.text}\n\n(${message})` : message,
      }));
    } finally {
      setLoading(false);
      setStatus(null);
    }
  };

  const markDone = (msgIndex: number, actionIndex: number) =>
    setMessages((prev) =>
      prev.map((m, i) =>
        i === msgIndex && m.actions
          ? {
              ...m,
              actions: m.actions.map((a, j) =>
                j === actionIndex ? { ...a, state: 'done' as const } : a,
              ),
            }
          : m,
      ),
    );

  /** Chạy thao tác sau khi khách bấm nút; mọi kiểm tra vẫn do API thật đảm nhiệm */
  const runAction = async (
    action: AssistantAction,
    msgIndex: number,
    actionIndex: number,
  ) => {
    try {
      switch (action.type) {
        case 'add_to_cart': {
          const { data } = await api.get<Product>(
            `/products/${action.product.slug}`,
          );
          if (data.stock <= 0) {
            toast.error('Sản phẩm vừa hết hàng');
            return;
          }
          if (!(await addToCart(data, action.quantity))) return;
          toast.success(`Đã thêm ${action.quantity} × ${data.name} vào giỏ`, {
            action: { label: 'Xem giỏ', onClick: () => router.push('/cart') },
          });
          break;
        }
        case 'apply_coupon':
          router.push(`/cart?coupon=${encodeURIComponent(action.code)}`);
          break;
        case 'cancel_order': {
          if (
            !window.confirm(`Bạn chắc chắn muốn hủy đơn ${action.orderCode}?`)
          )
            return;
          await api.patch(`/orders/${action.orderId}/cancel`);
          queryClient.invalidateQueries({ queryKey: ['orders', 'me'] });
          toast.success(`Đã hủy đơn ${action.orderCode}`);
          break;
        }
        case 'create_complaint': {
          if (
            !window.confirm(
              `Gửi khiếu nại tới nhân viên ShopNova?\n\n${action.subject}\n${action.content}`,
            )
          )
            return;
          await api.post('/complaints', {
            ...(action.orderId ? { orderId: action.orderId } : {}),
            subject: action.subject,
            content: action.content,
          });
          queryClient.invalidateQueries({ queryKey: ['complaints', 'me'] });
          toast.success('Đã gửi khiếu nại. Nhân viên sẽ phản hồi sớm.', {
            action: {
              label: 'Xem / thêm ảnh',
              onClick: () => router.push('/complaints'),
            },
          });
          break;
        }
        case 'contact_seller': {
          const { data: conv } = await api.post<ChatConversation>(
            '/chat/conversations',
            {
              ...(action.productId ? { productId: action.productId } : {}),
              ...(action.shopId ? { shopId: action.shopId } : {}),
            },
          );
          if (action.message.trim()) {
            await api.post(`/chat/conversations/${conv.id}/messages`, {
              content: `[Tóm tắt từ trợ lý Nova] ${action.message}`.slice(
                0,
                2000,
              ),
              ...(action.productId ? { productId: action.productId } : {}),
            });
          }
          queryClient.invalidateQueries({ queryKey: ['chat'] });
          setOpen(false);
          router.push(`/messages?c=${conv.id}`);
          break;
        }
      }
      markDone(msgIndex, actionIndex);
    } catch (err) {
      toast.error(errorMessage(err, 'Không thực hiện được, vui lòng thử lại'));
    }
  };

  return (
    <>
      <AnimatePresence>
        {open && (
          <motion.div
            initial={{ opacity: 0, y: 20, scale: 0.97 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, y: 20, scale: 0.97 }}
            transition={{ duration: 0.18 }}
            className="fixed bottom-24 right-4 z-50 flex h-[min(600px,calc(100vh-8rem))] w-[calc(100vw-2rem)] max-w-sm flex-col overflow-hidden rounded-2xl border border-stone-200 bg-[#FAF9F7] shadow-2xl dark:border-stone-700 dark:bg-[#161414]"
          >
            {/* Header */}
            <div className="flex items-center gap-3 bg-rose-600 px-4 py-3 text-white">
              <div className="flex h-9 w-9 items-center justify-center rounded-full bg-white/20">
                <Bot className="h-5 w-5" />
              </div>
              <div className="flex-1">
                <p className="text-sm font-semibold">Trợ lý Nova</p>
                <p className="text-xs text-rose-100">
                  Hỗ trợ sản phẩm, thanh toán & đơn hàng
                </p>
              </div>
              <button
                type="button"
                onClick={() => setMessages([WELCOME])}
                className="rounded-full p-1.5 hover:bg-white/20"
                title="Cuộc trò chuyện mới"
              >
                <RotateCcw className="h-4 w-4" />
              </button>
              <button
                type="button"
                onClick={() => setOpen(false)}
                className="rounded-full p-1.5 hover:bg-white/20"
                title="Đóng"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            {/* Messages */}
            <div className="flex-1 space-y-3 overflow-y-auto px-3 py-4">
              {messages.map((m, i) => (
                <div
                  key={i}
                  className={cn(
                    'flex flex-col gap-2',
                    m.role === 'user' ? 'items-end' : 'items-start',
                  )}
                >
                  {!!m.text && (
                    <div
                      className={cn(
                        'max-w-[85%] rounded-2xl px-3 py-2 text-sm leading-relaxed',
                        m.role === 'user'
                          ? 'rounded-br-sm bg-rose-600 text-white'
                          : 'rounded-bl-sm border border-stone-200 bg-white dark:border-stone-700 dark:bg-stone-900',
                      )}
                    >
                      <RichText text={m.text} />
                    </div>
                  )}
                  {!!m.actions?.length && (
                    <div className="flex w-[85%] flex-col gap-1.5">
                      {m.actions.map((a, j) => (
                        <ActionButton
                          key={j}
                          action={a}
                          onRun={() => runAction(a, i, j)}
                        />
                      ))}
                    </div>
                  )}
                  {!!m.products?.length && (
                    <div className="flex w-full gap-2 overflow-x-auto pb-1">
                      {m.products.map((p) => (
                        <ProductMiniCard key={p.id} p={p} />
                      ))}
                    </div>
                  )}
                </div>
              ))}

              {loading && (!messages[messages.length - 1]?.text || status) && (
                <div className="flex w-fit items-center gap-2 rounded-2xl rounded-bl-sm border border-stone-200 bg-white px-3 py-2.5 dark:border-stone-700 dark:bg-stone-900">
                  <span className="flex gap-1">
                    {[0, 1, 2].map((d) => (
                      <span
                        key={d}
                        className="h-1.5 w-1.5 animate-bounce rounded-full bg-stone-400"
                        style={{ animationDelay: `${d * 0.15}s` }}
                      />
                    ))}
                  </span>
                  {status && (
                    <span className="text-xs text-stone-500">{status}</span>
                  )}
                </div>
              )}

              {messages.length === 1 && !loading && (
                <div className="flex flex-wrap gap-2 pt-1">
                  {SUGGESTIONS.map((s) => (
                    <button
                      key={s}
                      type="button"
                      onClick={() => send(s)}
                      className="rounded-full border border-rose-200 bg-rose-50 px-3 py-1 text-xs text-rose-700 hover:bg-rose-100 dark:border-rose-900 dark:bg-rose-950/40 dark:text-rose-300"
                    >
                      {s}
                    </button>
                  ))}
                </div>
              )}
              <div ref={bottomRef} />
            </div>

            {/* Input */}
            <form
              onSubmit={(e) => {
                e.preventDefault();
                void send(input);
              }}
              className="flex items-end gap-2 border-t border-stone-200 bg-white p-3 dark:border-stone-700 dark:bg-stone-900"
            >
              <textarea
                value={input}
                onChange={(e) => setInput(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' && !e.shiftKey) {
                    e.preventDefault();
                    void send(input);
                  }
                }}
                rows={1}
                maxLength={2000}
                placeholder="Nhập câu hỏi của bạn..."
                className="max-h-28 flex-1 resize-none rounded-xl border border-stone-200 bg-stone-50 px-3 py-2 text-sm outline-none focus:border-rose-400 dark:border-stone-700 dark:bg-stone-800"
              />
              <button
                type="submit"
                disabled={loading || !input.trim()}
                className="flex h-9 w-9 items-center justify-center rounded-xl bg-rose-600 text-white transition hover:bg-rose-700 disabled:opacity-50"
                title="Gửi"
              >
                <Send className="h-4 w-4" />
              </button>
            </form>
          </motion.div>
        )}
      </AnimatePresence>

      <button
        type="button"
        onClick={() => setOpen((o) => !o)}
        className="fixed bottom-5 right-4 z-50 flex h-14 w-14 items-center justify-center rounded-full bg-rose-600 text-white shadow-lg transition hover:scale-105 hover:bg-rose-700"
        aria-label={open ? 'Đóng trợ lý' : 'Mở trợ lý AI'}
      >
        {open ? <X className="h-6 w-6" /> : <Sparkles className="h-6 w-6" />}
      </button>
    </>
  );
};
