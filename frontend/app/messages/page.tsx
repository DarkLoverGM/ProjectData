'use client';

import * as React from 'react';
import Link from 'next/link';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  MessageCircle,
  Send,
  Store,
  ShieldCheck,
  ExternalLink,
} from 'lucide-react';
import { api } from '@/lib/api';
import { getSocket } from '@/lib/socket';
import { ChatConversation, ChatMessage } from '@/lib/types';
import { formatCurrency } from '@/lib/utils';
import { useAuthStore } from '@/store/useAuthStore';
import { StoreLayout } from '@/components/layout/StoreLayout';
import { Button } from '@/components/ui/button';
import { Avatar } from '@/components/ui/avatar';
import { toast } from 'sonner';

export default function MessagesPage() {
  const queryClient = useQueryClient();
  const user = useAuthStore((s) => s.user);
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated);

  const [activeConvId, setActiveConvId] = React.useState<string | null>(null);
  const [text, setText] = React.useState('');
  const bottomRef = React.useRef<HTMLDivElement | null>(null);

  const { data: conversations = [], isLoading: loadingConvs } = useQuery<
    ChatConversation[]
  >({
    queryKey: ['chat', 'conversations'],
    queryFn: async () => (await api.get('/chat/conversations')).data,
    enabled: isAuthenticated,
  });

  React.useEffect(() => {
    if (!activeConvId && conversations.length > 0) {
      // Mở đúng cuộc trò chuyện khi được chuyển tới từ trợ lý AI (/messages?c=ID)
      const wanted = new URLSearchParams(window.location.search).get('c');
      const target = conversations.find((c) => c.id === wanted);
      setActiveConvId((target ?? conversations[0]).id);
    }
  }, [activeConvId, conversations]);

  const activeConv = conversations.find((c) => c.id === activeConvId) ?? null;

  const { data: messages = [], isLoading: loadingMsgs } = useQuery<
    ChatMessage[]
  >({
    queryKey: ['chat', 'messages', activeConvId],
    queryFn: async () =>
      (await api.get(`/chat/conversations/${activeConvId}/messages`)).data,
    enabled: !!activeConvId,
  });

  // Refresh unread count when opening a conversation
  React.useEffect(() => {
    if (activeConvId) {
      queryClient.invalidateQueries({ queryKey: ['chat', 'unread'] });
      queryClient.invalidateQueries({ queryKey: ['chat', 'conversations'] });
    }
  }, [activeConvId, queryClient]);

  // Realtime WebSocket listener
  React.useEffect(() => {
    if (!isAuthenticated) return;
    const socket = getSocket();
    const onMsg = (msg: ChatMessage) => {
      queryClient.setQueryData<ChatMessage[]>(
        ['chat', 'messages', msg.conversationId],
        (prev = []) =>
          prev.some((m) => m.id === msg.id) ? prev : [...prev, msg],
      );
      queryClient.invalidateQueries({ queryKey: ['chat', 'conversations'] });
      queryClient.invalidateQueries({ queryKey: ['chat', 'unread'] });
    };
    socket.on('chat:message', onMsg);
    return () => {
      socket.off('chat:message', onMsg);
    };
  }, [isAuthenticated, queryClient]);

  React.useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages.length, activeConvId]);

  const sendMutation = useMutation({
    mutationFn: async (content: string) =>
      (
        await api.post<ChatMessage>(
          `/chat/conversations/${activeConvId}/messages`,
          { content },
        )
      ).data,
    onSuccess: (msg) => {
      setText('');
      queryClient.setQueryData<ChatMessage[]>(
        ['chat', 'messages', msg.conversationId],
        (prev = []) =>
          prev.some((m) => m.id === msg.id) ? prev : [...prev, msg],
      );
      queryClient.invalidateQueries({ queryKey: ['chat', 'conversations'] });
    },
    onError: (e: any) =>
      toast.error(e.response?.data?.message || 'Không thể gửi tin nhắn'),
  });

  if (!isAuthenticated) {
    return (
      <StoreLayout>
        <div className="mx-auto max-w-md rounded-3xl border border-stone-200 bg-white p-10 text-center dark:border-stone-800 dark:bg-stone-900">
          <MessageCircle className="mx-auto h-10 w-10 text-rose-600" />
          <h1 className="mt-3 text-base font-bold">Tin nhắn mua bán 1-1</h1>
          <p className="mt-1 text-xs text-stone-500">
            Đăng nhập để trao đổi trực tiếp với người bán và khách hàng qua WebSocket.
          </p>
          <Link href="/login" className="mt-4 inline-block">
            <Button size="sm">Đăng nhập</Button>
          </Link>
        </div>
      </StoreLayout>
    );
  }

  return (
    <StoreLayout>
      <div className="space-y-4">
        <div className="flex items-center justify-between">
          <div>
            <h1 className="text-xl font-extrabold text-stone-900 dark:text-stone-100">
              Hộp thư mua bán 1-1
            </h1>
            <p className="text-xs text-stone-500">
              Trao đổi trực tiếp giữa người mua và chủ gian hàng theo thời gian thực
            </p>
          </div>
          <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-3 py-1 text-xs font-semibold text-[#006855] dark:bg-emerald-950/50 dark:text-emerald-300">
            <ShieldCheck className="h-3.5 w-3.5" />
            Giao dịch bảo vệ Escrow
          </span>
        </div>

        <div className="grid h-[640px] grid-cols-1 overflow-hidden rounded-3xl border border-stone-200/90 bg-white shadow-sm dark:border-stone-800 dark:bg-stone-900 md:grid-cols-12">
          {/* Conversations Sidebar */}
          <div className="flex flex-col border-b border-stone-100 md:col-span-4 md:border-b-0 md:border-r dark:border-stone-800">
            <div className="border-b border-stone-100 bg-[#FAF9F7] px-4 py-3 text-xs font-bold uppercase tracking-wider text-stone-500 dark:border-stone-800 dark:bg-stone-950/50">
              Cuộc trò chuyện ({conversations.length})
            </div>

            <div className="flex-1 overflow-y-auto divide-y divide-stone-100 dark:divide-stone-800">
              {loadingConvs ? (
                <p className="p-6 text-center text-xs text-stone-400">
                  Đang tải...
                </p>
              ) : conversations.length === 0 ? (
                <div className="p-8 text-center">
                  <MessageCircle className="mx-auto h-8 w-8 text-stone-300" />
                  <p className="mt-2 text-xs font-semibold text-stone-600 dark:text-stone-300">
                    Chưa có cuộc trò chuyện nào
                  </p>
                  <p className="mt-1 text-[11px] text-stone-400">
                    Vào trang chi tiết bất kỳ sản phẩm nào để nhắn tin với chủ shop.
                  </p>
                  <Link href="/products" className="mt-3 inline-block">
                    <Button size="sm" variant="outline">
                      Khám phá sản phẩm
                    </Button>
                  </Link>
                </div>
              ) : (
                conversations.map((c) => {
                  const isBuyer = c.buyerId === user?.id;
                  const peer = isBuyer ? c.seller : c.buyer;
                  const title =
                    isBuyer && c.shop?.name
                      ? c.shop.name
                      : peer?.displayName || peer?.username || 'Người dùng';
                  const isActive = c.id === activeConvId;

                  return (
                    <button
                      key={c.id}
                      type="button"
                      onClick={() => setActiveConvId(c.id)}
                      className={`flex w-full items-center gap-3 px-4 py-3.5 text-left transition-colors cursor-pointer ${
                        isActive
                          ? 'bg-rose-50/80 dark:bg-rose-950/30'
                          : 'hover:bg-stone-50 dark:hover:bg-stone-800/50'
                      }`}
                    >
                      <Avatar src={peer?.avatarUrl} name={title} size="sm" />
                      <div className="min-w-0 flex-1">
                        <div className="flex items-center justify-between gap-2">
                          <p className="truncate text-sm font-bold text-stone-900 dark:text-stone-100">
                            {title}
                          </p>
                          {c.unreadCount > 0 && (
                            <span className="flex h-5 min-w-5 items-center justify-center rounded-full bg-rose-600 px-1.5 text-[10px] font-bold text-white">
                              {c.unreadCount}
                            </span>
                          )}
                        </div>
                        <p className="mt-0.5 truncate text-xs text-stone-500">
                          {c.lastMessageText || 'Chưa có tin nhắn'}
                        </p>
                      </div>
                    </button>
                  );
                })
              )}
            </div>
          </div>

          {/* Active Chat Pane */}
          <div className="flex flex-col md:col-span-8">
            {!activeConv ? (
              <div className="flex flex-1 flex-col items-center justify-center p-8 text-center text-stone-400">
                <MessageCircle className="h-12 w-12 opacity-40" />
                <p className="mt-3 text-sm font-semibold">
                  Chọn một cuộc trò chuyện để bắt đầu
                </p>
              </div>
            ) : (
              <>
                {/* Header */}
                <div className="flex flex-wrap items-center justify-between gap-3 border-b border-stone-100 bg-[#FAF9F7] px-5 py-3.5 dark:border-stone-800 dark:bg-stone-950/50">
                  <div className="flex items-center gap-2.5">
                    <div className="flex h-9 w-9 items-center justify-center rounded-full bg-rose-100 text-rose-600 dark:bg-rose-950/60">
                      <Store className="h-4 w-4" />
                    </div>
                    <div>
                      <p className="text-sm font-bold text-stone-900 dark:text-stone-100">
                        {activeConv.buyerId === user?.id
                          ? activeConv.shop?.name ||
                            activeConv.seller?.displayName
                          : activeConv.buyer?.displayName}
                      </p>
                      <p className="text-[11px] text-[#006855] dark:text-emerald-400 font-medium">
                        {activeConv.buyerId === user?.id
                          ? 'Chủ gian hàng'
                          : 'Khách hàng đang hỏi mua'}
                      </p>
                    </div>
                  </div>

                  {activeConv.product && (
                    <Link
                      href={`/products/${activeConv.product.slug}`}
                      className="flex items-center gap-2 rounded-xl border border-stone-200 bg-white px-2.5 py-1.5 text-xs hover:border-rose-300 dark:border-stone-700 dark:bg-stone-900"
                    >
                      {activeConv.product.thumbnailUrl && (
                        <img
                          src={activeConv.product.thumbnailUrl}
                          alt=""
                          className="h-7 w-7 rounded-lg object-cover"
                        />
                      )}
                      <div className="max-w-[160px] truncate">
                        <p className="truncate font-semibold text-stone-800 dark:text-stone-200">
                          {activeConv.product.name}
                        </p>
                        <p className="price-num text-[11px] font-bold text-rose-600">
                          {formatCurrency(
                            activeConv.product.salePrice ??
                              activeConv.product.price,
                          )}
                        </p>
                      </div>
                      <ExternalLink className="h-3.5 w-3.5 text-stone-400" />
                    </Link>
                  )}
                </div>

                {/* Messages */}
                <div className="flex-1 space-y-3 overflow-y-auto p-5">
                  {loadingMsgs ? (
                    <p className="text-center text-xs text-stone-400">
                      Đang tải tin nhắn...
                    </p>
                  ) : (
                    messages.map((m) => {
                      const isMine = m.senderId === user?.id;
                      return (
                        <div
                          key={m.id}
                          className={`flex flex-col ${isMine ? 'items-end' : 'items-start'}`}
                        >
                          <div
                            className={`max-w-[75%] rounded-2xl px-4 py-2.5 text-sm leading-relaxed ${
                              isMine
                                ? 'rounded-br-sm bg-rose-600 text-white'
                                : 'rounded-bl-sm bg-[#F4F1EC] text-stone-800 dark:bg-stone-800 dark:text-stone-100'
                            }`}
                          >
                            {m.content}
                          </div>
                          <span className="mt-1 text-[10px] text-stone-400">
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

                {/* Input */}
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    if (!text.trim() || sendMutation.isPending) return;
                    sendMutation.mutate(text.trim());
                  }}
                  className="flex items-center gap-2 border-t border-stone-100 p-4 dark:border-stone-800"
                >
                  <input
                    type="text"
                    value={text}
                    onChange={(e) => setText(e.target.value)}
                    placeholder="Nhập tin nhắn trả lời..."
                    className="h-10 flex-1 rounded-full border border-stone-200 bg-[#FAF9F7] px-4 text-sm text-stone-900 focus:border-rose-500 focus:bg-white focus:outline-none dark:border-stone-700 dark:bg-stone-800 dark:text-stone-100"
                  />
                  <Button
                    type="submit"
                    disabled={!text.trim() || sendMutation.isPending}
                    className="rounded-full px-5"
                  >
                    <Send className="mr-1.5 h-4 w-4" />
                    Gửi
                  </Button>
                </form>
              </>
            )}
          </div>
        </div>
      </div>
    </StoreLayout>
  );
}
