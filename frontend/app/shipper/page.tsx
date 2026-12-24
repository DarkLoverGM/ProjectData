'use client';

import * as React from 'react';
import Link from 'next/link';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Truck,
  MapPin,
  Camera,
  CheckCircle2,
  Package,
  Phone,
} from 'lucide-react';
import { api } from '@/lib/api';
import { Order, PaginatedResponse } from '@/lib/types';
import { formatCurrency, formatDate, ORDER_STATUS_META } from '@/lib/utils';
import { useAuthStore } from '@/store/useAuthStore';
import { StoreLayout } from '@/components/layout/StoreLayout';
import { Button } from '@/components/ui/button';
import { ImageUpload } from '@/components/ui/image-upload';
import { Input } from '@/components/ui/input';
import { Modal } from '@/components/ui/modal';
import { Tabs } from '@/components/ui/tabs';
import { toast } from 'sonner';

export default function ShipperPage() {
  const queryClient = useQueryClient();
  const user = useAuthStore((s) => s.user);
  const canAccess = user?.role === 'shipper' || user?.role === 'admin';

  const [statusTab, setStatusTab] = React.useState('all');
  const [confirmOrder, setConfirmOrder] = React.useState<Order | null>(null);
  const [proofUrl, setProofUrl] = React.useState('');
  const [deliveryNote, setDeliveryNote] = React.useState('');

  const { data, isLoading } = useQuery<PaginatedResponse<Order>>({
    queryKey: ['shipper', 'orders', statusTab],
    queryFn: async () => {
      const qs = statusTab !== 'all' ? `?status=${statusTab}` : '';
      return (await api.get(`/orders/shipper/list${qs}`)).data;
    },
    enabled: canAccess,
  });

  const pickupMutation = useMutation({
    mutationFn: async (orderId: string) =>
      (await api.patch(`/orders/${orderId}/pickup`)).data,
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['shipper', 'orders'] });
      toast.success('Đã nhận đơn! Bắt đầu giao hàng.');
    },
    onError: (e: any) =>
      toast.error(e.response?.data?.message || 'Không thể nhận đơn'),
  });

  const confirmDeliveryMutation = useMutation({
    mutationFn: async () => {
      if (!confirmOrder) return;
      return (
        await api.patch(`/orders/${confirmOrder.id}/confirm-delivery`, {
          deliveryProofUrl: proofUrl.trim(),
          note: deliveryNote.trim() || undefined,
        })
      ).data;
    },
    onSuccess: () => {
      setConfirmOrder(null);
      setProofUrl('');
      setDeliveryNote('');
      queryClient.invalidateQueries({ queryKey: ['shipper', 'orders'] });
      toast.success('Đã gửi ảnh & tự động xác nhận giao hàng thành công!');
    },
    onError: (e: any) =>
      toast.error(
        e.response?.data?.message || 'URL hình ảnh không hợp lệ hoặc có lỗi',
      ),
  });

  if (!canAccess) {
    return (
      <StoreLayout>
        <div className="mx-auto max-w-md rounded-2xl border bg-white p-10 text-center dark:border-slate-800 dark:bg-slate-900">
          <Truck className="mx-auto h-10 w-10 text-emerald-500" />
          <h1 className="mt-3 text-base font-bold">
            Khu vực dành riêng cho Shipper
          </h1>
          <p className="mt-1 text-xs text-slate-500">
            Đăng nhập bằng tài khoản{' '}
            <span className="font-mono text-emerald-600">
              shipper@shopnova.vn
            </span>{' '}
            / <span className="font-mono">password123</span> để thử nghiệm.
          </p>
          <Link href="/login" className="mt-4 inline-block">
            <Button size="sm">Đăng nhập Shipper</Button>
          </Link>
        </div>
      </StoreLayout>
    );
  }

  const orders = data?.items ?? [];

  return (
    <StoreLayout>
      <div className="space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-emerald-100 text-emerald-700 dark:bg-emerald-950 dark:text-emerald-300">
              <Truck className="h-5 w-5" />
            </div>
            <div>
              <h1 className="text-xl font-bold text-slate-900 dark:text-slate-100">
                Cổng giao vận Shipper
              </h1>
              <p className="text-xs text-slate-500">
                Nhận đơn đã xác nhận và chụp ảnh giao hàng để hệ thống tự động hoàn tất đơn
              </p>
            </div>
          </div>
        </div>

        <Tabs
          activeTab={statusTab}
          onChange={setStatusTab}
          tabs={[
            { id: 'all', label: 'Tất cả' },
            { id: 'confirmed', label: 'Chờ lấy hàng' },
            { id: 'shipping', label: 'Đang đi giao' },
            { id: 'delivered', label: 'Đã hoàn tất' },
          ]}
        />

        {isLoading ? (
          <div className="space-y-3">
            {[1, 2].map((i) => (
              <div
                key={i}
                className="h-36 rounded-2xl bg-slate-200 dark:bg-slate-800 animate-pulse"
              />
            ))}
          </div>
        ) : orders.length === 0 ? (
          <div className="rounded-2xl border border-slate-200 bg-white p-10 text-center text-sm text-slate-500 dark:border-slate-800 dark:bg-slate-900">
            Chưa có đơn hàng nào ở trạng thái này. (Admin cần xác nhận đơn từ &quot;Chờ xác nhận&quot; → &quot;Đã xác nhận&quot; để hiện ở đây.)
          </div>
        ) : (
          <div className="space-y-4">
            {orders.map((order) => (
              <div
                key={order.id}
                className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900"
              >
                <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 pb-3 dark:border-slate-800">
                  <div>
                    <span className="font-mono text-sm font-bold text-indigo-600">
                      {order.orderCode}
                    </span>
                    <span className="ml-3 text-xs text-slate-400">
                      {formatDate(order.createdAt)}
                    </span>
                  </div>
                  <span
                    className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${ORDER_STATUS_META[order.status].color}`}
                  >
                    {ORDER_STATUS_META[order.status].label}
                  </span>
                </div>

                <div className="mt-3 grid grid-cols-1 gap-4 md:grid-cols-2">
                  <div className="space-y-1.5 text-xs text-slate-600 dark:text-slate-300">
                    <p className="font-semibold text-sm text-slate-900 dark:text-slate-100">
                      {order.shippingName}
                    </p>
                    <p className="flex items-center gap-1.5">
                      <Phone className="h-3.5 w-3.5 text-slate-400" />
                      {order.shippingPhone}
                    </p>
                    <p className="flex items-center gap-1.5">
                      <MapPin className="h-3.5 w-3.5 text-slate-400" />
                      {order.shippingAddress}
                    </p>
                    <p className="flex items-center gap-1.5">
                      <Package className="h-3.5 w-3.5 text-slate-400" />
                      {order.orderDetails?.length || 0} sản phẩm · Thu hộ:{' '}
                      <strong className="text-indigo-600">
                        {order.paymentStatus === 'paid'
                          ? '0đ (Đã thanh toán)'
                          : formatCurrency(order.totalAmount)}
                      </strong>
                    </p>
                  </div>

                  <div className="flex flex-col items-start justify-center gap-2 md:items-end">
                    {order.status === 'confirmed' && (
                      <Button
                        size="sm"
                        isLoading={
                          pickupMutation.isPending &&
                          pickupMutation.variables === order.id
                        }
                        onClick={() => pickupMutation.mutate(order.id)}
                      >
                        <Truck className="mr-1.5 h-4 w-4" />
                        Nhận đi giao đơn này
                      </Button>
                    )}

                    {(order.status === 'shipping' ||
                      order.status === 'confirmed') && (
                      <Button
                        size="sm"
                        variant={
                          order.status === 'shipping' ? 'default' : 'outline'
                        }
                        onClick={() => setConfirmOrder(order)}
                      >
                        <Camera className="mr-1.5 h-4 w-4" />
                        Gửi ảnh xác nhận đã giao
                      </Button>
                    )}

                    {order.deliveryProofUrl && (
                      <a
                        href={order.deliveryProofUrl}
                        target="_blank"
                        rel="noreferrer"
                        className="inline-flex items-center gap-1.5 text-xs font-semibold text-emerald-600 hover:underline"
                      >
                        <CheckCircle2 className="h-4 w-4" />
                        Xem ảnh bằng chứng giao hàng
                      </a>
                    )}
                  </div>
                </div>
              </div>
            ))}
          </div>
        )}
      </div>

      {/* Confirm Delivery Modal */}
      <Modal
        isOpen={!!confirmOrder}
        onClose={() => setConfirmOrder(null)}
        title={`Xác nhận giao đơn ${confirmOrder?.orderCode ?? ''}`}
        description="Gửi đường dẫn ảnh chụp giao hàng thành công để tự động hoàn tất đơn"
        maxWidth="md"
      >
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (!proofUrl.trim()) return;
            confirmDeliveryMutation.mutate();
          }}
          className="space-y-4"
        >
          <ImageUpload
            label="Ảnh bằng chứng giao hàng *"
            value={proofUrl}
            onChange={setProofUrl}
            placeholder="Bấm để chọn hoặc chụp ảnh giao hàng từ thiết bị"
          />

          <div>
            <label className="text-xs font-semibold">Ghi chú giao hàng</label>
            <Input
              placeholder="Đã giao tận tay khách hàng..."
              value={deliveryNote}
              onChange={(e) => setDeliveryNote(e.target.value)}
              className="mt-1"
            />
          </div>

          <div className="flex justify-end gap-2 pt-2">
            <Button
              type="button"
              variant="ghost"
              onClick={() => setConfirmOrder(null)}
            >
              Hủy
            </Button>
            <Button
              type="submit"
              isLoading={confirmDeliveryMutation.isPending}
              disabled={!proofUrl.trim()}
            >
              <CheckCircle2 className="mr-1.5 h-4 w-4" />
              Xác nhận đã giao
            </Button>
          </div>
        </form>
      </Modal>
    </StoreLayout>
  );
}
