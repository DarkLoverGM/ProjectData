'use client';

import * as React from 'react';
import Link from 'next/link';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { Package, XCircle, MapPin, CreditCard, QrCode, CheckCircle2 } from 'lucide-react';
import { api } from '@/lib/api';
import { Order, OrderStatus, PaginatedResponse } from '@/lib/types';
import {
  formatCurrency,
  formatDate,
  ORDER_STATUS_META,
  PAYMENT_METHOD_LABEL,
  PAYMENT_STATUS_META,
} from '@/lib/utils';
import { useAuthStore } from '@/store/useAuthStore';
import { StoreLayout } from '@/components/layout/StoreLayout';
import { Button } from '@/components/ui/button';
import { Modal } from '@/components/ui/modal';
import { Tabs } from '@/components/ui/tabs';
import { toast } from 'sonner';

export default function OrdersPage() {
  const queryClient = useQueryClient();
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated);
  const [statusFilter, setStatusFilter] = React.useState<string>('all');
  const [qrOrder, setQrOrder] = React.useState<Order | null>(null);

  const simulatePaymentMutation = useMutation({
    mutationFn: async (order: Order) =>
      (
        await api.post('/orders/payment-webhook', {
          orderCode: order.orderCode,
          amount: Number(order.totalAmount),
          content: `Thanh toan don ${order.orderCode}`,
          transactionId: `BANK-${Date.now().toString(36).toUpperCase()}`,
        })
      ).data,
    onSuccess: () => {
      setQrOrder(null);
      queryClient.invalidateQueries({ queryKey: ['orders', 'me'] });
      toast.success('Hệ thống đã nhận tiền & tự động chuyển sang Đã thanh toán!');
    },
    onError: (err: any) => {
      toast.error(err.response?.data?.message || 'Lỗi xác nhận thanh toán');
    },
  });

  const { data, isLoading } = useQuery<PaginatedResponse<Order>>({
    queryKey: ['orders', 'me', statusFilter],
    queryFn: async () => {
      const qs = statusFilter !== 'all' ? `?status=${statusFilter}` : '';
      return (await api.get(`/orders/me${qs}`)).data;
    },
    enabled: isAuthenticated,
  });

  const cancelMutation = useMutation({
    mutationFn: async (orderId: string) => {
      await api.patch(`/orders/${orderId}/cancel`);
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['orders', 'me'] });
      toast.success('Đã hủy đơn hàng');
    },
    onError: (err: any) => {
      toast.error(err.response?.data?.message || 'Không thể hủy đơn hàng');
    },
  });

  if (!isAuthenticated) {
    return (
      <StoreLayout>
        <div className="mx-auto max-w-md rounded-2xl border bg-white p-10 text-center dark:border-slate-800 dark:bg-slate-900">
          <p className="text-sm font-semibold">Vui lòng đăng nhập để xem đơn hàng của bạn</p>
          <Link href="/login" className="mt-4 inline-block">
            <Button size="sm">Đăng nhập</Button>
          </Link>
        </div>
      </StoreLayout>
    );
  }

  const orders = data?.items ?? [];

  return (
    <StoreLayout>
      <div className="space-y-6">
        <div className="flex items-center gap-2.5">
          <Package className="h-6 w-6 text-indigo-600" />
          <h1 className="text-xl font-bold text-slate-900 dark:text-slate-100">
            Đơn hàng của tôi
          </h1>
        </div>

        <Tabs
          activeTab={statusFilter}
          onChange={setStatusFilter}
          tabs={[
            { id: 'all', label: 'Tất cả' },
            { id: 'pending', label: 'Chờ xác nhận' },
            { id: 'confirmed', label: 'Đã xác nhận' },
            { id: 'shipping', label: 'Đang giao' },
            { id: 'delivered', label: 'Đã giao' },
            { id: 'cancelled', label: 'Đã hủy' },
          ]}
        />

        {isLoading ? (
          <div className="space-y-4">
            {[1, 2].map((i) => (
              <div
                key={i}
                className="h-44 rounded-2xl bg-slate-200 dark:bg-slate-800 animate-pulse"
              />
            ))}
          </div>
        ) : orders.length === 0 ? (
          <div className="rounded-2xl border border-slate-200 bg-white p-12 text-center dark:border-slate-800 dark:bg-slate-900">
            <p className="text-sm text-slate-500">Chưa có đơn hàng nào.</p>
            <Link href="/products" className="mt-4 inline-block">
              <Button size="sm">Mua sắm ngay</Button>
            </Link>
          </div>
        ) : (
          <div className="space-y-4">
            {orders.map((order) => {
              const statusMeta = ORDER_STATUS_META[order.status as OrderStatus];
              const payMeta = PAYMENT_STATUS_META[order.paymentStatus];
              return (
                <div
                  key={order.id}
                  className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900"
                >
                  <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 pb-3 dark:border-slate-800">
                    <div>
                      <span className="font-mono text-sm font-bold text-slate-900 dark:text-slate-100">
                        {order.orderCode}
                      </span>
                      <span className="ml-3 text-xs text-slate-400">
                        Ngày đặt: {formatDate(order.createdAt)}
                      </span>
                    </div>
                    <div className="flex items-center gap-2">
                      <span
                        className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${payMeta.color}`}
                      >
                        {payMeta.label}
                      </span>
                      <span
                        className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${statusMeta.color}`}
                      >
                        {statusMeta.label}
                      </span>
                    </div>
                  </div>

                  {/* Order Details */}
                  <div className="divide-y divide-slate-100 py-2 dark:divide-slate-800">
                    {order.orderDetails?.map((d) => (
                      <div
                        key={d.id}
                        className="flex items-center justify-between gap-3 py-2.5 text-sm"
                      >
                        <div className="flex items-center gap-3 min-w-0">
                          <div className="h-12 w-12 shrink-0 overflow-hidden rounded-lg bg-slate-100 dark:bg-slate-800">
                            {d.productImage ? (
                              <img
                                src={d.productImage}
                                alt={d.productName}
                                className="h-full w-full object-cover"
                              />
                            ) : (
                              <div className="flex h-full w-full items-center justify-center text-slate-300">
                                <Package className="h-5 w-5" />
                              </div>
                            )}
                          </div>
                          <div className="min-w-0">
                            <p className="truncate font-semibold text-slate-800 dark:text-slate-200">
                              {d.productName}
                            </p>
                            <p className="text-xs text-slate-400">
                              {formatCurrency(d.unitPrice)} × {d.quantity}
                            </p>
                          </div>
                        </div>
                        <span className="font-semibold text-slate-900 dark:text-slate-100">
                          {formatCurrency(d.totalPrice)}
                        </span>
                      </div>
                    ))}
                  </div>

                  {/* Footer */}
                  <div className="mt-2 flex flex-wrap items-end justify-between gap-4 border-t border-slate-100 pt-3 text-xs text-slate-500 dark:border-slate-800">
                    <div className="space-y-1">
                      <p className="flex items-center gap-1.5">
                        <MapPin className="h-3.5 w-3.5 text-slate-400" />
                        {order.shippingName} · {order.shippingPhone} ·{' '}
                        {order.shippingAddress}
                      </p>
                      <p className="flex items-center gap-1.5">
                        <CreditCard className="h-3.5 w-3.5 text-slate-400" />
                        {PAYMENT_METHOD_LABEL[order.paymentMethod]}
                        {order.coupon && (
                          <span className="ml-2 rounded bg-indigo-50 px-1.5 py-0.5 font-mono text-[11px] text-indigo-600 dark:bg-indigo-950/60">
                            Mã: {order.coupon.code}
                          </span>
                        )}
                      </p>
                    </div>

                    <div className="flex flex-wrap items-center gap-3">
                      {order.deliveryProofUrl && (
                        <a
                          href={order.deliveryProofUrl}
                          target="_blank"
                          rel="noreferrer"
                          className="text-xs font-semibold text-emerald-600 hover:underline"
                        >
                          Ảnh giao hàng
                        </a>
                      )}
                      {order.paymentStatus === 'unpaid' &&
                        order.status !== 'cancelled' && (
                          <Button
                            size="sm"
                            onClick={() => setQrOrder(order)}
                            className="text-xs"
                          >
                            <QrCode className="mr-1.5 h-3.5 w-3.5" />
                            Thanh toán QR
                          </Button>
                        )}
                      <Link href={`/complaints?orderId=${order.id}`}>
                        <Button size="sm" variant="ghost" className="text-xs">
                          Khiếu nại
                        </Button>
                      </Link>
                      {order.status === 'pending' && (
                        <Button
                          size="sm"
                          variant="outline"
                          className="text-rose-600 border-rose-200 hover:bg-rose-50"
                          isLoading={
                            cancelMutation.isPending &&
                            cancelMutation.variables === order.id
                          }
                          onClick={() => cancelMutation.mutate(order.id)}
                        >
                          <XCircle className="mr-1.5 h-3.5 w-3.5" />
                          Hủy đơn
                        </Button>
                      )}
                      <div className="text-right">
                        <p className="text-[11px] text-slate-400">Tổng thanh toán</p>
                        <p className="text-base font-bold text-indigo-600 dark:text-indigo-400">
                          {formatCurrency(order.totalAmount)}
                        </p>
                      </div>
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>

      {/* VietQR Auto-Payment Modal */}
      <Modal
        isOpen={!!qrOrder}
        onClose={() => setQrOrder(null)}
        title={`Thanh toán đơn ${qrOrder?.orderCode ?? ''}`}
        description="Quét mã VietQR bằng app ngân hàng — hệ thống tự động xác nhận ngay khi nhận tiền"
        maxWidth="sm"
      >
        {qrOrder && (
          <div className="space-y-4 text-center">
            <div className="mx-auto w-56 overflow-hidden rounded-2xl border border-slate-200 bg-white p-2 shadow-sm">
              <img
                src={`https://img.vietqr.io/image/MB-0901234567-compact2.png?amount=${Math.round(Number(qrOrder.totalAmount))}&addInfo=${encodeURIComponent(qrOrder.orderCode)}`}
                alt="VietQR"
                className="h-auto w-full rounded-xl"
              />
            </div>

            <div className="rounded-xl bg-slate-50 p-3 text-left text-xs space-y-1 dark:bg-slate-800/60">
              <p>
                Số tiền:{' '}
                <strong className="text-indigo-600">
                  {formatCurrency(qrOrder.totalAmount)}
                </strong>
              </p>
              <p>
                Nội dung CK:{' '}
                <strong className="font-mono text-slate-900 dark:text-slate-100">
                  {qrOrder.orderCode}
                </strong>
              </p>
              <p className="text-[11px] text-slate-500">
                * Khi ngân hàng/SePay/Casso bắn webhook vào{' '}
                <code className="font-mono">POST /api/orders/payment-webhook</code>, đơn sẽ tự chuyển sang <strong>Đã thanh toán</strong>.
              </p>
            </div>

            <Button
              className="w-full"
              isLoading={simulatePaymentMutation.isPending}
              onClick={() => simulatePaymentMutation.mutate(qrOrder)}
            >
              <CheckCircle2 className="mr-1.5 h-4 w-4" />
              Giả lập ngân hàng báo có (Test Webhook)
            </Button>
          </div>
        )}
      </Modal>
    </StoreLayout>
  );
}
