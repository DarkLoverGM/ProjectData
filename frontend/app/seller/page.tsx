'use client';

import * as React from 'react';
import Link from 'next/link';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Store,
  Package,
  ShoppingBag,
  Sparkles,
  Plus,
  CheckCircle2,
  Clock,
  AlertTriangle,
  Wallet,
  MessageCircle,
  ShieldCheck,
  Star,
  Eye,
} from 'lucide-react';
import { api } from '@/lib/api';
import {
  Brand,
  Campaign,
  Category,
  Order,
  PaginatedResponse,
  Product,
  Shop,
} from '@/lib/types';
import { formatCurrency, formatDate, ORDER_STATUS_META } from '@/lib/utils';
import { useAuthStore } from '@/store/useAuthStore';
import { StoreLayout } from '@/components/layout/StoreLayout';
import { Button } from '@/components/ui/button';
import { ImageUpload } from '@/components/ui/image-upload';
import { Input } from '@/components/ui/input';
import { Textarea } from '@/components/ui/textarea';
import { Tabs } from '@/components/ui/tabs';
import { Modal } from '@/components/ui/modal';
import { SpecInputs } from '@/components/shop/SpecInputs';
import { SpecDraft, specDraftToPayload } from '@/lib/specs';
import { toast } from 'sonner';

