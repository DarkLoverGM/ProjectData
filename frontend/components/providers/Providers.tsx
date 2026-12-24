'use client';

import * as React from 'react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { Toaster, toast } from 'sonner';
import { useAuthStore } from '@/store/useAuthStore';
import { CartItem, useCartStore } from '@/store/useCartStore';
import { getSocket } from '@/lib/socket';
import { Order } from '@/lib/types';
import { formatCurrency, ORDER_STATUS_META } from '@/lib/utils';
import { AssistantChatWidget } from '@/components/shop/AssistantChatWidget';

export function Providers({ children }: { children: React.ReactNode }) {
  const [queryClient] = React.useState(
    () =>
      new QueryClient({
        defaultOptions: {
          queries: {
            staleTime: 1000 * 60 * 2,
            refetchOnWindowFocus: false,
            retry: 1,
          },
        },
      }),
  );

  const initializeAuth = useAuthStore((s) => s.initialize);
  const isHydrated = useAuthStore((s) => s.isHydrated);
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated);
  const accessToken = useAuthStore((s) => s.accessToken);
  const initializeCart = useCartStore((s) => s.initialize);
  const enterCartServerMode = useCartStore((s) => s.enterServerMode);
  const leaveCartServerMode = useCartStore((s) => s.leaveServerMode);
  const applyServerCart = useCartStore((s) => s.applyServerCart);
  const refreshCart = useCartStore((s) => s.refresh);

  React.useEffect(() => {
    initializeAuth();
    initializeCart();
  }, [initializeAuth, initializeCart]);

  // Đã đăng nhập: giỏ trên server là nguồn chính (giỏ khách được gộp vào một lần).
  // Chỉ chạy khi trạng thái đăng nhập đổi, không chạy lại mỗi lần làm mới access token.
  React.useEffect(() => {
    if (!isHydrated) return;
    if (isAuthenticated) void enterCartServerMode();
    else leaveCartServerMode();
  }, [isHydrated, isAuthenticated, enterCartServerMode, leaveCartServerMode]);

  // Kết nối WebSocket realtime cho đơn hàng & giỏ hàng (Admin NOC & Khách hàng)
  React.useEffect(() => {
    if (!isHydrated) return;
    const socket = getSocket();

    const handleNewOrder = (order: Order) => {
      queryClient.invalidateQueries({ queryKey: ['admin'] });
      toast.info(
        `Đơn hàng mới ${order.orderCode} từ ${order.shippingName} (${formatCurrency(order.totalAmount)})`,
      );
    };

    const handleOrderUpdated = (order: Order) => {
      queryClient.invalidateQueries({ queryKey: ['orders'] });
      queryClient.invalidateQueries({ queryKey: ['admin'] });
      const meta = ORDER_STATUS_META[order.status];
      toast.success(
        `Đơn hàng ${order.orderCode} đã chuyển sang: ${meta?.label ?? order.status}`,
      );
    };

    const handleCartUpdated = (items: CartItem[]) => {
      applyServerCart(items);
    };
    // Kết nối (lại) socket: có thể đã lỡ cập nhật giỏ trong lúc mất kết nối
    const handleConnect = () => {
      void refreshCart();
    };

    const handleNewComplaint = (c: { subject?: string }) => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'complaints'] });
      toast.warning(`Khiếu nại mới: ${c.subject || 'Khách hàng cần hỗ trợ'}`);
    };

    const handleComplaintReplied = (c: { subject?: string }) => {
      queryClient.invalidateQueries({ queryKey: ['complaints'] });
      queryClient.invalidateQueries({ queryKey: ['admin', 'complaints'] });
      toast.success(`Khiếu nại "${c.subject || ''}" đã nhận được phản hồi!`);
    };

    socket.on('order:new', handleNewOrder);
    socket.on('order:updated', handleOrderUpdated);
    socket.on('cart:updated', handleCartUpdated);
    socket.on('connect', handleConnect);
    socket.on('complaint:new', handleNewComplaint);
    socket.on('complaint:replied', handleComplaintReplied);

    return () => {
      socket.off('order:new', handleNewOrder);
      socket.off('order:updated', handleOrderUpdated);
      socket.off('cart:updated', handleCartUpdated);
      socket.off('connect', handleConnect);
      socket.off('complaint:new', handleNewComplaint);
      socket.off('complaint:replied', handleComplaintReplied);
    };
  }, [isHydrated, accessToken, queryClient, applyServerCart, refreshCart]);

  if (!isHydrated) {
    return (
      <div className="flex h-screen w-full items-center justify-center bg-slate-50 dark:bg-slate-950">
        <div className="flex flex-col items-center gap-3">
          <div className="h-10 w-10 animate-spin rounded-full border-4 border-indigo-600 border-t-transparent" />
          <span className="text-sm font-medium text-slate-500">
            Đang tải cửa hàng...
          </span>
        </div>
      </div>
    );
  }

  return (
    <QueryClientProvider client={queryClient}>
      {children}
      <AssistantChatWidget />
      <Toaster position="top-right" richColors closeButton />
    </QueryClientProvider>
  );
}
