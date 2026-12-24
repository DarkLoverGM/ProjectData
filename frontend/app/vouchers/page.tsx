'use client';

import * as React from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import type { AxiosError } from 'axios';
import { Ticket, Plus, Store, Trash2, ShoppingCart } from 'lucide-react';
import { toast } from 'sonner';
import { api } from '@/lib/api';
import type { WalletCoupon, WalletCouponStatus } from '@/lib/types';
import { formatCurrency, formatDate } from '@/lib/utils';
import { useAuthStore } from '@/store/useAuthStore';
import { StoreLayout } from '@/components/layout/StoreLayout';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Tabs } from '@/components/ui/tabs';

type TabId = 'usable' | 'used' | 'invalid';

const TAB_OF: Record<WalletCouponStatus, TabId> = {
  usable: 'usable',
  upcoming: 'usable',
  used: 'used',
  expired: 'invalid',
  exhausted: 'invalid',
  disabled: 'invalid',
};

const STATUS_LABEL: Record<WalletCouponStatus, string> = {
  usable: 'Dùng được',
  upcoming: 'Sắp diễn ra',
  used: 'Đã dùng',
  expired: 'Hết hạn',
  exhausted: 'Hết lượt',
  disabled: 'Ngừng áp dụng',
};

type ApiError = AxiosError<{ message?: string | string[] }>;
const errorMessage = (err: ApiError, fallback: string) => {
  const m = err.response?.data?.message;
  return (Array.isArray(m) ? m[0] : m) || fallback;
};

function discountText(item: WalletCoupon) {
  const c = item.coupon;
  if (c.discountType === 'percent') {
    const max = c.maxDiscountAmount ? ` (tối đa ${formatCurrency(c.maxDiscountAmount)})` : '';
    return `Giảm ${Number(c.discountValue)}%${max}`;
  }
  return `Giảm ${formatCurrency(c.discountValue)}`;
}

/** Ngày hết hạn gần nhất lên trước; mã không có hạn xếp cuối */
const byExpiry = (a: WalletCoupon, b: WalletCoupon) =>
  (a.coupon.endDate ? new Date(a.coupon.endDate).getTime() : Infinity) -
  (b.coupon.endDate ? new Date(b.coupon.endDate).getTime() : Infinity);