export default function SellerPage() {
  const queryClient = useQueryClient();
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated);

  const [tab, setTab] = React.useState('products');

  // Register shop form
  const [shopName, setShopName] = React.useState('');
  const [shopDesc, setShopDesc] = React.useState('');
  const [shopLogo, setShopLogo] = React.useState('');
  const [licenseUrl, setLicenseUrl] = React.useState('');

  // Create product form (with Stitch Live Preview & Completion Bar)
  const [pName, setPName] = React.useState('');
  const [pPrice, setPPrice] = React.useState('');
  const [pSalePrice, setPSalePrice] = React.useState('');
  const [pStock, setPStock] = React.useState('10');
  const [pThumb, setPThumb] = React.useState('');
  const [pCatId, setPCatId] = React.useState('');
  const [pBrandId, setPBrandId] = React.useState('');
  const [pDesc, setPDesc] = React.useState('');
  const [pSpecs, setPSpecs] = React.useState<SpecDraft>({});

  // Campaign registration
  const [selectedCampaign, setSelectedCampaign] =
    React.useState<Campaign | null>(null);
  const [regProductId, setRegProductId] = React.useState('');
  const [regPrice, setRegPrice] = React.useState('');

  const { data: myShop, isLoading: loadingShop } = useQuery<Shop | null>({
    queryKey: ['seller', 'shop'],
    queryFn: async () => (await api.get('/shops/me')).data,
    enabled: isAuthenticated,
  });

  const { data: myProducts = [] } = useQuery<Product[]>({
    queryKey: ['seller', 'products'],
    queryFn: async () => (await api.get('/products/seller/mine')).data,
    enabled: myShop?.status === 'approved',
  });

  const { data: myOrdersData } = useQuery<PaginatedResponse<Order>>({
    queryKey: ['seller', 'orders'],
    queryFn: async () => (await api.get('/orders/seller/mine?limit=50')).data,
    enabled: myShop?.status === 'approved',
  });

  const { data: campaigns = [] } = useQuery<Campaign[]>({
    queryKey: ['seller', 'campaigns'],
    queryFn: async () => (await api.get('/campaigns')).data,
    enabled: myShop?.status === 'approved',
  });

  const { data: categories = [] } = useQuery<Category[]>({
    queryKey: ['categories', 'active'],
    queryFn: async () => (await api.get('/categories?active=true')).data,
    enabled: myShop?.status === 'approved',
  });
  const pSpecFields =
    categories.find((c) => c.id === pCatId)?.specFields ?? [];

  const { data: brands = [] } = useQuery<Brand[]>({
    queryKey: ['brands', 'active'],
    queryFn: async () => (await api.get('/brands?active=true')).data,
    enabled: myShop?.status === 'approved',
  });

  const registerShopMutation = useMutation({
    mutationFn: async () =>
      (
        await api.post('/shops/register', {
          name: shopName.trim(),
          description: shopDesc.trim() || undefined,
          logoUrl: shopLogo || undefined,
          businessLicenseUrl: licenseUrl || undefined,
        })
      ).data,
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['seller', 'shop'] });
      toast.success('Đã gửi đăng ký mở gian hàng! Vui lòng chờ Admin duyệt.');
    },
    onError: (e: any) =>
      toast.error(e.response?.data?.message || 'Không thể đăng ký gian hàng'),
  });

  const createProductMutation = useMutation({
    mutationFn: async () =>
      (
        await api.post('/products/seller', {
          name: pName.trim(),
          price: Number(pPrice),
          salePrice: pSalePrice ? Number(pSalePrice) : undefined,
          stock: Number(pStock || 0),
          thumbnailUrl: pThumb || undefined,
          categoryId: pCatId || undefined,
          brandId: pBrandId || undefined,
          description: pDesc.trim(),
          specs: specDraftToPayload(pSpecFields, pSpecs),
        })
      ).data,
    onSuccess: () => {
      setPName('');
      setPPrice('');
      setPSalePrice('');
      setPStock('10');
      setPThumb('');
      setPCatId('');
      setPSpecs({});
      setPBrandId('');
      setPDesc('');
      queryClient.invalidateQueries({ queryKey: ['seller', 'products'] });
      setTab('products');
      toast.success('Đã đăng sản phẩm! Đang chờ Admin kiểm duyệt.');
    },
    onError: (e: any) =>
      toast.error(e.response?.data?.message || 'Lỗi đăng sản phẩm'),
  });

  const updateStockMutation = useMutation({
    mutationFn: async ({ id, stock }: { id: string; stock: number }) =>
      api.patch(`/products/seller/${id}`, { stock }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['seller', 'products'] });
      toast.success('Đã cập nhật tồn kho sản phẩm');
    },
  });

  const registerCampaignMutation = useMutation({
    mutationFn: async () => {
      if (!selectedCampaign) return;
      return (
        await api.post(`/campaigns/${selectedCampaign.id}/register`, {
          productId: regProductId,
          campaignPrice: Number(regPrice),
        })
      ).data;
    },
    onSuccess: () => {
      setSelectedCampaign(null);
      setRegProductId('');
      setRegPrice('');
      queryClient.invalidateQueries({ queryKey: ['seller', 'campaigns'] });
      toast.success('Đã đăng ký tham gia sự kiện! Chờ Sàn duyệt.');
    },
    onError: (e: any) =>
      toast.error(e.response?.data?.message || 'Không thể đăng ký sự kiện'),
  });

  // Compute completion score for Create Listing progress bar
  const completionChecks = [
    pName.trim().length >= 5,
    Number(pPrice) > 0,
    Number(pStock) > 0,
    !!pCatId,
    !!pThumb,
    pDesc.trim().length >= 15,
  ];
  const completionPercent = Math.round(
    (completionChecks.filter(Boolean).length / completionChecks.length) * 100,
  );

  const previewPrice = Number(pPrice) || 0;
  const previewSalePrice = Number(pSalePrice) || 0;
  const previewDiscount =
    previewSalePrice > 0 && previewPrice > previewSalePrice
      ? Math.round(((previewPrice - previewSalePrice) / previewPrice) * 100)
      : 0;
  const selectedCategoryName = categories.find((c) => c.id === pCatId)?.name;

  if (!isAuthenticated) {
    return (
      <StoreLayout>
        <div className="mx-auto max-w-md rounded-3xl border border-stone-200 bg-white p-10 text-center dark:border-stone-800 dark:bg-stone-900">
          <Store className="mx-auto h-10 w-10 text-rose-600" />
          <h1 className="mt-3 text-base font-bold">Kênh Người bán C2C</h1>
          <p className="mt-1 text-xs text-stone-500">
            Đăng nhập (hoặc dùng tài khoản demo{' '}
            <span className="font-mono text-rose-600">seller@shopnova.vn</span>)
            để quản lý gian hàng.
          </p>
          <Link href="/login" className="mt-4 inline-block">
            <Button size="sm">Đăng nhập</Button>
          </Link>
        </div>
      </StoreLayout>
    );
  }

  if (loadingShop) {
    return (
      <StoreLayout>
        <div className="py-12 text-center text-sm text-stone-400">
          Đang tải thông tin gian hàng...
        </div>
      </StoreLayout>
    );
  }

  // Chưa mở shop -> Form đăng ký gian hàng
  if (!myShop) {
    return (
      <StoreLayout>
        <div className="mx-auto max-w-xl rounded-3xl border border-stone-200/90 bg-white p-6 shadow-xs dark:border-stone-800 dark:bg-stone-900">
          <div className="flex items-center gap-3 mb-5">
            <div className="flex h-11 w-11 items-center justify-center rounded-2xl bg-rose-100 text-rose-600 dark:bg-rose-950">
              <Store className="h-6 w-6" />
            </div>
            <div>
              <h1 className="text-lg font-extrabold">
                Đăng ký mở Gian hàng C2C
              </h1>
              <p className="text-xs text-stone-500">
                Nộp thông tin & ảnh giấy tờ xác minh để Admin duyệt quyền bán hàng
              </p>
            </div>
          </div>

          <form
            onSubmit={(e) => {
              e.preventDefault();
              registerShopMutation.mutate();
            }}
            className="space-y-4"
          >
            <div>
              <label className="text-xs font-semibold">Tên gian hàng *</label>
              <Input
                value={shopName}
                onChange={(e) => setShopName(e.target.value)}
                placeholder="VD: TechZone Official"
                className="mt-1"
                required
              />
            </div>

            <div>
              <label className="text-xs font-semibold">Mô tả gian hàng</label>
              <Textarea
                value={shopDesc}
                onChange={(e) => setShopDesc(e.target.value)}
                rows={3}
                placeholder="Giới thiệu ngành hàng bạn kinh doanh..."
                className="mt-1"
              />
            </div>

            <ImageUpload
              label="Logo gian hàng (tùy chọn)"
              value={shopLogo}
              onChange={setShopLogo}
              placeholder="Chọn ảnh logo từ máy"
            />

            <ImageUpload
              label="Ảnh giấy tờ xác minh / CCCD / GPKD (để Admin duyệt)"
              value={licenseUrl}
              onChange={setLicenseUrl}
              placeholder="Tải lên ảnh giấy tờ xác minh"
            />

            <Button
              type="submit"
              className="w-full"
              isLoading={registerShopMutation.isPending}
            >
              Gửi hồ sơ đăng ký mở Shop
            </Button>
          </form>
        </div>
      </StoreLayout>
    );
  }

  if (myShop.status !== 'approved') {
    return (
      <StoreLayout>
        <div className="mx-auto max-w-md rounded-3xl border border-stone-200 bg-white p-10 text-center dark:border-stone-800 dark:bg-stone-900">
          {myShop.status === 'pending' ? (
            <>
              <Clock className="mx-auto h-10 w-10 text-amber-500" />
              <h1 className="mt-3 text-base font-bold">
                Gian hàng &quot;{myShop.name}&quot; đang chờ duyệt
              </h1>
              <p className="mt-1 text-xs text-stone-500">
                Quản trị viên sẽ kiểm tra hồ sơ giấy tờ và kích hoạt quyền bán hàng cho bạn sớm nhất.
              </p>
            </>
          ) : (
            <>
              <AlertTriangle className="mx-auto h-10 w-10 text-rose-500" />
              <h1 className="mt-3 text-base font-bold text-rose-600">
                Gian hàng đang bị tạm đình chỉ
              </h1>
              <p className="mt-1 text-xs text-stone-500">
                Điểm phạt hiện tại: {myShop.penaltyPoints}/10. Vui lòng liên hệ bộ phận hỗ trợ.
              </p>
            </>
          )}
        </div>
      </StoreLayout>
    );
  }

  const myOrders = myOrdersData?.items ?? [];

  return (
    <StoreLayout>
      <div className="space-y-6">
        {/* Shop Header & Wallet */}
        <div className="flex flex-wrap items-center justify-between gap-4 rounded-3xl border border-stone-200/90 bg-white p-5 shadow-xs dark:border-stone-800 dark:bg-stone-900">
          <div className="flex items-center gap-3">
            <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-rose-100 text-rose-600 dark:bg-rose-950/60">
              <Store className="h-6 w-6" />
            </div>
            <div>
              <div className="flex items-center gap-2">
                <h1 className="text-lg font-extrabold">{myShop.name}</h1>
                <span className="inline-flex items-center gap-1 rounded-full bg-emerald-50 px-2.5 py-0.5 text-[11px] font-bold text-[#006855] dark:bg-emerald-950/60 dark:text-emerald-300">
                  <CheckCircle2 className="h-3 w-3" />
                  Đã xác minh
                </span>
              </div>
              <p className="text-xs text-stone-500">
                Điểm phạt: <strong>{myShop.penaltyPoints}/10</strong> · Đánh giá:{' '}
                <strong>{myShop.ratingAvg.toFixed(1)}★</strong>
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2.5">
            <div className="rounded-2xl bg-emerald-50 px-3.5 py-2 text-xs dark:bg-emerald-950/40">
              <p className="flex items-center gap-1 text-[#006855] dark:text-emerald-300 font-semibold">
                <Wallet className="h-3.5 w-3.5" />
                Số dư khả dụng
              </p>
              <p className="price-num font-mono text-sm font-extrabold text-[#006855] dark:text-emerald-300">
                {formatCurrency(myShop.availableBalance)}
              </p>
            </div>
            <Link href="/messages">
              <Button variant="outline" size="sm">
                <MessageCircle className="mr-1.5 h-4 w-4 text-rose-600" />
                Tin nhắn khách
              </Button>
            </Link>
            <Button size="sm" onClick={() => setTab('create')}>
              <Plus className="mr-1.5 h-4 w-4" />
              Đăng bán mới
            </Button>
          </div>
        </div>

        <Tabs
          activeTab={tab}
          onChange={setTab}
          tabs={[
            {
              id: 'products',
              label: `Sản phẩm & Kho (${myProducts.length})`,
              icon: <Package className="h-4 w-4" />,
            },
            {
              id: 'create',
              label: 'Đăng bán mới',
              icon: <Plus className="h-4 w-4" />,
            },
            {
              id: 'orders',
              label: `Đơn hàng (${myOrders.length})`,
              icon: <ShoppingBag className="h-4 w-4" />,
            },
            {
              id: 'campaigns',
              label: `Sự kiện Sàn (${campaigns.length})`,
              icon: <Sparkles className="h-4 w-4" />,
            },
          ]}
        />

        {/* Stitch-inspired Create Listing Tab with Progress Bar + Live Card Preview */}
        {tab === 'create' && (
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-12 items-start">
            {/* Form Column */}
            <form
              onSubmit={(e) => {
                e.preventDefault();
                createProductMutation.mutate();
              }}
              className="space-y-5 rounded-3xl border border-stone-200/90 bg-white p-6 shadow-xs dark:border-stone-800 dark:bg-stone-900 lg:col-span-8"
            >
              {/* Completion Progress Bar */}
              <div className="rounded-2xl bg-[#FAF9F7] border border-stone-200/70 p-4 dark:bg-stone-950/60 dark:border-stone-800">
                <div className="flex items-center justify-between text-xs font-bold">
                  <span className="text-stone-700 dark:text-stone-200">
                    Độ hoàn thiện tin đăng
                  </span>
                  <span
                    className={
                      completionPercent >= 80
                        ? 'text-[#006855] dark:text-emerald-400'
                        : 'text-rose-600'
                    }
                  >
                    {completionPercent}%
                  </span>
                </div>
                <div className="mt-2 h-2 w-full overflow-hidden rounded-full bg-stone-200 dark:bg-stone-800">
                  <div
                    className={`h-full rounded-full transition-all duration-300 ${
                      completionPercent >= 80 ? 'bg-[#006855]' : 'bg-rose-600'
                    }`}
                    style={{ width: `${completionPercent}%` }}
                  />
                </div>
                <p className="mt-1.5 text-[11px] text-stone-500">
                  Tin đăng đủ ảnh rõ nét, giá tốt và mô tả chi tiết sẽ được Admin duyệt nhanh hơn và dễ chốt đơn hơn.
                </p>
              </div>

              {/* Category Quick Pills */}
              {categories.length > 0 && (
                <div>
                  <label className="text-xs font-bold text-stone-700 dark:text-stone-200">
                    Chọn nhanh danh mục
                  </label>
                  <div className="mt-2 flex flex-wrap gap-2">
                    {categories.map((c) => {
                      const active = pCatId === c.id;
                      return (
                        <button
                          key={c.id}
                          type="button"
                          onClick={() => {
                            setPCatId(active ? '' : c.id);
                            setPSpecs({});
                          }}
                          className={`rounded-full px-3.5 py-1.5 text-xs font-semibold transition-all cursor-pointer ${
                            active
                              ? 'bg-rose-600 text-white shadow-xs'
                              : 'border border-stone-200 bg-[#FAF9F7] text-stone-700 hover:border-rose-300 dark:border-stone-700 dark:bg-stone-800 dark:text-stone-300'
                          }`}
                        >
                          {c.name}
                        </button>
                      );
                    })}
                  </div>
                </div>
              )}

              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div className="sm:col-span-2">
                  <label className="text-xs font-bold">Tên sản phẩm *</label>
                  <Input
                    value={pName}
                    onChange={(e) => setPName(e.target.value)}
                    placeholder="VD: Tai nghe Sony WH-1000XM5 chính hãng fullbox"
                    required
                    className="mt-1"
                  />
                </div>
                <div>
                  <label className="text-xs font-bold">Giá gốc (VND) *</label>
                  <Input
                    type="number"
                    min={1000}
                    value={pPrice}
                    onChange={(e) => setPPrice(e.target.value)}
                    placeholder="5990000"
                    required
                    className="mt-1"
                  />
                </div>
                <div>
                  <label className="text-xs font-bold">
                    Giá khuyến mãi (tùy chọn)
                  </label>
                  <Input
                    type="number"
                    min={0}
                    value={pSalePrice}
                    onChange={(e) => setPSalePrice(e.target.value)}
                    placeholder="4990000"
                    className="mt-1"
                  />
                </div>
                <div>
                  <label className="text-xs font-bold">
                    Tồn kho của Shop *
                  </label>
                  <Input
                    type="number"
                    min={0}
                    value={pStock}
                    onChange={(e) => setPStock(e.target.value)}
                    required
                    className="mt-1"
                  />
                </div>
                <div>
                  <label className="text-xs font-bold">Thương hiệu</label>
                  <select
                    value={pBrandId}
                    onChange={(e) => setPBrandId(e.target.value)}
                    className="mt-1 h-10 w-full rounded-xl border border-stone-200 bg-white px-3 text-sm dark:border-stone-800 dark:bg-stone-900"
                  >
                    <option value="">-- Chọn thương hiệu --</option>
                    {brands.map((b) => (
                      <option key={b.id} value={b.id}>
                        {b.name}
                      </option>
                    ))}
                  </select>
                </div>
              </div>

              <SpecInputs
                categoryId={pCatId}
                fields={pSpecFields}
                value={pSpecs}
                onChange={setPSpecs}
              />

              <ImageUpload
                label="Ảnh sản phẩm chính"
                value={pThumb}
                onChange={setPThumb}
                placeholder="Tải ảnh sản phẩm rõ nét từ máy tính"
              />

              <div>
                <label className="text-xs font-bold">Mô tả chi tiết</label>
                <Textarea
                  value={pDesc}
                  onChange={(e) => setPDesc(e.target.value)}
                  rows={4}
                  placeholder="Tình trạng máy, thời gian bảo hành, phụ kiện đi kèm..."
                  className="mt-1"
                />
              </div>

              <div className="flex items-center justify-end gap-2 pt-2">
                <Button
                  type="button"
                  variant="ghost"
                  onClick={() => setTab('products')}
                >
                  Hủy
                </Button>
                <Button
                  type="submit"
                  size="lg"
                  isLoading={createProductMutation.isPending}
                >
                  Đăng bán lên sàn
                </Button>
              </div>
            </form>

            {/* Sticky Live Product Card Preview */}
            <aside className="lg:col-span-4 lg:sticky lg:top-20 space-y-3">
              <div className="flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-stone-500">
                <Eye className="h-4 w-4 text-rose-600" />
                Xem trước thẻ hiển thị
              </div>

              <div className="overflow-hidden rounded-2xl border border-stone-200/90 bg-white shadow-md dark:border-stone-800 dark:bg-stone-900">
                <div className="relative aspect-square w-full bg-stone-100 dark:bg-stone-800">
                  {pThumb ? (
                    <img
                      src={pThumb}
                      alt="Preview"
                      className="h-full w-full object-cover"
                    />
                  ) : (
                    <div className="flex h-full w-full flex-col items-center justify-center text-stone-400">
                      <Package className="h-12 w-12 opacity-50" />
                      <span className="mt-2 text-xs">Chưa có ảnh sản phẩm</span>
                    </div>
                  )}
                  <div className="absolute left-2.5 top-2.5 flex gap-1.5">
                    {previewDiscount > 0 && (
                      <span className="rounded-full bg-[#FEA619] px-2.5 py-0.5 text-[11px] font-extrabold text-stone-950">
                        -{previewDiscount}%
                      </span>
                    )}
                    <span className="inline-flex items-center gap-1 rounded-full bg-[#006855]/90 px-2 py-0.5 text-[10px] font-bold text-white">
                      <ShieldCheck className="h-3 w-3" />
                      Escrow
                    </span>
                  </div>
                </div>

                <div className="p-4">
                  <div className="flex items-center gap-1.5 text-[11px]">
                    <span className="font-bold text-[#006855] dark:text-emerald-400">
                      {myShop.name}
                    </span>
                    {selectedCategoryName && (
                      <>
                        <span className="text-stone-400">•</span>
                        <span className="text-stone-400">
                          {selectedCategoryName}
                        </span>
                      </>
                    )}
                  </div>
                  <h3 className="mt-1 line-clamp-2 text-sm font-bold text-stone-900 dark:text-stone-100">
                    {pName.trim() || 'Tên sản phẩm của bạn sẽ hiển thị ở đây'}
                  </h3>
                  <div className="mt-2 flex items-center gap-2 text-xs text-stone-500">
                    <span className="flex items-center gap-0.5 font-semibold text-amber-500">
                      <Star className="h-3.5 w-3.5 fill-amber-400 text-amber-400" />
                      5.0
                    </span>
                    <span>•</span>
                    <span>Kho: {Number(pStock || 0)}</span>
                  </div>
                  <div className="mt-3">
                    <p className="price-num text-base font-extrabold text-rose-600">
                      {formatCurrency(
                        previewSalePrice > 0 ? previewSalePrice : previewPrice,
                      )}
                    </p>
                    {previewSalePrice > 0 && previewPrice > previewSalePrice && (
                      <p className="price-num text-xs text-stone-400 line-through">
                        {formatCurrency(previewPrice)}
                      </p>
                    )}
                  </div>
                </div>
              </div>
            </aside>
          </div>
        )}

        {/* Products & Stock Management */}
        {tab === 'products' && (
          <div className="overflow-x-auto rounded-3xl border border-stone-200/90 bg-white shadow-xs dark:border-stone-800 dark:bg-stone-900">
            <table className="w-full text-left text-sm">
              <thead className="border-b border-stone-100 bg-[#FAF9F7] text-xs uppercase text-stone-500 dark:border-stone-800 dark:bg-stone-950/50">
                <tr>
                  <th className="px-4 py-3">Sản phẩm</th>
                  <th className="px-4 py-3">Giá bán</th>
                  <th className="px-4 py-3">Tồn kho của Shop</th>
                  <th className="px-4 py-3">Trạng thái duyệt</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-stone-100 dark:divide-stone-800">
                {myProducts.map((p) => (
                  <tr key={p.id}>
                    <td className="px-4 py-3 font-semibold">{p.name}</td>
                    <td className="price-num px-4 py-3 font-mono font-bold text-rose-600">
                      {formatCurrency(p.salePrice ?? p.price)}
                    </td>
                    <td className="px-4 py-3">
                      <div className="flex items-center gap-2">
                        <input
                          type="number"
                          min={0}
                          defaultValue={p.stock}
                          onBlur={(e) => {
                            const val = Number(e.target.value);
                            if (!Number.isNaN(val) && val !== p.stock) {
                              updateStockMutation.mutate({
                                id: p.id,
                                stock: val,
                              });
                            }
                          }}
                          className="h-8 w-20 rounded-lg border border-stone-200 px-2 text-xs font-mono dark:border-stone-700 dark:bg-stone-800"
                        />
                        <span className="text-[11px] text-stone-400">
                          (Đã bán {p.soldCount})
                        </span>
                      </div>
                    </td>
                    <td className="px-4 py-3 text-xs">
                      <span
                        className={`rounded-full px-2.5 py-0.5 font-semibold ${
                          p.approvalStatus === 'approved'
                            ? 'bg-emerald-50 text-[#006855]'
                            : p.approvalStatus === 'rejected'
                              ? 'bg-rose-50 text-rose-700'
                              : 'bg-amber-50 text-amber-700'
                        }`}
                      >
                        {p.approvalStatus === 'approved'
                          ? 'Đã duyệt'
                          : p.approvalStatus === 'rejected'
                            ? 'Bị từ chối'
                            : 'Chờ Admin duyệt'}
                      </span>
                    </td>
                  </tr>
                ))}
                {myProducts.length === 0 && (
                  <tr>
                    <td
                      colSpan={4}
                      className="px-4 py-8 text-center text-xs text-stone-400"
                    >
                      Chưa có sản phẩm nào. Bấm &quot;Đăng bán mới&quot; để bắt đầu bán!
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        )}

        {/* Shop Orders */}
        {tab === 'orders' && (
          <div className="space-y-3">
            {myOrders.length === 0 ? (
              <div className="rounded-3xl border border-stone-200 bg-white p-8 text-center text-xs text-stone-400 dark:border-stone-800 dark:bg-stone-900">
                Gian hàng chưa có đơn hàng nào.
              </div>
            ) : (
              myOrders.map((o) => (
                <div
                  key={o.id}
                  className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-stone-200/90 bg-white p-4 dark:border-stone-800 dark:bg-stone-900"
                >
                  <div>
                    <p className="font-mono text-sm font-bold text-rose-600">
                      {o.orderCode}
                    </p>
                    <p className="text-xs text-stone-500">
                      Người nhận: {o.shippingName} · {o.shippingPhone} ·{' '}
                      {formatDate(o.createdAt)}
                    </p>
                  </div>
                  <div className="flex items-center gap-3">
                    <span className="price-num font-mono text-sm font-bold">
                      {formatCurrency(o.totalAmount)}
                    </span>
                    <span
                      className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${ORDER_STATUS_META[o.status].color}`}
                    >
                      {ORDER_STATUS_META[o.status].label}
                    </span>
                  </div>
                </div>
              ))
            )}
          </div>
        )}

        {/* Platform Campaigns */}
        {tab === 'campaigns' && (
          <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
            {campaigns.map((c) => (
              <div
                key={c.id}
                className="rounded-3xl border border-amber-200/80 bg-white p-5 shadow-xs dark:border-stone-800 dark:bg-stone-900"
              >
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <h3 className="font-extrabold text-base text-stone-900 dark:text-stone-100">
                      {c.name}
                    </h3>
                    <p className="mt-1 text-xs text-stone-500">
                      {formatDate(c.startDate)} → {formatDate(c.endDate)} · Giảm tối thiểu{' '}
                      <strong className="text-rose-600">
                        {c.minDiscountPercent}%
                      </strong>{' '}
                      · Tối đa {c.maxSlots} slot
                    </p>
                  </div>
                  <Button
                    size="sm"
                    onClick={() => setSelectedCampaign(c)}
                    disabled={myProducts.length === 0}
                  >
                    Đăng ký SP
                  </Button>
                </div>
                {c.description && (
                  <p className="mt-2 text-xs text-stone-600 dark:text-stone-400">
                    {c.description}
                  </p>
                )}
              </div>
            ))}
          </div>
        )}
      </div>

      {/* Modal: Register Product into Campaign */}
      <Modal
        isOpen={!!selectedCampaign}
        onClose={() => setSelectedCampaign(null)}
        title={`Đăng ký tham gia: ${selectedCampaign?.name ?? ''}`}
        description={`Yêu cầu giảm tối thiểu ${selectedCampaign?.minDiscountPercent ?? 0}% so với giá gốc`}
        maxWidth="sm"
      >
        <form
          onSubmit={(e) => {
            e.preventDefault();
            registerCampaignMutation.mutate();
          }}
          className="space-y-4"
        >
          <div>
            <label className="text-xs font-semibold">Chọn sản phẩm *</label>
            <select
              value={regProductId}
              onChange={(e) => setRegProductId(e.target.value)}
              required
              className="mt-1 h-10 w-full rounded-xl border border-stone-200 bg-white px-3 text-sm dark:border-stone-800 dark:bg-stone-900"
            >
              <option value="">-- Chọn sản phẩm của shop --</option>
              {myProducts.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name} (Gốc: {formatCurrency(p.price)})
                </option>
              ))}
            </select>
          </div>
          <div>
            <label className="text-xs font-semibold">
              Giá chạy sự kiện (VND) *
            </label>
            <Input
              type="number"
              value={regPrice}
              onChange={(e) => setRegPrice(e.target.value)}
              required
              className="mt-1"
            />
          </div>
          <div className="flex justify-end gap-2">
            <Button
              type="button"
              variant="ghost"
              onClick={() => setSelectedCampaign(null)}
            >
              Hủy
            </Button>
            <Button
              type="submit"
              isLoading={registerCampaignMutation.isPending}
            >
              Gửi đăng ký
            </Button>
          </div>
        </form>
      </Modal>
    </StoreLayout>
  );
}
