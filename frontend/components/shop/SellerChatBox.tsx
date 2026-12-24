'use client';

import * as React from 'react';
import Link from 'next/link';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  MessageCircle,
  Send,
  ShieldCheck,
  Store,
  CheckCircle2,
  ExternalLink,
} from 'lucide-react';
import { api } from '@/lib/api';
import { getSocket } from '@/lib/socket';
import { ChatConversation, ChatMessage, Product } from '@/lib/types';
import { useAuthStore } from '@/store/useAuthStore';
import { Button } from '@/components/ui/button';
import { toast } from 'sonner';

const QUICK_REPLIES = [
  'Sản phẩm này còn hàng không shop?',
  'Shop có hỗ trợ giao nhanh hôm nay không?',
  'Hàng còn bảo hành và phụ kiện đầy đủ chứ?',
];

export const SellerChatBox: React.FC<{ product: Product }> = ({ product }) => {
  const queryClient = useQueryClient();
  const user = useAuthStore((s) => s.user);
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated);

  const [conversation, setConversation] =
    React.useState<ChatConversation | null>(null);
  const [input, setInput] = React.useState('');
  const [initError, setInitError] = React.useState<string | null>(null);
  const bottomRef = React.useRef<HTMLDivElement | null>(null);

  const isOwnProduct =
    !!user && !!product.shop?.ownerId && product.shop.ownerId === user.id;

  // Khởi tạo / lấy cuộc trò chuyện với chủ shop khi đã đăng nhập
  const initMutation = useMutation({
    mutationFn: async () =>
      (
        await api.post<ChatConversation>('/chat/conversations', {
          productId: product.id,
          shopId: product.shop?.id || undefined,
        })
      ).data,
    onSuccess: (conv) => {
      setConversation(conv);
      setInitError(null);
    },
    onError: (err: any) => {
      setInitError(
        err.response?.data?.message || 'Không thể mở khung chat với người bán',
      );
    },
  });

  React.useEffect(() => {
    if (isAuthenticated && !isOwnProduct && !conversation && !initError) {
      initMutation.mutate();
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [isAuthenticated, isOwnProduct, product.id]);

  const { data: messages = [], isLoading: loadingMsgs } = useQuery<
    ChatMessage[]
  >({
    queryKey: ['chat', 'messages', conversation?.id],
    queryFn: async () =>
      (await api.get(`/chat/conversations/${conversation!.id}/messages`)).data,
    enabled: !!conversation?.id,
  });

  // Lắng nghe tin nhắn mới realtime qua WebSocket
  React.useEffect(() => {
    if (!conversation?.id) return;
    const socket = getSocket();
    const handler = (msg: ChatMessage) => {
      if (msg.conversationId !== conversation.id) return;
      queryClient.setQueryData<ChatMessage[]>(
        ['chat', 'messages', conversation.id],
        (prev = []) =>
          prev.some((m) => m.id === msg.id) ? prev : [...prev, msg],
      );
      queryClient.invalidateQueries({ queryKey: ['chat', 'unread'] });
    };
    socket.on('chat:message', handler);
    return () => {
      socket.off('chat:message', handler);
    };
  }, [conversation?.id, queryClient]);

  React.useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages.length]);

  const sendMutation = useMutation({
    mutationFn: async (text: string) => {
      let convId = conversation?.id;
      if (!convId) {
        const created = (
          await api.post<ChatConversation>('/chat/conversations', {
            productId: product.id,
            shopId: product.shop?.id || undefined,
          })
        ).data;
        setConversation(created);
        convId = created.id;
      }
      return (
        await api.post<ChatMessage>(`/chat/conversations/${convId}/messages`, {
          content: text,
          productId: product.id,
        })
      ).data;
    },
    onSuccess: (msg) => {
      setInput('');
      queryClient.setQueryData<ChatMessage[]>(
        ['chat', 'messages', msg.conversationId],
        (prev = []) =>
          prev.some((m) => m.id === msg.id) ? prev : [...prev, msg],
      );
    },
    onError: (err: any) => {
      toast.error(err.response?.data?.message || 'Gửi tin nhắn thất bại');
    },
  });

  const handleSend = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = input.trim();
    if (!trimmed || sendMutation.isPending) return;
    sendMutation.mutate(trimmed);
  };

  const shopDisplayName = product.shop?.name || 'ShopNova CSKH';

  return (
    <div className="flex h-full min-h-[460px] max-h-[600px] flex-col overflow-hidden rounded-3xl border border-stone-200/90 bg-white shadow-sm dark:border-stone-800 dark:bg-stone-900">
      {/* Header */}
      <div className="flex items-center justify-between gap-3 border-b border-stone-100 bg-[#FAF9F7] px-4 py-3.5 dark:border-stone-800 dark:bg-stone-950/60">
        <div className="flex items-center gap-2.5 min-w-0">
          <div className="relative flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-rose-100 text-rose-600 dark:bg-rose-950/60 dark:text-rose-300">
            <Store className="h-5 w-5" />
            <span className="absolute bottom-0 right-0 h-2.5 w-2.5 rounded-full bg-emerald-500 ring-2 ring-white dark:ring-stone-900" />
          </div>
          <div className="min-w-0">
            <div className="flex items-center gap-1.5">
              <p className="truncate text-sm font-bold text-stone-900 dark:text-stone-100">
                {shopDisplayName}
              </p>
              <CheckCircle2 className="h-3.5 w-3.5 shrink-0 text-[#006855]" />
            </div>
            <p className="text-[11px] text-[#006855] dark:text-emerald-400 font-medium">
              Chat trực tiếp 1-1 · Phản hồi nhanh
            </p>
          </div>
        </div>

        {isAuthenticated && (
          <Link
            href="/messages"
            className="inline-flex items-center gap-1 rounded-lg px-2 py-1 text-[11px] font-semibold text-stone-500 hover:bg-stone-200/60 hover:text-rose-600 dark:hover:bg-stone-800"
            title="Mở toàn bộ hộp thư"
          >
            Hộp thư
            <ExternalLink className="h-3 w-3" />
          </Link>
        )}
      </div>

      {/* Escrow Safety Tip */}
      <div className="flex items-center gap-2 border-b border-emerald-100 bg-emerald-50/70 px-4 py-2 text-[11px] text-[#006855] dark:border-emerald-950 dark:bg-emerald-950/30 dark:text-emerald-300">
        <ShieldCheck className="h-3.5 w-3.5 shrink-0" />
        <span>
          Luôn thanh toán qua sàn để được bảo vệ <strong>Escrow 100%</strong>. Không chuyển khoản ngoài.
        </span>
      </div>

      {/* Body */}
      {!isAuthenticated ? (
        <div className="flex flex-1 flex-col items-center justify-center p-6 text-center">
          <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-rose-50 text-rose-600 dark:bg-rose-950/50">
            <MessageCircle className="h-6 w-6" />
          </div>
          <p className="mt-3 text-sm font-bold text-stone-900 dark:text-stone-100">
            Đăng nhập để chat với {shopDisplayName}
          </p>
          <p className="mt-1 text-xs text-stone-500 max-w-xs">
            Hỏi tình trạng hàng, thương lượng nhanh và nhận phản hồi trực tiếp qua WebSocket.
          </p>
          <Link href="/login" className="mt-4">
            <Button size="sm">Đăng nhập ngay</Button>
          </Link>
        </div>
      ) : isOwnProduct ? (
        <div className="flex flex-1 flex-col items-center justify-center p-6 text-center">
          <Store className="h-10 w-10 text-rose-500" />
          <p className="mt-3 text-sm font-bold text-stone-900 dark:text-stone-100">
            Đây là sản phẩm thuộc gian hàng của bạn
          </p>
          <p className="mt-1 text-xs text-stone-500">
            Mở Hộp thư để trả lời các tin nhắn từ khách hàng đang quan tâm.
          </p>
          <Link href="/messages" className="mt-4">
            <Button size="sm" variant="outline">
              Mở Hộp thư người bán
            </Button>
          </Link>
        </div>
      ) : initError ? (
        <div className="flex flex-1 flex-col items-center justify-center p-6 text-center text-xs text-stone-500">
          <p>{initError}</p>
        </div>
      ) : (
        <>
          {/* Messages List */}
          <div className="flex-1 space-y-2.5 overflow-y-auto p-4">
            {loadingMsgs ? (
              <p className="text-center text-xs text-stone-400 py-8">
                Đang tải lịch sử trò chuyện...
              </p>
            ) : messages.length === 0 ? (
              <div className="py-6 text-center">
                <p className="text-xs font-semibold text-stone-600 dark:text-stone-300">
                  Bắt đầu trò chuyện với {shopDisplayName}
                </p>
                <p className="mt-1 text-[11px] text-stone-400">
                  Chọn câu hỏi nhanh bên dưới hoặc nhập tin nhắn của bạn.
                </p>
              </div>
            ) : (
              messages.map((m) => {
                const isMine = m.senderId === user?.id;
                return (
                  <div
                    key={m.id}
                    className={`flex flex-col ${isMine ? 'items-end' : 'items-start'}`}
                  >
                    <div
                      className={`max-w-[82%] rounded-2xl px-3.5 py-2 text-xs leading-relaxed ${
                        isMine
                          ? 'rounded-br-sm bg-rose-600 text-white'
                          : 'rounded-bl-sm bg-[#F4F1EC] text-stone-800 dark:bg-stone-800 dark:text-stone-100'
                      }`}
                    >
                      {m.content}
                    </div>
                    <span className="mt-0.5 text-[10px] text-stone-400">
                      {new Date(m.createdAt).toLocaleTimeString('vi-VN', {
                        hour: '2-digit',
                        minute: '2-digit',
                      })}
                    </span>
                  </div>
                );
              })
            )}
            <div ref={bottomRef} />
          </div>

          {/* Quick Reply Chips */}
          <div className="flex gap-1.5 overflow-x-auto border-t border-stone-100 px-3 py-2 dark:border-stone-800">
            {QUICK_REPLIES.map((q) => (
              <button
                key={q}
                type="button"
                onClick={() => sendMutation.mutate(q)}
                disabled={sendMutation.isPending}
                className="shrink-0 rounded-full border border-stone-200 bg-[#FAF9F7] px-2.5 py-1 text-[11px] font-medium text-stone-700 hover:border-rose-300 hover:bg-rose-50 hover:text-rose-600 dark:border-stone-700 dark:bg-stone-800 dark:text-stone-300 cursor-pointer"
              >
                {q}
              </button>
            ))}
          </div>

          {/* Input */}
          <form
            onSubmit={handleSend}
            className="flex items-center gap-2 border-t border-stone-100 p-3 dark:border-stone-800"
          >
            <input
              type="text"
              value={input}
              onChange={(e) => setInput(e.target.value)}
              placeholder="Nhắn tin cho người bán..."
              className="h-9 flex-1 rounded-full border border-stone-200 bg-[#FAF9F7] px-3.5 text-xs text-stone-900 focus:border-rose-500 focus:bg-white focus:outline-none dark:border-stone-700 dark:bg-stone-800 dark:text-stone-100"
            />
            <Button
              type="submit"
              size="icon"
              disabled={!input.trim() || sendMutation.isPending}
              className="h-9 w-9 shrink-0 rounded-full"
            >
              <Send className="h-4 w-4" />
            </Button>
          </form>
        </>
      )}
    </div>
  );
};