export default function VouchersPage() {
  const router = useRouter();
  const queryClient = useQueryClient();
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated);
  const [tab, setTab] = React.useState<TabId>('usable');
  const [code, setCode] = React.useState('');

  const { data: wallet = [], isLoading } = useQuery<WalletCoupon[]>({
    queryKey: ['coupons', 'wallet'],
    queryFn: async () => (await api.get('/coupons/wallet')).data,
    enabled: isAuthenticated,
  });

  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ['coupons'] });
  };

  const saveMutation = useMutation({
    mutationFn: async (value: string) =>
      (await api.post<WalletCoupon>('/coupons/wallet', { code: value })).data,
    onSuccess: (item) => {
      setCode('');
      setTab(TAB_OF[item.status]);
      invalidate();
      toast.success(`Đã lưu mã ${item.coupon.code} vào kho`);
    },
    onError: (err: ApiError) => toast.error(errorMessage(err, 'Không lưu được mã')),
  });

  const removeMutation = useMutation({
    mutationFn: async (couponId: string) => api.delete(`/coupons/wallet/${couponId}`),
    onSuccess: () => {
      invalidate();
      toast.success('Đã bỏ mã khỏi kho');
    },
    onError: (err: ApiError) => toast.error(errorMessage(err, 'Không bỏ được mã')),
  });

  if (!isAuthenticated) {
    return (
      <StoreLayout>
        <div className="mx-auto max-w-md rounded-2xl border bg-white p-10 text-center dark:border-stone-800 dark:bg-stone-900">
          <p className="text-sm font-semibold">Vui lòng đăng nhập để xem kho voucher</p>
          <Link href="/login" className="mt-4 inline-block">
            <Button size="sm">Đăng nhập</Button>
          </Link>
        </div>
      </StoreLayout>
    );
  }

  const groups: Record<TabId, WalletCoupon[]> = {
    usable: [],
    used: [],
    invalid: [],
  };
  for (const item of wallet) groups[TAB_OF[item.status]].push(item);
  groups.usable.sort(byExpiry);
  const items = groups[tab];

  return (
    <StoreLayout>
      <div className="mx-auto max-w-3xl space-y-5">
        <div className="flex flex-col gap-4 rounded-2xl border border-stone-200/80 bg-white p-5 shadow-sm sm:flex-row sm:items-center sm:justify-between dark:border-stone-800 dark:bg-stone-900">
          <div className="flex items-center gap-3">
            <div className="flex h-11 w-11 items-center justify-center rounded-2xl bg-rose-50 text-rose-600 dark:bg-rose-950/50">
              <Ticket className="h-5 w-5" />
            </div>
            <div>
              <h1 className="text-lg font-bold text-stone-900 dark:text-stone-100">Kho voucher</h1>
              <p className="text-xs text-stone-500">
                Mã đã lưu và mã đã dùng ở các đơn hàng của bạn
              </p>
            </div>
          </div>
          <form
            className="flex gap-2"
            onSubmit={(e) => {
              e.preventDefault();
              if (code.trim()) saveMutation.mutate(code.trim());
            }}
          >
            <Input
              value={code}
              onChange={(e) => setCode(e.target.value.toUpperCase())}
              placeholder="Nhập mã để lưu"
              maxLength={50}
              className="w-44 font-mono"
            />
            <Button type="submit" size="sm" disabled={!code.trim() || saveMutation.isPending}>
              <Plus className="mr-1 h-4 w-4" />
              Lưu
            </Button>
          </form>
        </div>

        <Tabs
          activeTab={tab}
          onChange={(id) => setTab(id as TabId)}
          tabs={[
            { id: 'usable', label: 'Có thể dùng', badge: groups.usable.length },
            { id: 'used', label: 'Đã dùng', badge: groups.used.length },
            {
              id: 'invalid',
              label: 'Hết hạn / Không dùng được',
              badge: groups.invalid.length,
            },
          ]}
        />

        {isLoading ? (
          <p className="py-10 text-center text-sm text-stone-400">Đang tải...</p>
        ) : items.length === 0 ? (
          <div className="rounded-2xl border border-dashed border-stone-300 p-10 text-center text-sm text-stone-500 dark:border-stone-700">
            {tab === 'usable' ? (
              <>
                Chưa có mã nào dùng được.{' '}
                <Link href="/" className="font-semibold text-rose-600 hover:underline">
                  Xem voucher đang mở
                </Link>
              </>
            ) : tab === 'used' ? (
              'Bạn chưa dùng mã nào.'
            ) : (
              'Không có mã hết hạn.'
            )}
          </div>
        ) : (
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            {items.map((item) => {
              const c = item.coupon;
              const active = item.status === 'usable';
              const muted = tab !== 'usable';
              return (
                <div
                  key={c.id}
                  className={`flex flex-col justify-between gap-3 rounded-2xl border border-dashed p-4 ${
                    muted
                      ? 'border-stone-300 bg-stone-50 dark:border-stone-700 dark:bg-stone-900/60'
                      : 'border-rose-300 bg-white dark:border-rose-900/70 dark:bg-stone-900'
                  }`}
                >
                  <div className="space-y-1">
                    <div className="flex items-start justify-between gap-2">
                      <p
                        className={`font-mono text-sm font-extrabold ${
                          muted ? 'text-stone-400 line-through' : 'text-rose-600 dark:text-rose-400'
                        }`}
                      >
                        {c.code}
                      </p>
                      <span
                        className={`shrink-0 rounded-full px-2 py-0.5 text-[10px] font-bold ${
                          active
                            ? 'bg-emerald-50 text-emerald-700 dark:bg-emerald-950/40 dark:text-emerald-300'
                            : item.status === 'upcoming'
                              ? 'bg-amber-50 text-amber-700 dark:bg-amber-950/40 dark:text-amber-300'
                              : 'bg-stone-200 text-stone-600 dark:bg-stone-800 dark:text-stone-300'
                        }`}
                      >
                        {STATUS_LABEL[item.status]}
                      </span>
                    </div>
                    <p className="text-sm font-semibold text-stone-800 dark:text-stone-200">
                      {discountText(item)}
                    </p>
                    {c.description && (
                      <p className="text-xs text-stone-500 line-clamp-2">{c.description}</p>
                    )}
                    <div className="space-y-0.5 text-[11px] text-stone-500">
                      {Number(c.minOrderAmount) > 0 && (
                        <p>Đơn tối thiểu {formatCurrency(c.minOrderAmount)}</p>
                      )}
                      <p className="flex items-center gap-1">
                        <Store className="h-3 w-3" />
                        {c.shop ? `Mã của shop ${c.shop.name}` : 'Mã do sàn tài trợ'}
                      </p>
                      {item.status === 'upcoming' && c.startDate && (
                        <p>Áp dụng từ {formatDate(c.startDate)}</p>
                      )}
                      {c.endDate && item.status !== 'used' && <p>HSD: {formatDate(c.endDate)}</p>}
                      {item.usedOrder && (
                        <p>
                          Đã dùng ở đơn{' '}
                          <Link
                            href="/orders"
                            className="font-semibold text-rose-600 hover:underline"
                          >
                            {item.usedOrder.orderCode}
                          </Link>{' '}
                          ngày {formatDate(item.usedOrder.createdAt)}
                        </p>
                      )}
                    </div>
                  </div>

                  {item.savedAt && item.status !== 'used' && (
                    <div className="flex justify-end gap-2">
                      <Button
                        size="sm"
                        variant="ghost"
                        className="h-8 px-2 text-xs text-stone-500"
                        disabled={removeMutation.isPending}
                        onClick={() => removeMutation.mutate(c.id)}
                      >
                        <Trash2 className="mr-1 h-3.5 w-3.5" />
                        Bỏ lưu
                      </Button>
                      {active && (
                        <Button
                          size="sm"
                          className="h-8 px-3 text-xs"
                          onClick={() => router.push(`/cart?coupon=${encodeURIComponent(c.code)}`)}
                        >
                          <ShoppingCart className="mr-1 h-3.5 w-3.5" />
                          Dùng ngay
                        </Button>
                      )}
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        )}
      </div>
    </StoreLayout>
  );
}
