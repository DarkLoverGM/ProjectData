'use client';

import * as React from 'react';
import { useSearchParams } from 'next/navigation';
import { useQuery } from '@tanstack/react-query';
import { Search, SlidersHorizontal, RotateCcw } from 'lucide-react';
import { api } from '@/lib/api';
import { Brand, Category, PaginatedResponse, Product } from '@/lib/types';
import { StoreLayout } from '@/components/layout/StoreLayout';
import { ProductCard } from '@/components/shop/ProductCard';
import {
  SpecFilters,
  SpecFilterState,
  specFilterToParam,
} from '@/components/shop/SpecFilters';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';

function ProductsContent() {
  const searchParams = useSearchParams();
  const [q, setQ] = React.useState(searchParams.get('q') || '');
  const [categoryId, setCategoryId] = React.useState(
    searchParams.get('categoryId') || '',
  );
  const [brandId, setBrandId] = React.useState(
    searchParams.get('brandId') || '',
  );
  const [sort, setSort] = React.useState(searchParams.get('sort') || 'newest');
  const [minPrice, setMinPrice] = React.useState('');
  const [maxPrice, setMaxPrice] = React.useState('');
  const [page, setPage] = React.useState(1);
  const [specFilter, setSpecFilter] = React.useState<SpecFilterState>({});
  const specsParam = specFilterToParam(specFilter);

  const { data: categories = [] } = useQuery<Category[]>({
    queryKey: ['categories', 'active'],
    queryFn: async () => (await api.get('/categories?active=true')).data,
  });

  const { data: brands = [] } = useQuery<Brand[]>({
    queryKey: ['brands', 'active'],
    queryFn: async () => (await api.get('/brands?active=true')).data,
  });

  const { data, isLoading } = useQuery<PaginatedResponse<Product>>({
    queryKey: [
      'products',
      'catalog',
      { q, categoryId, brandId, sort, minPrice, maxPrice, specsParam, page },
    ],
    queryFn: async () => {
      const params = new URLSearchParams();
      if (q.trim()) params.set('q', q.trim());
      if (categoryId) params.set('categoryId', categoryId);
      if (brandId) params.set('brandId', brandId);
      if (minPrice) params.set('minPrice', minPrice);
      if (maxPrice) params.set('maxPrice', maxPrice);
      if (categoryId && specsParam) params.set('specs', specsParam);
      if (sort) params.set('sort', sort);
      params.set('page', String(page));
      params.set('limit', '12');
      return (await api.get(`/products?${params.toString()}`)).data;
    },
  });

  const resetFilters = () => {
    setQ('');
    setCategoryId('');
    setBrandId('');
    setMinPrice('');
    setMaxPrice('');
    setSpecFilter({});
    setSort('newest');
    setPage(1);
  };

  const products = data?.items ?? [];

  return (
    <div className="space-y-6">
      <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900">
        <div className="flex flex-wrap items-center justify-between gap-3 mb-4">
          <div className="flex items-center gap-2">
            <SlidersHorizontal className="h-5 w-5 text-indigo-600" />
            <h1 className="text-lg font-bold text-slate-900 dark:text-slate-100">
              Danh mục sản phẩm
            </h1>
            {data && (
              <span className="text-xs text-slate-400">
                ({data.total} sản phẩm)
              </span>
            )}
          </div>
          <Button size="sm" variant="ghost" onClick={resetFilters}>
            <RotateCcw className="mr-1.5 h-3.5 w-3.5" />
            Đặt lại bộ lọc
          </Button>
        </div>

        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-6">
          <div className="relative lg:col-span-2">
            <Search className="absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <Input
                            placeholder="Tìm tên, SKU, thông số (vd: A18, RTX 4060)..."
              value={q}
              onChange={(e) => {
                setQ(e.target.value);
                setPage(1);
              }}
              className="pl-10"
            />
          </div>

          <select
            value={categoryId}
            onChange={(e) => {
              setCategoryId(e.target.value);
              // Mỗi danh mục có bộ thông số riêng
              setSpecFilter({});
              setPage(1);
            }}
            className="h-10 rounded-xl border border-slate-200 bg-white px-3 text-sm dark:border-slate-800 dark:bg-slate-900"
          >
            <option value="">Tất cả danh mục</option>
            {categories.map((c) => (
              <option key={c.id} value={c.id}>
                {c.name}
              </option>
            ))}
          </select>

          <select
            value={brandId}
            onChange={(e) => {
              setBrandId(e.target.value);
              setPage(1);
            }}
            className="h-10 rounded-xl border border-slate-200 bg-white px-3 text-sm dark:border-slate-800 dark:bg-slate-900"
          >
            <option value="">Tất cả thương hiệu</option>
            {brands.map((b) => (
              <option key={b.id} value={b.id}>
                {b.name}
              </option>
            ))}
          </select>

          <div className="flex items-center gap-1.5">
            <Input
              type="number"
              placeholder="Giá từ"
              value={minPrice}
              onChange={(e) => {
                setMinPrice(e.target.value);
                setPage(1);
              }}
            />
            <Input
              type="number"
              placeholder="Đến"
              value={maxPrice}
              onChange={(e) => {
                setMaxPrice(e.target.value);
                setPage(1);
              }}
            />
          </div>

          <select
            value={sort}
            onChange={(e) => {
              setSort(e.target.value);
              setPage(1);
            }}
            className="h-10 rounded-xl border border-slate-200 bg-white px-3 text-sm dark:border-slate-800 dark:bg-slate-900"
          >
            <option value="newest">Mới nhất</option>
            <option value="best_selling">Bán chạy nhất</option>
            <option value="rating">Đánh giá cao</option>
            <option value="price_asc">Giá tăng dần</option>
            <option value="price_desc">Giá giảm dần</option>
          </select>
        </div>

        <SpecFilters
          categoryId={categoryId}
          value={specFilter}
          onChange={(next) => {
            setSpecFilter(next);
            setPage(1);
          }}
        />
      </div>

      {isLoading ? (
        <div className="grid grid-cols-2 gap-4 md:grid-cols-4">
          {[1, 2, 3, 4, 5, 6, 7, 8].map((i) => (
            <div
              key={i}
              className="h-72 rounded-2xl bg-slate-200 dark:bg-slate-800 animate-pulse"
            />
          ))}
        </div>
      ) : products.length === 0 ? (
        <div className="rounded-2xl border border-slate-200 bg-white p-12 text-center dark:border-slate-800 dark:bg-slate-900">
          <p className="text-sm font-semibold text-slate-700 dark:text-slate-300">
            Không tìm thấy sản phẩm nào phù hợp
          </p>
          <Button size="sm" variant="outline" onClick={resetFilters} className="mt-3">
            Xem tất cả sản phẩm
          </Button>
        </div>
      ) : (
        <>
          <div className="grid grid-cols-2 gap-4 md:grid-cols-4">
            {products.map((product) => (
              <ProductCard key={product.id} product={product} />
            ))}
          </div>

          {/* Pagination */}
          <div className="flex items-center justify-center gap-3 pt-4">
            <Button
              size="sm"
              variant="outline"
              disabled={page <= 1}
              onClick={() => setPage((p) => Math.max(1, p - 1))}
            >
              Trang trước
            </Button>
            <span className="text-xs font-semibold text-slate-600 dark:text-slate-400">
              Trang {page}
            </span>
            <Button
              size="sm"
              variant="outline"
              disabled={!data?.hasMore}
              onClick={() => setPage((p) => p + 1)}
            >
              Trang sau
            </Button>
          </div>
        </>
      )}
    </div>
  );
}

export default function ProductsPage() {
  return (
    <StoreLayout>
      <React.Suspense
        fallback={
          <div className="py-12 text-center text-sm text-slate-400">
            Đang tải danh sách sản phẩm...
          </div>
        }
      >
        <ProductsContent />
      </React.Suspense>
    </StoreLayout>
  );
}
