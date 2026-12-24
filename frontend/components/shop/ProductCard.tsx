'use client';

import * as React from 'react';
import Link from 'next/link';
import { motion } from 'framer-motion';
import {
  ShoppingCart,
  Star,
  Package,
  ShieldCheck,
  Store,
} from 'lucide-react';
import { Product } from '@/lib/types';
import { formatCurrency } from '@/lib/utils';
import { useCartStore } from '@/store/useCartStore';
import { toast } from 'sonner';

export const ProductCard: React.FC<{ product: Product }> = ({ product }) => {
  const addItem = useCartStore((s) => s.addItem);
  const price = Number(product.price);
  const salePrice = product.salePrice ? Number(product.salePrice) : null;
  const discountPercent =
    salePrice && salePrice < price
      ? Math.round(((price - salePrice) / price) * 100)
      : 0;

  const image = product.thumbnailUrl || product.images?.[0];

  const handleAdd = async (e: React.MouseEvent) => {
    e.preventDefault();
    e.stopPropagation();
    if (product.stock <= 0) {
      toast.error('Sản phẩm tạm hết hàng');
      return;
    }
    if (!(await addItem(product, 1))) return;
    toast.success(`Đã thêm "${product.name}" vào giỏ hàng`);
  };

  return (
    <motion.div
      whileHover={{ y: -4 }}
      transition={{ duration: 0.2 }}
      className="group flex flex-col overflow-hidden rounded-2xl border border-stone-200/90 bg-white shadow-xs transition-all hover:border-rose-200 hover:shadow-lg hover:shadow-stone-900/5 dark:border-stone-800 dark:bg-stone-900"
    >
      <Link href={`/products/${product.slug}`} className="flex flex-1 flex-col">
        {/* Image */}
        <div className="relative aspect-square w-full overflow-hidden bg-stone-100 dark:bg-stone-800">
          {image ? (
            <img
              src={image}
              alt={product.name}
              className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-105"
            />
          ) : (
            <div className="flex h-full w-full items-center justify-center text-stone-300 dark:text-stone-700">
              <Package className="h-12 w-12" />
            </div>
          )}

          {/* Top Left Badges */}
          <div className="absolute left-2.5 top-2.5 flex flex-wrap gap-1.5">
            {discountPercent > 0 && (
              <span className="rounded-full bg-[#FEA619] px-2.5 py-0.5 text-[11px] font-extrabold text-stone-950 shadow-sm">
                -{discountPercent}%
              </span>
            )}
            {product.shop?.status === 'approved' && (
              <span className="inline-flex items-center gap-1 rounded-full bg-[#006855]/90 px-2 py-0.5 text-[10px] font-bold text-white backdrop-blur-xs">
                <ShieldCheck className="h-3 w-3" />
                Escrow
              </span>
            )}
          </div>

          {product.stock <= 0 && (
            <span className="absolute inset-0 flex items-center justify-center bg-black/55 text-xs font-bold uppercase tracking-wider text-white">
              Hết hàng
            </span>
          )}
        </div>

        {/* Info */}
        <div className="flex flex-1 flex-col p-3.5 sm:p-4">
          <div className="flex items-center gap-1.5 text-[11px] font-medium text-stone-500">
            {product.shop?.name ? (
              <span className="inline-flex items-center gap-1 truncate font-semibold text-[#006855] dark:text-emerald-400">
                <Store className="h-3 w-3 shrink-0" />
                {product.shop.name}
              </span>
            ) : (
              product.brand?.name && (
                <span className="font-semibold text-rose-600 dark:text-rose-400">
                  {product.brand.name}
                </span>
              )
            )}
            {product.category?.name && (
              <>
                <span>•</span>
                <span className="truncate text-stone-400">
                  {product.category.name}
                </span>
              </>
            )}
          </div>

          <h3 className="mt-1 line-clamp-2 text-sm font-bold text-stone-900 group-hover:text-rose-600 dark:text-stone-100 dark:group-hover:text-rose-400 leading-snug">
            {product.name}
          </h3>

          <div className="mt-2 flex items-center gap-2 text-xs text-stone-500">
            <span className="flex items-center gap-0.5 font-semibold text-amber-500">
              <Star className="h-3.5 w-3.5 fill-amber-400 text-amber-400" />
              {product.ratingAvg ? product.ratingAvg.toFixed(1) : '5.0'}
            </span>
            <span>({product.reviewCount})</span>
            <span>•</span>
            <span>Đã bán {product.soldCount}</span>
          </div>

          <div className="mt-auto pt-3 flex items-end justify-between gap-2">
            <div>
              <p className="price-num text-base font-extrabold text-rose-600 dark:text-rose-400">
                {formatCurrency(salePrice ?? price)}
              </p>
              {salePrice && salePrice < price && (
                <p className="price-num text-xs text-stone-400 line-through">
                  {formatCurrency(price)}
                </p>
              )}
            </div>

            <button
              type="button"
              onClick={handleAdd}
              disabled={product.stock <= 0}
              className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-rose-50 text-rose-600 transition-colors hover:bg-rose-600 hover:text-white disabled:opacity-40 dark:bg-rose-950/60 dark:text-rose-300 dark:hover:bg-rose-600 dark:hover:text-white cursor-pointer"
              title="Thêm vào giỏ hàng"
            >
              <ShoppingCart className="h-4 w-4" />
            </button>
          </div>
        </div>
      </Link>
    </motion.div>
  );
};
