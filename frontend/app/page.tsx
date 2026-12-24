'use client';

import * as React from 'react';
import Link from 'next/link';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useRouter } from 'next/navigation';
import type { AxiosError } from 'axios';
import { motion } from 'framer-motion';
import {
  ArrowRight,
  Sparkles,
  Tag,
  Check,
  Layers,
  Award,
  TrendingUp,
  ShieldCheck,
  Store,
  Flame,
  MessageCircle,
} from 'lucide-react';
import { api } from '@/lib/api';
import {
  Brand,
  Campaign,
  Category,
  Coupon,
  PaginatedResponse,
  Product,
} from '@/lib/types';
import { formatCurrency, formatDate } from '@/lib/utils';
import { StoreLayout } from '@/components/layout/StoreLayout';
import { ProductCard } from '@/components/shop/ProductCard';
import { Button } from '@/components/ui/button';
import { toast } from 'sonner';
import { useAuthStore } from '@/store/useAuthStore';

export default function HomePage() {
  const { data: categories = [] } = useQuery<Category[]>({
    queryKey: ['categories', 'active'],
    queryFn: async () => (await api.get('/categories?active=true')).data,
  });

  const { data: brands = [] } = useQuery<Brand[]>({
    queryKey: ['brands', 'active'],
    queryFn: async () => (await api.get('/brands?active=true')).data,
  });

  const router = useRouter();
  const queryClient = useQueryClient();
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated);

  const { data: coupons = [] } = useQuery<Coupon[]>({
    queryKey: ['coupons', 'available', isAuthenticated],
    queryFn: async () => (await api.get('/coupons/available')).data,
  });

  const { data: activeCampaigns = [] } = useQuery<Campaign[]>({
    queryKey: ['campaigns', 'active'],
    queryFn: async () => (await api.get('/campaigns/active')).data,
  });

  const { data: featuredData, isLoading: loadingFeatured } = useQuery<
    PaginatedResponse<Product>
  >({
    queryKey: ['products', 'featured'],
    queryFn: async () => (await api.get('/products?featured=true&limit=8')).data,
  });

  const { data: newestData, isLoading: loadingNewest } = useQuery<
    PaginatedResponse<Product>
  >({
    queryKey: ['products', 'newest'],
    queryFn: async () => (await api.get('/products?sort=newest&limit=8')).data,
  });

  const featuredProducts = featuredData?.items ?? [];
  const newestProducts = newestData?.items ?? [];
  const spotlightCampaign = activeCampaigns[0];

  const saveCoupon = useMutation({
    mutationFn: async (code: string) => api.post('/coupons/wallet', { code }),
    onSuccess: (_res, code) => {
      queryClient.invalidateQueries({ queryKey: ['coupons'] });
      toast.success(`Đã lưu mã "${code}" vào Kho voucher`);
    },
    onError: (err: AxiosError<{ message?: string | string[] }>) => {
      const m = err.response?.data?.message;
      toast.error((Array.isArray(m) ? m[0] : m) || 'Không lưu được mã');
    },
  });

  const onSaveCoupon = (code: string) => {
    if (!isAuthenticated) {
      toast.info('Đăng nhập để lưu mã vào Kho voucher');
      router.push('/login');
      return;
    }
    saveCoupon.mutate(code);
  };

  return (
    <StoreLayout>
      <div className="space-y-9">
        {/* Category Dock (Stitch-inspired horizontal discovery bar) */}
        {categories.length > 0 && (
          <div className="flex items-center gap-2 overflow-x-auto pb-1">
            <Link
              href="/products"
              className="shrink-0 rounded-full bg-stone-900 px-4 py-2 text-xs font-bold text-white shadow-xs dark:bg-rose-600"
            >
              Tất cả
            </Link>
            {categories.map((cat) => (
              <Link
                key={cat.id}
                href={`/products?categoryId=${cat.id}`}
                className="inline-flex shrink-0 items-center gap-1.5 rounded-full border border-stone-200 bg-white px-3.5 py-2 text-xs font-semibold text-stone-700 transition-all hover:border-rose-300 hover:bg-rose-50/60 hover:text-rose-600 dark:border-stone-800 dark:bg-stone-900 dark:text-stone-200"
              >
                <Layers className="h-3.5 w-3.5 text-rose-500" />
                {cat.name}
              </Link>
            ))}
          </div>
        )}

        {/* Bento Hero + Platform Campaign Spotlight */}
        <div className="grid grid-cols-1 gap-4 lg:grid-cols-12">
          {/* Primary Hero */}
          <motion.section
            initial={{ opacity: 0, y: 12 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.35 }}
            className="relative overflow-hidden rounded-3xl bg-gradient-to-br from-[#1C1917] via-[#29191C] to-[#9F1239] px-6 py-10 text-white shadow-xl shadow-stone-900/10 sm:px-10 sm:py-12 lg:col-span-8"
          >
            <div className="relative z-10 max-w-xl">
              <div className="flex flex-wrap items-center gap-2">
                <span className="inline-flex items-center gap-1.5 rounded-full bg-[#006855] px-3 py-1 text-[11px] font-bold text-white shadow-xs">
                  <ShieldCheck className="h-3.5 w-3.5" />
                  Giao dịch Escrow 100%
                </span>
                <span className="inline-flex items-center gap-1.5 rounded-full bg-white/15 px-3 py-1 text-[11px] font-semibold backdrop-blur-xs">
                  <MessageCircle className="h-3.5 w-3.5 text-[#FEA619]" />
                  Chat trực tiếp chủ shop
                </span>
              </div>

              <h1 className="mt-4 text-3xl font-extrabold tracking-tight sm:text-5xl leading-[1.12]">
                Chợ C2C văn minh, <span className="text-[#FEA619]">mua an tâm</span> bán siêu nhanh
              </h1>
              <p className="mt-3 text-sm sm:text-base text-stone-200/90 leading-relaxed">
                Sàn giữ tiền hộ đến khi bạn nhận hàng đúng mô tả. Hàng nghìn sản phẩm từ gian hàng đã xác minh cùng ưu đãi trợ giá mỗi ngày.
              </p>

              <div className="mt-6 flex flex-wrap items-center gap-3">
                <Link href="/products">
                  <Button
                    size="lg"
                    className="bg-rose-600 text-white hover:bg-rose-500 font-bold shadow-lg shadow-rose-600/30"
                  >
                    Khám phá ngay
                    <ArrowRight className="ml-2 h-4 w-4" />
                  </Button>
                </Link>
                <Link href="/seller">
                  <Button
                    size="lg"
                    variant="outline"
                    className="border-white/25 bg-white/10 text-white hover:bg-white/20 hover:text-white"
                  >
                    <Store className="mr-2 h-4 w-4" />
                    Đăng bán kiếm tiền
                  </Button>
                </Link>
              </div>
            </div>
            <div className="pointer-events-none absolute -right-16 -top-16 h-64 w-64 rounded-full bg-rose-500/25 blur-3xl" />
            <div className="pointer-events-none absolute -bottom-20 right-16 h-56 w-56 rounded-full bg-[#FEA619]/20 blur-3xl" />
          </motion.section>

          {/* Right Spotlight: Real Platform Campaign / Flash Sale */}
          <motion.aside
            initial={{ opacity: 0, y: 12 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.4, delay: 0.05 }}
            className="flex flex-col justify-between overflow-hidden rounded-3xl border border-amber-200/80 bg-gradient-to-br from-[#FFFBEB] via-white to-[#FFF1F2] p-6 shadow-sm dark:border-stone-800 dark:from-stone-900 dark:via-stone-900 dark:to-rose-950/30 lg:col-span-4"
          >
            <div>
              <div className="flex items-center justify-between gap-2">
                <span className="inline-flex items-center gap-1.5 rounded-full bg-[#FEA619] px-3 py-1 text-[11px] font-extrabold text-stone-950">
                  <Flame className="h-3.5 w-3.5" />
                  SỰ KIỆN SÀN ĐANG CHẠY
                </span>
                {spotlightCampaign && (
                  <span className="text-[11px] font-bold text-rose-600">
                    -{spotlightCampaign.minDiscountPercent}%+
                  </span>
                )}
              </div>

              {spotlightCampaign ? (
                <>
                  <h2 className="mt-4 text-xl font-extrabold text-stone-900 dark:text-stone-100 leading-snug">
                    {spotlightCampaign.name}
                  </h2>
                  <p className="mt-2 text-xs text-stone-600 dark:text-stone-400 leading-relaxed line-clamp-3">
                    {spotlightCampaign.description ||
                      'Sự kiện trợ giá chính thức từ ShopNova giúp các gian hàng C2C tiếp cận khách hàng nhanh chóng với mức giảm sâu.'}
                  </p>
                  <div className="mt-4 rounded-2xl border border-stone-200/80 bg-white/80 p-3 text-xs dark:border-stone-800 dark:bg-stone-950/50">
                    <div className="flex items-center justify-between text-stone-500">
                      <span>Thời gian áp dụng</span>
                      <span className="font-semibold text-stone-800 dark:text-stone-200">
                        Đến {formatDate(spotlightCampaign.endDate)}
                      </span>
                    </div>
                    <div className="mt-1.5 flex items-center justify-between text-stone-500">
                      <span>Ưu đãi tối thiểu</span>
                      <span className="font-bold text-rose-600">
                        Giảm từ {spotlightCampaign.minDiscountPercent}%
                      </span>
                    </div>
                  </div>
                </>
              ) : (
                <>
                  <h2 className="mt-4 text-xl font-extrabold text-stone-900 dark:text-stone-100">
                    Chiến dịch Trợ giá C2C
                  </h2>
                  <p className="mt-2 text-xs text-stone-600 dark:text-stone-400 leading-relaxed">
                    Tham gia các đợt Flash Sale do Sàn tổ chức để tăng gấp 3 lượt hiển thị sản phẩm và nhận mã giảm giá độc quyền.
                  </p>
                </>
              )}
            </div>

            <div className="mt-5 flex items-center gap-2">
              <Link href="/products?sort=best_selling" className="flex-1">
                <Button className="w-full" size="sm">
                  <Sparkles className="mr-1.5 h-3.5 w-3.5" />
                  Săn Deal ngay
                </Button>
              </Link>
              <Link href="/seller">
                <Button variant="outline" size="sm">
                  Đăng ký Shop
                </Button>
              </Link>
            </div>
          </motion.aside>
        </div>

        {/* Coupons Strip */}
        {coupons.length > 0 && (
          <section>
            <div className="mb-3.5 flex items-center gap-2">
              <Tag className="h-5 w-5 text-rose-600" />
              <h2 className="text-lg font-extrabold text-stone-900 dark:text-stone-100">
                Voucher đang mở — Lưu ngay kẻo hết
              </h2>
            </div>
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
              {coupons.slice(0, 4).map((c) => (
                <div
                  key={c.id}
                  className="flex items-center justify-between rounded-2xl border border-dashed border-rose-300 bg-white p-4 shadow-xs dark:border-rose-900/70 dark:bg-stone-900"
                >
                  <div className="min-w-0">
                    <p className="font-mono text-sm font-extrabold text-rose-600 dark:text-rose-400">
                      {c.code}
                    </p>
                    <p className="mt-0.5 text-xs font-semibold text-stone-700 dark:text-stone-300 truncate">
                      Giảm{' '}
                      {c.discountType === 'percent'
                        ? `${Number(c.discountValue)}%`
                        : formatCurrency(c.discountValue)}
                    </p>
                    {Number(c.minOrderAmount) > 0 && (
                      <p className="text-[11px] text-stone-400">
                        Đơn tối thiểu {formatCurrency(c.minOrderAmount)}
                      </p>
                    )}
                  </div>
                  {c.isUsedByMe || c.isSavedByMe ? (
                    <Link
                      href="/vouchers"
                      className="shrink-0 inline-flex h-8 items-center rounded-lg px-2.5 text-xs font-semibold text-stone-500 hover:underline"
                    >
                      <Check className="mr-1 h-3 w-3" />
                      {c.isUsedByMe ? 'Đã dùng' : 'Đã lưu'}
                    </Link>
                  ) : (
                    <Button
                      size="sm"
                      variant="outline"
                      disabled={saveCoupon.isPending && saveCoupon.variables === c.code}
                      onClick={() => onSaveCoupon(c.code)}
                      className="shrink-0 h-8 px-2.5 text-xs border-rose-200 text-rose-600 hover:bg-rose-50"
                    >
                      <Tag className="mr-1 h-3 w-3" />
                      Lưu mã
                    </Button>
                  )}
                </div>
              ))}
            </div>
          </section>
        )}

        {/* Featured Products */}
        {featuredProducts.length > 0 && (
          <section>
            <div className="mb-4 flex items-center justify-between">
              <div className="flex items-center gap-2">
                <TrendingUp className="h-5 w-5 text-rose-600" />
                <h2 className="text-lg font-extrabold text-stone-900 dark:text-stone-100">
                  Đề xuất nổi bật hôm nay
                </h2>
              </div>
              <Link
                href="/products?featured=true"
                className="text-xs font-bold text-rose-600 hover:underline"
              >
                Xem thêm →
              </Link>
            </div>
            {loadingFeatured ? (
              <div className="grid grid-cols-2 gap-4 md:grid-cols-4">
                {[1, 2, 3, 4].map((i) => (
                  <div
                    key={i}
                    className="h-72 rounded-2xl bg-stone-200 dark:bg-stone-800 animate-pulse"
                  />
                ))}
              </div>
            ) : (
              <div className="grid grid-cols-2 gap-4 md:grid-cols-4">
                {featuredProducts.map((product) => (
                  <ProductCard key={product.id} product={product} />
                ))}
              </div>
            )}
          </section>
        )}

        {/* Newest Products */}
        <section>
          <div className="mb-4 flex items-center justify-between">
            <h2 className="text-lg font-extrabold text-stone-900 dark:text-stone-100">
              Tin đăng mới nhất trên sàn
            </h2>
            <Link
              href="/products"
              className="text-xs font-bold text-rose-600 hover:underline"
            >
              Xem tất cả →
            </Link>
          </div>
          {loadingNewest ? (
            <div className="grid grid-cols-2 gap-4 md:grid-cols-4">
              {[1, 2, 3, 4].map((i) => (
                <div
                  key={i}
                  className="h-72 rounded-2xl bg-stone-200 dark:bg-stone-800 animate-pulse"
                />
              ))}
            </div>
          ) : newestProducts.length === 0 ? (
            <div className="rounded-2xl border border-dashed border-stone-300 bg-white p-12 text-center dark:border-stone-700 dark:bg-stone-900">
              <p className="text-sm font-semibold text-stone-700 dark:text-stone-300">
                Chưa có sản phẩm nào trên sàn
              </p>
              <Link href="/seller" className="mt-4 inline-block">
                <Button size="sm">Đăng bán sản phẩm đầu tiên</Button>
              </Link>
            </div>
          ) : (
            <div className="grid grid-cols-2 gap-4 md:grid-cols-4">
              {newestProducts.map((product) => (
                <ProductCard key={product.id} product={product} />
              ))}
            </div>
          )}
        </section>

        {/* Brands */}
        {brands.length > 0 && (
          <section>
            <div className="mb-3.5 flex items-center gap-2">
              <Award className="h-5 w-5 text-rose-600" />
              <h2 className="text-lg font-extrabold text-stone-900 dark:text-stone-100">
                Thương hiệu phổ biến
              </h2>
            </div>
            <div className="flex flex-wrap gap-2.5">
              {brands.map((b) => (
                <Link
                  key={b.id}
                  href={`/products?brandId=${b.id}`}
                  className="flex items-center gap-2 rounded-xl border border-stone-200 bg-white px-4 py-2.5 text-sm font-semibold text-stone-700 shadow-xs hover:border-rose-300 hover:text-rose-600 dark:border-stone-800 dark:bg-stone-900 dark:text-stone-200"
                >
                  {b.logoUrl && (
                    <img
                      src={b.logoUrl}
                      alt={b.name}
                      className="h-5 w-5 rounded object-contain"
                    />
                  )}
                  <span>{b.name}</span>
                </Link>
              ))}
            </div>
          </section>
        )}
      </div>
    </StoreLayout>
  );
}
