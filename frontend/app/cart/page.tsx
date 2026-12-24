'use client';

import * as React from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useQuery, useMutation } from '@tanstack/react-query';
import {
  ShoppingCart,
  Trash2,
  Minus,
  Plus,
  Tag,
  CheckCircle2,
  ArrowRight,
  Package,
} from 'lucide-react';
import { api } from '@/lib/api';
import { PowChallenge, solvePowChallenge } from '@/lib/pow';
import { getSocket } from '@/lib/socket';
import { Coupon, Customer, Order, PaymentMethod } from '@/lib/types';
import { formatCurrency } from '@/lib/utils';
import { useAuthStore } from '@/store/useAuthStore';
import { useCartStore } from '@/store/useCartStore';
import { StoreLayout } from '@/components/layout/StoreLayout';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Textarea } from '@/components/ui/textarea';
import { toast } from 'sonner';

export default function CartPage() {
  const router = useRouter();
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated);
  const items = useCartStore((s) => s.items);
  const updateQuantity = useCartStore((s) => s.updateQuantity);
  const removeItem = useCartStore((s) => s.removeItem);
  const clearCart = useCartStore((s) => s.clearCart);
  const refreshCart = useCartStore((s) => s.refresh);

  // Mở trang giỏ: lấy lại giá & tồn kho mới nhất từ server
  React.useEffect(() => {
    void refreshCart();
  }, [refreshCart]);

  const [shippingName, setShippingName] = React.useState('');
  const [shippingPhone, setShippingPhone] = React.useState('');
  const [shippingAddress, setShippingAddress] = React.useState('');
  const [paymentMethod, setPaymentMethod] = React.useState<PaymentMethod>('cod');
  const [note, setNote] = React.useState('');

  const [couponCode, setCouponCode] = React.useState('');
  const [appliedCoupon, setAppliedCoupon] = React.useState<{
    code: string;
    discountAmount: number;
  } | null>(null);
  const [checkoutStage, setCheckoutStage] = React.useState<string | null>(null);

  React.useEffect(() => {
    const socket = getSocket();
    const handleQueueStatus = (data: {
      status: string;
      position: number;
      totalInQueue: number;
    }) => {
      if (data.status === 'queued') {
        setCheckoutStage(
          `Đang xếp hàng công bằng (vị trí #${data.position}/${data.totalInQueue})...`,
        );
      } else if (data.status === 'processing') {
        setCheckoutStage('Đang xác nhận tồn kho & tạo đơn hàng...');
      } else {
        setCheckoutStage(null);
      }
    };
    socket.on('queue:status', handleQueueStatus);
    return () => {
      socket.off('queue:status', handleQueueStatus);
    };
  }, []);

  // Auto-fill shipping info from customer profile
  const { data: customer } = useQuery<Customer>({
    queryKey: ['customer', 'me'],
    queryFn: async () => (await api.get('/customers/me')).data,
    enabled: isAuthenticated,
  });

  const { data: availableCoupons = [] } = useQuery<Coupon[]>({
    queryKey: ['coupons', 'available', isAuthenticated],
    queryFn: async () => (await api.get('/coupons/available')).data,
  });

  React.useEffect(() => {
    if (customer) {
      setShippingName((v) => v || customer.fullName || '');
      setShippingPhone((v) => v || customer.phone || '');
      const fullAddr = [
        customer.address,
        customer.ward,
        customer.district,
        customer.city,
      ]
        .filter(Boolean)
        .join(', ');
      setShippingAddress((v) => v || fullAddr);
    }
  }, [customer]);

  const subtotal = items.reduce((sum, i) => sum + i.price * i.quantity, 0);
  const shippingFee = subtotal >= 500000 || subtotal === 0 ? 0 : 30000;
  const discountAmount = appliedCoupon?.discountAmount ?? 0;
  const totalAmount = Math.max(0, subtotal - discountAmount + shippingFee);

  const validateCouponMutation = useMutation({
    mutationFn: async (codeOverride?: string) => {
      const codeToCheck = (codeOverride ?? couponCode).trim();
      const res = await api.post('/coupons/validate', {
        code: codeToCheck,
        orderAmount: subtotal,
      });
      return res.data;
    },
    onSuccess: (data) => {
      setCouponCode(data.coupon.code);
      setAppliedCoupon({
        code: data.coupon.code,
        discountAmount: data.discountAmount,
      });
      toast.success(
        `Áp dụng mã ${data.coupon.code} thành công (-${formatCurrency(data.discountAmount)})`,
      );
    },
    onError: (err: any) => {
      setAppliedCoupon(null);
      toast.error(err.response?.data?.message || 'Mã giảm giá không hợp lệ');
    },
  });

  // Trợ lý AI chuyển tới /cart?coupon=MA -> tự áp mã khi giỏ đã có hàng
  const couponFromUrlRef = React.useRef(false);
  React.useEffect(() => {
    if (couponFromUrlRef.current || subtotal <= 0) return;
    const code = new URLSearchParams(window.location.search).get('coupon');
    if (!code) return;
    couponFromUrlRef.current = true;
    window.history.replaceState(null, '', '/cart');
    validateCouponMutation.mutate(code);
  }, [subtotal, validateCouponMutation]);

  // Tự động kiểm tra lại mã đang xài mỗi khi tổng tiền giỏ hàng thay đổi
  React.useEffect(() => {
    if (!appliedCoupon || subtotal <= 0) return;
    let cancelled = false;
    api
      .post('/coupons/validate', {
        code: appliedCoupon.code,
        orderAmount: subtotal,
      })
      .then((res) => {
        if (!cancelled) {
          setAppliedCoupon({
            code: res.data.coupon.code,
            discountAmount: res.data.discountAmount,
          });
        }
      })
      .catch((err: any) => {
        if (!cancelled) {
          setAppliedCoupon(null);
          toast.warning(
            err.response?.data?.message ||
              `Mã ${appliedCoupon.code} không còn đủ điều kiện và đã được gỡ bỏ`,
          );
        }
      });
    return () => {
      cancelled = true;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [subtotal]);

  const idempotencyKeyRef = React.useRef<string>('');
  React.useEffect(() => {
    idempotencyKeyRef.current =
      typeof crypto !== 'undefined' && crypto.randomUUID
        ? crypto.randomUUID()
        : `idem-${Date.now()}-${Math.random().toString(36).slice(2)}`;
  }, [items, appliedCoupon?.code]);

  const checkoutMutation = useMutation({
    mutationFn: async () => {
      setCheckoutStage('Đang xác thực chống bot (Proof-of-Work)...');
      const challengeRes = await api.get<PowChallenge>('/orders/pow-challenge');
      const pow = await solvePowChallenge(challengeRes.data);

      setCheckoutStage('Đang vào hàng đợi mua hàng công bằng...');
      const res = await api.post<Order & { splitOrders?: Order[] }>(
        '/orders',
        {
          items: items.map((i) => ({
            productId: i.productId,
            quantity: i.quantity,
          })),
          shippingName: shippingName.trim(),
          shippingPhone: shippingPhone.trim(),
          shippingAddress: shippingAddress.trim(),
          paymentMethod,
          couponCode: appliedCoupon?.code,
          note: note.trim() || undefined,
          pow,
        },
        {
          headers: { 'Idempotency-Key': idempotencyKeyRef.current },
        },
      );
      return res.data;
    },
    onSuccess: (order) => {
      setCheckoutStage(null);
      // Server đã làm trống giỏ trong cùng transaction tạo đơn
      void refreshCart();
      const count = order.splitOrders?.length ?? 1;
      toast.success(
        count > 1
          ? `Đặt hàng thành công! Đã tách thành ${count} đơn theo từng gian hàng.`
          : `Đặt hàng thành công! Mã đơn: ${order.orderCode}`,
      );
      router.push('/orders');
    },
    onError: (err: any) => {
      setCheckoutStage(null);
      toast.error(
        err.response?.data?.message || 'Không thể đặt hàng, vui lòng thử lại',
      );
    },
  });

  const handleCheckout = (e: React.FormEvent) => {
    e.preventDefault();
    if (!isAuthenticated) {
      toast.error('Vui lòng đăng nhập để đặt hàng');
      router.push('/login');
      return;
    }
    if (!shippingName.trim() || !shippingPhone.trim() || !shippingAddress.trim()) {
      toast.error('Vui lòng điền đầy đủ thông tin nhận hàng');
      return;
    }
    checkoutMutation.mutate();
  };

  if (items.length === 0) {
    return (
      <StoreLayout>
        <div className="mx-auto max-w-lg rounded-3xl border border-slate-200 bg-white p-12 text-center shadow-sm dark:border-slate-800 dark:bg-slate-900">
          <div className="mx-auto flex h-16 w-16 items-center justify-center rounded-2xl bg-indigo-50 text-indigo-600 dark:bg-indigo-950/60">
            <ShoppingCart className="h-8 w-8" />
          </div>
          <h1 className="mt-4 text-lg font-bold text-slate-900 dark:text-slate-100">
            Giỏ hàng của bạn đang trống
          </h1>
          <p className="mt-1 text-xs text-slate-400">
            Hãy khám phá các sản phẩm tuyệt vời và thêm vào giỏ hàng nhé!
          </p>
          <Link href="/products" className="mt-5 inline-block">
            <Button>
              Tiếp tục mua sắm
              <ArrowRight className="ml-2 h-4 w-4" />
            </Button>
          </Link>
        </div>
      </StoreLayout>
    );
  }

  return (
    <StoreLayout>
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
        {/* Left: Cart Items */}
        <div className="space-y-4 lg:col-span-2">
          <div className="flex items-center justify-between">
            <h1 className="text-xl font-bold text-slate-900 dark:text-slate-100">
              Giỏ hàng ({items.reduce((s, i) => s + i.quantity, 0)} sản phẩm)
            </h1>
            <button
              onClick={clearCart}
              className="text-xs font-medium text-rose-500 hover:underline cursor-pointer"
            >
              Xóa toàn bộ
            </button>
          </div>

          <div className="divide-y divide-slate-100 rounded-2xl border border-slate-200/80 bg-white shadow-sm dark:divide-slate-800 dark:border-slate-800 dark:bg-slate-900">
            {items.map((item) => (
              <div
                key={item.productId}
                className="flex items-center gap-4 p-4"
              >
                <Link
                  href={`/products/${item.slug}`}
                  className="h-20 w-20 shrink-0 overflow-hidden rounded-xl bg-slate-100 dark:bg-slate-800"
                >
                  {item.image ? (
                    <img
                      src={item.image}
                      alt={item.name}
                      className="h-full w-full object-cover"
                    />
                  ) : (
                    <div className="flex h-full w-full items-center justify-center text-slate-300">
                      <Package className="h-8 w-8" />
                    </div>
                  )}
                </Link>

                <div className="min-w-0 flex-1">
                  <Link
                    href={`/products/${item.slug}`}
                    className="line-clamp-1 font-semibold text-sm text-slate-900 hover:text-indigo-600 dark:text-slate-100"
                  >
                    {item.name}
                  </Link>
                  <p className="mt-1 text-sm font-bold text-indigo-600 dark:text-indigo-400">
                    {formatCurrency(item.price)}
                  </p>
                  <div className="mt-2 flex items-center gap-3">
                    <div className="flex items-center rounded-lg border border-slate-200 dark:border-slate-700">
                      <button
                        type="button"
                        onClick={() =>
                          updateQuantity(item.productId, item.quantity - 1)
                        }
                        className="p-1.5 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
                      >
                        <Minus className="h-3.5 w-3.5" />
                      </button>
                      <span className="w-8 text-center text-xs font-semibold">
                        {item.quantity}
                      </span>
                      <button
                        type="button"
                        onClick={() =>
                          updateQuantity(item.productId, item.quantity + 1)
                        }
                        className="p-1.5 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
                      >
                        <Plus className="h-3.5 w-3.5" />
                      </button>
                    </div>

                    <button
                      type="button"
                      onClick={() => removeItem(item.productId)}
                      className="text-slate-400 hover:text-rose-500 cursor-pointer"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                </div>

                <div className="hidden text-right sm:block">
                  <p className="text-sm font-bold text-slate-900 dark:text-slate-100">
                    {formatCurrency(item.price * item.quantity)}
                  </p>
                </div>
              </div>
            ))}
          </div>
        </div>

        {/* Right: Checkout & Coupon */}
        <form
          onSubmit={handleCheckout}
          className="space-y-4 rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900 h-fit"
        >
          <h2 className="text-base font-bold text-slate-900 dark:text-slate-100">
            Thông tin thanh toán
          </h2>

          {/* Coupon */}
          <div>
            <div className="flex items-center justify-between">
              <label className="text-xs font-semibold text-slate-600 dark:text-slate-300">
                Mã giảm giá
              </label>
              {isAuthenticated && (
                <Link
                  href="/vouchers"
                  className="text-[11px] font-semibold text-indigo-600 hover:underline dark:text-indigo-400"
                >
                  Kho voucher của tôi →
                </Link>
              )}
            </div>
            <div className="mt-1 flex gap-2">
              <div className="relative flex-1">
                <Tag className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
                <Input
                  placeholder="Nhập mã coupon..."
                  value={couponCode}
                  onChange={(e) => setCouponCode(e.target.value.toUpperCase())}
                  className="pl-9 font-mono uppercase"
                />
              </div>
              <Button
                type="button"
                variant="outline"
                disabled={!couponCode.trim()}
                isLoading={validateCouponMutation.isPending}
                onClick={() => validateCouponMutation.mutate(undefined)}
              >
                Áp dụng
              </Button>
            </div>
            {appliedCoupon && (
              <div className="mt-2 flex items-center justify-between rounded-lg bg-emerald-50 px-2.5 py-1.5 text-xs font-medium text-emerald-700 dark:bg-emerald-950/40 dark:text-emerald-300">
                <span className="flex items-center gap-1">
                  <CheckCircle2 className="h-3.5 w-3.5" />
                  Đang dùng <strong>{appliedCoupon.code}</strong> (-
                  {formatCurrency(appliedCoupon.discountAmount)})
                </span>
                <button
                  type="button"
                  onClick={() => {
                    setAppliedCoupon(null);
                    setCouponCode('');
                  }}
                  className="text-rose-500 hover:underline cursor-pointer"
                >
                  Bỏ mã
                </button>
              </div>
            )}

            {availableCoupons.length > 0 && (
              <div className="mt-2.5 flex flex-wrap gap-1.5">
                {/* Mã đã lưu trong Kho voucher lên đầu */}
                {[...availableCoupons]
                  .sort((a, b) => Number(!!b.isSavedByMe) - Number(!!a.isSavedByMe))
                  .map((c) => {
                  const isActiveCode = appliedCoupon?.code === c.code;
                  const disabled = !!c.isUsedByMe || isActiveCode;
                  return (
                    <button
                      key={c.id}
                      type="button"
                      disabled={disabled}
                      onClick={() => validateCouponMutation.mutate(c.code)}
                      className={`rounded-lg border px-2 py-1 text-[11px] font-mono font-semibold transition-colors ${
                        isActiveCode
                          ? 'border-emerald-500 bg-emerald-50 text-emerald-700 dark:bg-emerald-950/40 dark:text-emerald-300'
                          : c.isUsedByMe
                            ? 'border-slate-200 bg-slate-100 text-slate-400 line-through cursor-not-allowed dark:border-slate-800 dark:bg-slate-800'
                            : 'border-indigo-200 bg-indigo-50/50 text-indigo-700 hover:bg-indigo-100 cursor-pointer dark:border-indigo-900 dark:bg-indigo-950/30 dark:text-indigo-300'
                      }`}
                    >
                      {c.isSavedByMe && !c.isUsedByMe && !isActiveCode ? '★ ' : ''}
                      {c.code}
                      {isActiveCode
                        ? ' (Đang xài)'
                        : c.isUsedByMe
                          ? ' (Đã dùng)'
                          : ''}
                    </button>
                  );
                })}
              </div>
            )}
          </div>

          <div className="space-y-3 border-t border-slate-100 pt-4 dark:border-slate-800">
            <div>
              <label className="text-xs font-semibold text-slate-600 dark:text-slate-300">
                Họ tên người nhận *
              </label>
              <Input
                value={shippingName}
                onChange={(e) => setShippingName(e.target.value)}
                placeholder="Nguyễn Văn An"
                className="mt-1"
                required
              />
            </div>

            <div>
              <label className="text-xs font-semibold text-slate-600 dark:text-slate-300">
                Số điện thoại *
              </label>
              <Input
                value={shippingPhone}
                onChange={(e) => setShippingPhone(e.target.value)}
                placeholder="0901234567"
                className="mt-1"
                required
              />
            </div>

            <div>
              <label className="text-xs font-semibold text-slate-600 dark:text-slate-300">
                Địa chỉ giao hàng *
              </label>
              <Textarea
                value={shippingAddress}
                onChange={(e) => setShippingAddress(e.target.value)}
                placeholder="Số nhà, đường, phường/xã, quận/huyện, tỉnh/TP"
                rows={2}
                className="mt-1"
                required
              />
            </div>

            <div>
              <label className="text-xs font-semibold text-slate-600 dark:text-slate-300">
                Phương thức thanh toán
              </label>
              <select
                value={paymentMethod}
                onChange={(e) =>
                  setPaymentMethod(e.target.value as PaymentMethod)
                }
                className="mt-1 h-10 w-full rounded-xl border border-slate-200 bg-white px-3 text-sm dark:border-slate-800 dark:bg-slate-900"
              >
                <option value="cod">Thanh toán khi nhận hàng (COD)</option>
                <option value="bank_transfer">Chuyển khoản ngân hàng</option>
                <option value="momo">Ví MoMo</option>
                <option value="vnpay">VNPay</option>
              </select>
            </div>

            <div>
              <label className="text-xs font-semibold text-slate-600 dark:text-slate-300">
                Ghi chú (tùy chọn)
              </label>
              <Input
                value={note}
                onChange={(e) => setNote(e.target.value)}
                placeholder="Giao giờ hành chính..."
                className="mt-1"
              />
            </div>
          </div>

          {/* Summary */}
          <div className="space-y-2 border-t border-slate-100 pt-4 text-sm dark:border-slate-800">
            <div className="flex justify-between text-slate-600 dark:text-slate-400">
              <span>Tạm tính</span>
              <span>{formatCurrency(subtotal)}</span>
            </div>
            {discountAmount > 0 && (
              <div className="flex justify-between text-emerald-600">
                <span>Giảm giá</span>
                <span>-{formatCurrency(discountAmount)}</span>
              </div>
            )}
            <div className="flex justify-between text-slate-600 dark:text-slate-400">
              <span>Phí vận chuyển</span>
              <span>
                {shippingFee === 0 ? 'Miễn phí' : formatCurrency(shippingFee)}
              </span>
            </div>
            <div className="flex justify-between border-t border-slate-100 pt-2 text-base font-bold text-slate-900 dark:border-slate-800 dark:text-slate-100">
              <span>Tổng cộng</span>
              <span className="text-indigo-600 dark:text-indigo-400">
                {formatCurrency(totalAmount)}
              </span>
            </div>
          </div>

          {checkoutStage && (
            <div className="rounded-xl border border-indigo-200 bg-indigo-50/70 px-3 py-2 text-xs font-medium text-indigo-700 dark:border-indigo-900 dark:bg-indigo-950/40 dark:text-indigo-300">
              {checkoutStage}
            </div>
          )}

          <Button
            type="submit"
            size="lg"
            className="w-full"
            isLoading={checkoutMutation.isPending}
          >
            {checkoutMutation.isPending ? 'Đang xử lý...' : 'Đặt hàng ngay'}
          </Button>
        </form>
      </div>
    </StoreLayout>
  );
}
