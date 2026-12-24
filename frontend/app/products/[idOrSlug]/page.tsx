'use client';

import * as React from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { useQuery } from '@tanstack/react-query';
import {
  ShoppingCart,
  Star,
  Package,
  Minus,
  Plus,
  ArrowLeft,
  ShieldCheck,
  Truck,
  Store,
  CheckCircle2,
} from 'lucide-react';
import { api } from '@/lib/api';
import { Product } from '@/lib/types';
import { formatCurrency } from '@/lib/utils';
import { useCartStore } from '@/store/useCartStore';
import { StoreLayout } from '@/components/layout/StoreLayout';
import { ProductComments } from '@/components/shop/ProductComments';
import { SellerChatBox } from '@/components/shop/SellerChatBox';
import { SpecTable } from '@/components/shop/SpecTable';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { toast } from 'sonner';

export default function ProductDetailPage() {
  const params = useParams();
  const router = useRouter();
  const idOrSlug = params.idOrSlug as string;

  const addItem = useCartStore((s) => s.addItem);
  const [quantity, setQuantity] = React.useState(1);
  const [selectedImg, setSelectedImg] = React.useState<string | null>(null);

  const { data: product, isLoading } = useQuery<Product>({
    queryKey: ['product', idOrSlug],
    queryFn: async () => (await api.get(`/products/${idOrSlug}`)).data,
    enabled: !!idOrSlug,
  });

  if (isLoading) {
    return (
      <StoreLayout>
        <div className="grid grid-cols-1 gap-8 lg:grid-cols-12">
          <div className="aspect-square rounded-3xl bg-stone-200 dark:bg-stone-800 animate-pulse lg:col-span-4" />
          <div className="space-y-4 lg:col-span-4">
            <div className="h-8 w-2/3 rounded bg-stone-200 dark:bg-stone-800 animate-pulse" />
            <div className="h-6 w-1/3 rounded bg-stone-200 dark:bg-stone-800 animate-pulse" />
            <div className="h-32 w-full rounded bg-stone-200 dark:bg-stone-800 animate-pulse" />
          </div>
          <div className="h-[460px] rounded-3xl bg-stone-200 dark:bg-stone-800 animate-pulse lg:col-span-4" />
        </div>
      </StoreLayout>
    );
  }

  if (!product) {
    return (
      <StoreLayout>
        <div className="rounded-3xl border border-stone-200 bg-white p-12 text-center dark:border-stone-800 dark:bg-stone-900">
          <p className="font-bold">Không tìm thấy sản phẩm</p>
          <Button
            size="sm"
            onClick={() => router.push('/products')}
            className="mt-4"
          >
            Quay lại cửa hàng
          </Button>
        </div>
      </StoreLayout>
    );
  }

  const allImages = [
    ...(product.thumbnailUrl ? [product.thumbnailUrl] : []),
    ...(product.images || []).filter((img) => img !== product.thumbnailUrl),
  ];
  const mainImage = selectedImg || allImages[0];
  const price = Number(product.price);
  const salePrice = product.salePrice ? Number(product.salePrice) : null;
  const discountPercent =
    salePrice && salePrice < price
      ? Math.round(((price - salePrice) / price) * 100)
      : 0;

  const handleAddToCart = async (goToCart = false) => {
    if (product.stock <= 0) {
      toast.error('Sản phẩm tạm hết hàng');
      return;
    }
    if (!(await addItem(product, quantity))) return;
    toast.success(`Đã thêm ${quantity} sản phẩm vào giỏ hàng`);
    if (goToCart) router.push('/cart');
  };

  return (
    <StoreLayout>
      <div className="space-y-8">
        <Link
          href="/products"
          className="inline-flex items-center gap-1.5 text-xs font-semibold text-stone-500 hover:text-rose-600"
        >
          <ArrowLeft className="h-4 w-4" />
          Quay lại danh sách sản phẩm
        </Link>

        {/* Stitch-inspired 12-col Layout: Product Details (8 cols) + Live Seller Chat (4 cols) */}
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-12 items-start">
          {/* Left + Center: Gallery & Details */}
          <div className="grid grid-cols-1 gap-6 rounded-3xl border border-stone-200/90 bg-white p-5 sm:p-6 shadow-xs dark:border-stone-800 dark:bg-stone-900 md:grid-cols-2 lg:col-span-8">
            {/* Gallery */}
            <div className="space-y-3">
              <div className="relative aspect-square overflow-hidden rounded-2xl bg-stone-100 dark:bg-stone-800">
                {mainImage ? (
                  <img
                    src={mainImage}
                    alt={product.name}
                    className="h-full w-full object-cover"
                  />
                ) : (
                  <div className="flex h-full w-full items-center justify-center text-stone-300">
                    <Package className="h-16 w-16" />
                  </div>
                )}
                {discountPercent > 0 && (
                  <span className="absolute left-3 top-3 rounded-full bg-[#FEA619] px-3 py-1 text-xs font-extrabold text-stone-950 shadow-sm">
                    -{discountPercent}%
                  </span>
                )}
              </div>

              {allImages.length > 1 && (
                <div className="flex gap-2 overflow-x-auto pb-1">
                  {allImages.map((img, i) => (
                    <button
                      key={i}
                      onClick={() => setSelectedImg(img)}
                      className={`h-16 w-16 shrink-0 overflow-hidden rounded-xl border-2 cursor-pointer ${
                        mainImage === img
                          ? 'border-rose-600'
                          : 'border-transparent opacity-70 hover:opacity-100'
                      }`}
                    >
                      <img
                        src={img}
                        alt=""
                        className="h-full w-full object-cover"
                      />
                    </button>
                  ))}
                </div>
              )}

              {/* Shop Trust Card */}
              <div className="rounded-2xl border border-stone-200/80 bg-[#FAF9F7] p-3.5 dark:border-stone-800 dark:bg-stone-950/50">
                <div className="flex items-center justify-between gap-2">
                  <div className="flex items-center gap-2.5 min-w-0">
                    <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-rose-100 text-rose-600 dark:bg-rose-950/60">
                      <Store className="h-4 w-4" />
                    </div>
                    <div className="min-w-0">
                      <p className="truncate text-xs font-bold text-stone-900 dark:text-stone-100">
                        {product.shop?.name || 'Gian hàng ShopNova Mall'}
                      </p>
                      <p className="flex items-center gap-1 text-[11px] text-[#006855] dark:text-emerald-400 font-semibold">
                        <CheckCircle2 className="h-3 w-3" />
                        Đã xác minh giấy tờ ·{' '}
                        {(product.shop?.ratingAvg ?? 5).toFixed(1)}★
                      </p>
                    </div>
                  </div>
                </div>
              </div>
            </div>

            {/* Product Details */}
            <div className="flex flex-col">
              <div className="flex flex-wrap items-center gap-2">
                {product.category && (
                  <Badge variant="default">{product.category.name}</Badge>
                )}
                {product.brand && (
                  <Badge variant="secondary">{product.brand.name}</Badge>
                )}
                <span className="text-xs text-stone-400">
                  SKU: {product.sku}
                </span>
              </div>

              <h1 className="mt-3 text-xl sm:text-2xl font-extrabold text-stone-900 dark:text-stone-100 leading-snug">
                {product.name}
              </h1>

              <div className="mt-2 flex flex-wrap items-center gap-2.5 text-xs text-stone-500">
                <span className="flex items-center gap-1 font-bold text-amber-500">
                  <Star className="h-4 w-4 fill-amber-400 text-amber-400" />
                  {product.ratingAvg ? product.ratingAvg.toFixed(1) : '5.0'}
                </span>
                <span>{product.reviewCount} đánh giá</span>
                <span>•</span>
                <span>Đã bán {product.soldCount}</span>
                <span>•</span>
                <span
                  className={
                    product.stock > 0
                      ? 'text-[#006855] dark:text-emerald-400 font-bold'
                      : 'text-rose-600 font-bold'
                  }
                >
                  {product.stock > 0
                    ? `Còn ${product.stock} sản phẩm`
                    : 'Hết hàng'}
                </span>
              </div>

              {/* Price Box */}
              <div className="mt-4 rounded-2xl bg-[#FAF9F7] border border-stone-200/70 p-4 dark:bg-stone-800/60 dark:border-stone-800">
                <div className="flex items-baseline gap-3">
                  <span className="price-num text-3xl font-extrabold text-rose-600 dark:text-rose-400">
                    {formatCurrency(salePrice ?? price)}
                  </span>
                  {salePrice && salePrice < price && (
                    <span className="price-num text-sm text-stone-400 line-through">
                      {formatCurrency(price)}
                    </span>
                  )}
                </div>
                <p className="mt-1.5 flex items-center gap-1.5 text-[11px] font-semibold text-[#006855] dark:text-emerald-400">
                  <ShieldCheck className="h-3.5 w-3.5" />
                  Sàn giữ tiền Escrow — Chỉ trả Shop sau khi bạn nhận hàng
                </p>
              </div>

              {/* Quantity & CTA */}
              <div className="mt-5 flex flex-wrap items-center gap-3">
                <div className="flex items-center rounded-xl border border-stone-200 bg-white dark:border-stone-700 dark:bg-stone-900">
                  <button
                    type="button"
                    onClick={() => setQuantity((q) => Math.max(1, q - 1))}
                    className="p-2.5 hover:bg-stone-100 dark:hover:bg-stone-800 cursor-pointer rounded-l-xl"
                  >
                    <Minus className="h-4 w-4" />
                  </button>
                  <span className="price-num w-11 text-center text-sm font-bold">
                    {quantity}
                  </span>
                  <button
                    type="button"
                    onClick={() =>
                      setQuantity((q) => Math.min(product.stock || 99, q + 1))
                    }
                    className="p-2.5 hover:bg-stone-100 dark:hover:bg-stone-800 cursor-pointer rounded-r-xl"
                  >
                    <Plus className="h-4 w-4" />
                  </button>
                </div>

                <Button
                  variant="outline"
                  size="lg"
                  disabled={product.stock <= 0}
                  onClick={() => handleAddToCart(false)}
                  className="flex-1"
                >
                  <ShoppingCart className="mr-2 h-4 w-4" />
                  Thêm giỏ
                </Button>
                <Button
                  size="lg"
                  disabled={product.stock <= 0}
                  onClick={() => handleAddToCart(true)}
                  className="flex-1 font-bold"
                >
                  Mua ngay
                </Button>
              </div>

              {/* Perks */}
              <div className="mt-5 grid grid-cols-2 gap-3 border-t border-stone-100 pt-4 text-xs text-stone-600 dark:border-stone-800 dark:text-stone-400">
                <div className="flex items-center gap-2">
                  <Truck className="h-4 w-4 text-rose-600 shrink-0" />
                  <span>Miễn phí ship từ 500k</span>
                </div>
                <div className="flex items-center gap-2">
                  <ShieldCheck className="h-4 w-4 text-[#006855] shrink-0" />
                  <span>Hoàn tiền nếu sai mô tả</span>
                </div>
              </div>

              {/* Specifications */}
              {product.category?.specFields?.length &&
              product.specs &&
              Object.keys(product.specs).length > 0 ? (
                <div className="mt-5 border-t border-stone-100 pt-4 dark:border-stone-800">
                  <h2 className="text-sm font-bold text-stone-900 dark:text-stone-100">
                    Thông số kỹ thuật
                  </h2>
                  <SpecTable
                    fields={product.category.specFields}
                    specs={product.specs}
                  />
                </div>
              ) : null}

              {/* Description */}
              <div className="mt-5 border-t border-stone-100 pt-4 dark:border-stone-800">
                <h2 className="text-sm font-bold text-stone-900 dark:text-stone-100">
                  Mô tả sản phẩm
                </h2>
                <p className="mt-2 whitespace-pre-wrap text-sm text-stone-600 dark:text-stone-300 leading-relaxed">
                  {product.description ||
                    'Chưa có mô tả chi tiết cho sản phẩm này.'}
                </p>
              </div>
            </div>
          </div>

          {/* Right Column: Live 1-1 Seller Chat */}
          <div className="lg:col-span-4 lg:sticky lg:top-20">
            <SellerChatBox product={product} />
          </div>
        </div>

        {/* Multi-level Comments & Reviews */}
        <ProductComments productId={product.id} productSlugOrId={idOrSlug} />
      </div>
    </StoreLayout>
  );
}
