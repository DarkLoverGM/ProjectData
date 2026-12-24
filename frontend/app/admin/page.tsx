'use client';

import * as React from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Activity,
  LayoutDashboard,
  Package,
  Layers,
  Award,
  Tag,
  ShoppingBag,
  Users,
  Shield,
  Plus,
  Trash2,
  RefreshCw,
  ExternalLink,
  LogOut,
  Search,
  AlertTriangle,
  CheckCircle2,
  Clock,
  DollarSign,
  Menu,
  X,
  MessageSquareWarning,
  Camera,
  Store,
  Sparkles,
  ListChecks,
} from 'lucide-react';
import { api } from '@/lib/api';
import { getSocket } from '@/lib/socket';
import {
  Brand,
  Campaign,
  Category,
  Complaint,
  ComplaintStatus,
  Coupon,
  Customer,
  DiscountType,
  Order,
  OrderStats,
  OrderStatus,
  PaginatedResponse,
  Product,
  Shop,
  ShopStatus,
  User,
  UserRole,
} from '@/lib/types';
import {
  COMPLAINT_STATUS_META,
  formatCurrency,
  formatDate,
  ORDER_STATUS_META,
  PAYMENT_STATUS_META,
} from '@/lib/utils';
import { useAuthStore } from '@/store/useAuthStore';
import { Button } from '@/components/ui/button';
import { ImageUpload } from '@/components/ui/image-upload';
import { Input } from '@/components/ui/input';
import { Textarea } from '@/components/ui/textarea';
import { Modal } from '@/components/ui/modal';
import { toast } from 'sonner';
import { TrashModal, type TrashResource } from '@/components/admin/TrashModal';
import { SpecTemplateEditor } from '@/components/admin/SpecTemplateEditor';
import { SpecInputs } from '@/components/shop/SpecInputs';
import { SpecDraft, specDraftToPayload } from '@/lib/specs';

type SectionId =
  | 'overview'
  | 'orders'
  | 'complaints'
  | 'shops'
  | 'campaigns'
  | 'products'
  | 'catalog'
  | 'coupons'
  | 'customers'
  | 'users';

export default function AdminNocPage() {
  const router = useRouter();
  const queryClient = useQueryClient();
  const user = useAuthStore((s) => s.user);
  const logout = useAuthStore((s) => s.logout);
  const isAdminOrStaff = user?.role === 'admin' || user?.role === 'staff';

  const [section, setSection] = React.useState<SectionId>('overview');
  const [sidebarOpen, setSidebarOpen] = React.useState(false);
  const [searchText, setSearchText] = React.useState('');
  const [nowStr, setNowStr] = React.useState('');
  const [queueMetrics, setQueueMetrics] = React.useState({
    inQueue: 0,
    processing: false,
    processedCount: 0,
  });

  React.useEffect(() => {
    if (!isAdminOrStaff) return;
    api
      .get('/orders/queue-metrics')
      .then((res) => setQueueMetrics(res.data))
      .catch(() => {});

    const socket = getSocket();
    const onMetrics = (m: {
      inQueue: number;
      processing: boolean;
      processedCount: number;
    }) => setQueueMetrics(m);
    socket.on('queue:metrics', onMetrics);
    return () => {
      socket.off('queue:metrics', onMetrics);
    };
  }, [isAdminOrStaff]);

  // Live NOC clock
  React.useEffect(() => {
    const updateClock = () => {
      setNowStr(
        new Date().toLocaleTimeString('vi-VN', {
          hour: '2-digit',
          minute: '2-digit',
          second: '2-digit',
        }),
      );
    };
    updateClock();
    const id = setInterval(updateClock, 1000);
    return () => clearInterval(id);
  }, []);

  // Modals & forms
  const [productModalOpen, setProductModalOpen] = React.useState(false);
  const [trashResource, setTrashResource] =
    React.useState<TrashResource | null>(null);
  const [catName, setCatName] = React.useState('');
  const [catParentId, setCatParentId] = React.useState('');
  const [specCategory, setSpecCategory] = React.useState<Category | null>(null);
  const [brandName, setBrandName] = React.useState('');

  const [pName, setPName] = React.useState('');
  const [pSku, setPSku] = React.useState('');
  const [pPrice, setPPrice] = React.useState('');
  const [pSalePrice, setPSalePrice] = React.useState('');
  const [pStock, setPStock] = React.useState('10');
  const [pThumb, setPThumb] = React.useState('');
  const [pCatId, setPCatId] = React.useState('');
  const [pBrandId, setPBrandId] = React.useState('');
  const [pDesc, setPDesc] = React.useState('');
  const [pFeatured, setPFeatured] = React.useState(false);
  const [pSpecs, setPSpecs] = React.useState<SpecDraft>({});

  const [cCode, setCCode] = React.useState('');
  const [cType, setCType] = React.useState<DiscountType>('percent');
  const [cValue, setCValue] = React.useState('');
  const [cMinOrder, setCMinOrder] = React.useState('0');
  const [cDesc, setCDesc] = React.useState('');

  // Complaint reply state
  const [replyTarget, setReplyTarget] = React.useState<Complaint | null>(null);
  const [replyText, setReplyText] = React.useState('');
  const [replyStatus, setReplyStatus] =
    React.useState<ComplaintStatus>('resolved');

  // Queries
  const { data: stats, isFetching: fetchingStats } = useQuery<OrderStats>({
    queryKey: ['admin', 'stats'],
    queryFn: async () => (await api.get('/orders/stats')).data,
    enabled: isAdminOrStaff,
  });

  const { data: productsData } = useQuery<PaginatedResponse<Product>>({
    queryKey: ['admin', 'products'],
    queryFn: async () =>
      (await api.get('/products?includeInactive=true&limit=100')).data,
    enabled: isAdminOrStaff,
  });

  const { data: categories = [] } = useQuery<Category[]>({
    queryKey: ['admin', 'categories'],
    queryFn: async () => (await api.get('/categories')).data,
    enabled: isAdminOrStaff,
  });
  const pSpecFields =
    categories.find((c) => c.id === pCatId)?.specFields ?? [];

  const { data: brands = [] } = useQuery<Brand[]>({
    queryKey: ['admin', 'brands'],
    queryFn: async () => (await api.get('/brands')).data,
    enabled: isAdminOrStaff,
  });

  const { data: coupons = [] } = useQuery<Coupon[]>({
    queryKey: ['admin', 'coupons'],
    queryFn: async () => (await api.get('/coupons')).data,
    enabled: isAdminOrStaff,
  });

  const { data: ordersData } = useQuery<PaginatedResponse<Order>>({
    queryKey: ['admin', 'orders'],
    queryFn: async () => (await api.get('/orders?limit=100')).data,
    enabled: isAdminOrStaff,
  });

  const { data: customersData } = useQuery<PaginatedResponse<Customer>>({
    queryKey: ['admin', 'customers'],
    queryFn: async () => (await api.get('/customers?limit=100')).data,
    enabled: isAdminOrStaff,
  });

  const { data: usersData } = useQuery<PaginatedResponse<User>>({
    queryKey: ['admin', 'users'],
    queryFn: async () => (await api.get('/users?limit=100')).data,
    enabled: isAdminOrStaff,
  });

  const { data: complaintsData } = useQuery<PaginatedResponse<Complaint>>({
    queryKey: ['admin', 'complaints'],
    queryFn: async () => (await api.get('/complaints?limit=100')).data,
    enabled: isAdminOrStaff,
  });

  const { data: shops = [] } = useQuery<Shop[]>({
    queryKey: ['admin', 'shops'],
    queryFn: async () => (await api.get('/shops?all=true')).data,
    enabled: isAdminOrStaff,
  });

  const { data: campaigns = [] } = useQuery<Campaign[]>({
    queryKey: ['admin', 'campaigns'],
    queryFn: async () => (await api.get('/campaigns')).data,
    enabled: isAdminOrStaff,
  });

  const [campName, setCampName] = React.useState('');
  const [campDiscount, setCampDiscount] = React.useState('10');
  const [campSlots, setCampSlots] = React.useState('20');

  const reviewShopMutation = useMutation({
    mutationFn: async ({
      id,
      status,
      addPenaltyPoints,
    }: {
      id: string;
      status: ShopStatus;
      addPenaltyPoints?: number;
    }) => api.patch(`/shops/${id}/review`, { status, addPenaltyPoints }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'shops'] });
      queryClient.invalidateQueries({ queryKey: ['admin', 'users'] });
      toast.success('Đã cập nhật trạng thái gian hàng');
    },
  });

  const approveProductMutation = useMutation({
    mutationFn: async ({
      id,
      status,
    }: {
      id: string;
      status: 'approved' | 'rejected';
    }) => api.patch(`/products/${id}/approve`, { status }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'products'] });
      toast.success('Đã duyệt sản phẩm');
    },
  });

  const createCampaignMutation = useMutation({
    mutationFn: async () => {
      const now = new Date();
      const end = new Date(now.getTime() + 14 * 24 * 60 * 60 * 1000);
      return api.post('/campaigns', {
        name: campName.trim(),
        startDate: now.toISOString(),
        endDate: end.toISOString(),
        minDiscountPercent: Number(campDiscount || 10),
        maxSlots: Number(campSlots || 20),
      });
    },
    onSuccess: () => {
      setCampName('');
      queryClient.invalidateQueries({ queryKey: ['admin', 'campaigns'] });
      toast.success('Đã tạo sự kiện sàn mới');
    },
  });

  const reviewCampaignRegMutation = useMutation({
    mutationFn: async ({
      id,
      status,
    }: {
      id: string;
      status: 'approved' | 'rejected';
    }) => api.patch(`/campaigns/registrations/${id}/review`, { status }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'campaigns'] });
      toast.success('Đã duyệt sản phẩm tham gia sự kiện');
    },
  });

  const replyComplaintMutation = useMutation({
    mutationFn: async () => {
      if (!replyTarget) return;
      return (
        await api.patch(`/complaints/${replyTarget.id}/reply`, {
          staffReply: replyText.trim(),
          status: replyStatus,
        })
      ).data;
    },
    onSuccess: () => {
      setReplyTarget(null);
      setReplyText('');
      queryClient.invalidateQueries({ queryKey: ['admin', 'complaints'] });
      toast.success('Đã gửi phản hồi khiếu nại tới khách hàng!');
    },
    onError: (e: any) =>
      toast.error(e.response?.data?.message || 'Không thể gửi phản hồi'),
  });

  const refreshAll = () => {
    queryClient.invalidateQueries({ queryKey: ['admin'] });
    toast.success('Đã đồng bộ dữ liệu mới nhất');
  };

  // Mutations
  const createCategoryMutation = useMutation({
    mutationFn: async () =>
      api.post('/categories', {
        name: catName.trim(),
        parentId: catParentId || undefined,
      }),
    onSuccess: () => {
      setCatName('');
      setCatParentId('');
      queryClient.invalidateQueries({ queryKey: ['admin', 'categories'] });
      toast.success('Đã thêm danh mục');
    },
    onError: (e: any) =>
      toast.error(e.response?.data?.message || 'Lỗi tạo danh mục'),
  });

  const updateCategoryParentMutation = useMutation({
    mutationFn: async ({ id, parentId }: { id: string; parentId: string | null }) =>
      api.patch(`/categories/${id}`, { parentId }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'categories'] });
      toast.success('Đã đổi danh mục cha');
    },
    onError: (e: any) =>
      toast.error(e.response?.data?.message || 'Không thể đổi danh mục cha'),
  });

  /** Danh mục sắp theo cây (cha trước, con thụt lề sau) */
  const categoryTree = React.useMemo(() => {
    const byParent = new Map<string | null, Category[]>();
    const ids = new Set(categories.map((c) => c.id));
    for (const c of categories) {
      // cha không còn trong danh sách (vd: đã xóa) -> coi như gốc
      const key = c.parentId && ids.has(c.parentId) ? c.parentId : null;
      byParent.set(key, [...(byParent.get(key) ?? []), c]);
    }
    const result: { cat: Category; depth: number }[] = [];
    const walk = (parentId: string | null, depth: number) => {
      for (const c of byParent.get(parentId) ?? []) {
        result.push({ cat: c, depth });
        walk(c.id, depth + 1);
      }
    };
    walk(null, 0);
    return result;
  }, [categories]);

  /** id của danh mục và toàn bộ con cháu (không được chọn làm cha của chính nó) */
  const categoryDescendants = React.useCallback(
    (id: string) => {
      const out = new Set([id]);
      let added = true;
      while (added) {
        added = false;
        for (const c of categories) {
          if (c.parentId && out.has(c.parentId) && !out.has(c.id)) {
            out.add(c.id);
            added = true;
          }
        }
      }
      return out;
    },
    [categories],
  );

  const deleteCategoryMutation = useMutation({
    mutationFn: async (id: string) => api.delete(`/categories/${id}`),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'categories'] });
      queryClient.invalidateQueries({ queryKey: ['admin', 'trash', 'categories'] });
      toast.success('Đã xóa danh mục');
    },
    onError: (e: any) =>
      toast.error(e.response?.data?.message || 'Không thể xóa'),
  });

  const createBrandMutation = useMutation({
    mutationFn: async () => api.post('/brands', { name: brandName.trim() }),
    onSuccess: () => {
      setBrandName('');
      queryClient.invalidateQueries({ queryKey: ['admin', 'brands'] });
      toast.success('Đã thêm thương hiệu');
    },
    onError: (e: any) =>
      toast.error(e.response?.data?.message || 'Lỗi tạo thương hiệu'),
  });

  const deleteBrandMutation = useMutation({
    mutationFn: async (id: string) => api.delete(`/brands/${id}`),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'brands'] });
      queryClient.invalidateQueries({ queryKey: ['admin', 'trash', 'brands'] });
      toast.success('Đã xóa thương hiệu');
    },
    onError: (e: any) =>
      toast.error(e.response?.data?.message || 'Không thể xóa'),
  });

  const createProductMutation = useMutation({
    mutationFn: async () =>
      api.post('/products', {
        name: pName.trim(),
        sku: pSku.trim() || undefined,
        price: Number(pPrice),
        salePrice: pSalePrice ? Number(pSalePrice) : undefined,
        stock: Number(pStock || 0),
        thumbnailUrl: pThumb.trim() || undefined,
        categoryId: pCatId || undefined,
        brandId: pBrandId || undefined,
        description: pDesc.trim(),
        isFeatured: pFeatured,
        specs: specDraftToPayload(pSpecFields, pSpecs),
      }),
    onSuccess: () => {
      setProductModalOpen(false);
      setPName('');
      setPSku('');
      setPPrice('');
      setPSalePrice('');
      setPStock('10');
      setPThumb('');
      setPDesc('');
      setPSpecs({});
      queryClient.invalidateQueries({ queryKey: ['admin', 'products'] });
      queryClient.invalidateQueries({ queryKey: ['admin', 'stats'] });
      toast.success('Đã thêm sản phẩm mới');
    },
    onError: (e: any) =>
      toast.error(e.response?.data?.message || 'Lỗi tạo sản phẩm'),
  });

  const deleteProductMutation = useMutation({
    mutationFn: async (id: string) => api.delete(`/products/${id}`),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'products'] });
      queryClient.invalidateQueries({ queryKey: ['admin', 'stats'] });
      queryClient.invalidateQueries({ queryKey: ['admin', 'trash', 'products'] });
      toast.success('Đã xóa sản phẩm');
    },
    onError: (e: any) =>
      toast.error(e.response?.data?.message || 'Không thể xóa'),
  });

  const createCouponMutation = useMutation({
    mutationFn: async () =>
      api.post('/coupons', {
        code: cCode.trim().toUpperCase(),
        discountType: cType,
        discountValue: Number(cValue),
        minOrderAmount: Number(cMinOrder || 0),
        description: cDesc.trim() || undefined,
      }),
    onSuccess: () => {
      setCCode('');
      setCValue('');
      setCDesc('');
      queryClient.invalidateQueries({ queryKey: ['admin', 'coupons'] });
      toast.success('Đã tạo mã giảm giá');
    },
    onError: (e: any) =>
      toast.error(e.response?.data?.message || 'Lỗi tạo mã giảm giá'),
  });

  const deleteCouponMutation = useMutation({
    mutationFn: async (id: string) => api.delete(`/coupons/${id}`),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'coupons'] });
      queryClient.invalidateQueries({ queryKey: ['admin', 'trash', 'coupons'] });
      toast.success('Đã xóa mã giảm giá');
    },
    onError: (e: any) =>
      toast.error(e.response?.data?.message || 'Không thể xóa'),
  });

  const updateOrderStatusMutation = useMutation({
    mutationFn: async ({ id, status }: { id: string; status: OrderStatus }) =>
      api.patch(`/orders/${id}/status`, { status }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'orders'] });
      queryClient.invalidateQueries({ queryKey: ['admin', 'stats'] });
      toast.success('Đã cập nhật trạng thái đơn hàng');
    },
  });

  const updateUserRoleMutation = useMutation({
    mutationFn: async ({ id, role }: { id: string; role: UserRole }) =>
      api.patch(`/users/${id}`, { role }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'users'] });
      toast.success('Đã cập nhật quyền tài khoản');
    },
    onError: (e: any) =>
      toast.error(e.response?.data?.message || 'Chỉ Admin mới đổi được quyền'),
  });

  if (!isAdminOrStaff) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-slate-950 p-4 text-slate-100">
        <div className="w-full max-w-md rounded-2xl border border-slate-800 bg-slate-900 p-8 text-center shadow-2xl">
          <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-rose-500/10 text-rose-400">
            <Shield className="h-6 w-6" />
          </div>
          <h1 className="mt-4 text-lg font-bold">
            Khu vực quản trị NOC (Admin / Staff)
          </h1>
          <p className="mt-2 text-xs text-slate-400">
            Vui lòng đăng nhập bằng tài khoản Admin (
            <span className="font-mono text-indigo-400">admin@shopnova.vn</span>{' '}
            / <span className="font-mono text-indigo-400">password123</span>).
          </p>
          <div className="mt-5 flex justify-center gap-2">
            <Link href="/login">
              <Button size="sm">Đăng nhập Admin</Button>
            </Link>
            <Link href="/">
              <Button
                size="sm"
                variant="outline"
                className="border-slate-700 bg-slate-800 text-slate-200 hover:bg-slate-700"
              >
                Về cửa hàng
              </Button>
            </Link>
          </div>
        </div>
      </div>
    );
  }

  const orders = ordersData?.items ?? [];
  const products = productsData?.items ?? [];
  const customers = customersData?.items ?? [];
  const users = usersData?.items ?? [];
  const complaints = complaintsData?.items ?? [];
  const openComplaintsCount = complaints.filter(
    (c) => c.status === 'open' || c.status === 'in_progress',
  ).length;
  const lowStockProducts = products.filter((p) => p.stock <= 5);

  const navGroups: Array<{
    title: string;
    items: Array<{
      id: SectionId;
      label: string;
      icon: React.ComponentType<{ className?: string }>;
      badge?: number;
    }>;
  }> = [
    {
      title: 'Vận hành (Operations)',
      items: [
        { id: 'overview', label: 'Trung tâm NOC', icon: LayoutDashboard },
        {
          id: 'orders',
          label: 'Đơn hàng',
          icon: ShoppingBag,
          badge: stats?.pendingOrders || undefined,
        },
        {
          id: 'complaints',
          label: 'Khiếu nại',
          icon: MessageSquareWarning,
          badge: openComplaintsCount || undefined,
        },
        {
          id: 'shops',
          label: 'Gian hàng C2C',
          icon: Store,
          badge:
            shops.filter((s) => s.status === 'pending').length || undefined,
        },
        {
          id: 'campaigns',
          label: 'Sự kiện Sàn (B)',
          icon: Sparkles,
        },
        { id: 'customers', label: 'Khách hàng', icon: Users },
      ],
    },
    {
      title: 'Kho & Danh mục',
      items: [
        {
          id: 'products',
          label: 'Sản phẩm',
          icon: Package,
          badge: lowStockProducts.length || undefined,
        },
        { id: 'catalog', label: 'Danh mục & Brand', icon: Layers },
        { id: 'coupons', label: 'Mã giảm giá', icon: Tag },
      ],
    },
    {
      title: 'Hệ thống',
      items: [{ id: 'users', label: 'Tài khoản & Quyền', icon: Shield }],
    },
  ];

  const sectionLabels: Record<SectionId, string> = {
    overview: 'Trung tâm Giám sát & Vận hành (NOC)',
    orders: 'Quản lý Đơn hàng',
    complaints: 'Tiếp nhận & Trả lời Khiếu nại',
    shops: 'Duyệt Gian hàng C2C & Điểm phạt',
    campaigns: 'Sự kiện Sàn (Hỗ trợ C2C)',
    products: 'Quản lý Kho & Sản phẩm',
    catalog: 'Danh mục & Thương hiệu',
    coupons: 'Quản lý Mã giảm giá',
    customers: 'Hồ sơ Khách hàng',
    users: 'Tài khoản & Phân quyền',
  };

  const q = searchText.trim().toLowerCase();
  const filteredProducts = q
    ? products.filter(
        (p) =>
          p.name.toLowerCase().includes(q) || p.sku.toLowerCase().includes(q),
      )
    : products;
  const filteredOrders = q
    ? orders.filter(
        (o) =>
          o.orderCode.toLowerCase().includes(q) ||
          o.shippingName.toLowerCase().includes(q) ||
          o.shippingPhone.includes(q),
      )
    : orders;

  return (
    <div className="flex min-h-screen bg-slate-950 text-slate-100">
      {/* Mobile Sidebar Overlay */}
      {sidebarOpen && (
        <div
          className="fixed inset-0 z-40 bg-black/60 lg:hidden"
          onClick={() => setSidebarOpen(false)}
        />
      )}

      {/* NOC Left Sidebar */}
      <aside
        className={`fixed inset-y-0 left-0 z-50 flex w-64 flex-col border-r border-slate-800/90 bg-slate-950 transition-transform lg:static lg:translate-x-0 ${
          sidebarOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        {/* Brand + Live Status */}
        <div className="flex h-14 items-center justify-between border-b border-slate-800/90 px-4">
          <div className="flex items-center gap-2.5">
            <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-indigo-600 text-white shadow-lg shadow-indigo-600/30">
              <Activity className="h-4 w-4" />
            </div>
            <div>
              <p className="text-sm font-bold tracking-tight text-white leading-none">
                ShopNova NOC
              </p>
              <p className="mt-1 flex items-center gap-1.5 font-mono text-[10px] text-emerald-400">
                <span className="h-1.5 w-1.5 rounded-full bg-emerald-400 animate-pulse" />
                SYSTEM ONLINE
              </p>
            </div>
          </div>
          <button
            onClick={() => setSidebarOpen(false)}
            className="text-slate-400 hover:text-white lg:hidden"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        {/* Navigation Groups */}
        <nav className="flex-1 overflow-y-auto px-3 py-4 space-y-5">
          {navGroups.map((group) => (
            <div key={group.title}>
              <p className="px-3 mb-2 font-mono text-[10px] font-semibold uppercase tracking-wider text-slate-500">
                {group.title}
              </p>
              <div className="space-y-1">
                {group.items.map((item) => {
                  const Icon = item.icon;
                  const active = section === item.id;
                  return (
                    <button
                      key={item.id}
                      onClick={() => {
                        setSection(item.id);
                        setSearchText('');
                        setSidebarOpen(false);
                      }}
                      className={`flex w-full items-center justify-between rounded-lg px-3 py-2 text-xs font-medium transition-colors cursor-pointer ${
                        active
                          ? 'bg-indigo-600/20 text-indigo-300 border border-indigo-500/30'
                          : 'text-slate-400 hover:bg-slate-900 hover:text-slate-100 border border-transparent'
                      }`}
                    >
                      <span className="flex items-center gap-2.5">
                        <Icon className="h-4 w-4" />
                        {item.label}
                      </span>
                      {item.badge !== undefined && (
                        <span className="rounded bg-amber-500/20 px-1.5 py-0.5 font-mono text-[10px] font-bold text-amber-300">
                          {item.badge}
                        </span>
                      )}
                    </button>
                  );
                })}
              </div>
            </div>
          ))}
        </nav>

        {/* Bottom links */}
        <div className="border-t border-slate-800/90 p-3 space-y-1.5">
          <Link
            href="/"
            className="flex items-center gap-2 rounded-lg px-3 py-2 text-xs font-medium text-slate-300 hover:bg-slate-900 transition-colors"
          >
            <ExternalLink className="h-4 w-4 text-slate-400" />
            Mở trang Cửa hàng
          </Link>
          <button
            onClick={() => {
              logout();
              router.push('/login');
            }}
            className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-xs font-medium text-rose-400 hover:bg-rose-950/40 transition-colors cursor-pointer"
          >
            <LogOut className="h-4 w-4" />
            Đăng xuất ({user?.username})
          </button>
        </div>
      </aside>

      {/* Main NOC Workspace */}
      <div className="flex flex-1 flex-col min-w-0">
        {/* Top Telemetry Bar */}
        <header className="sticky top-0 z-30 flex h-14 items-center justify-between gap-4 border-b border-slate-800/90 bg-slate-950/90 px-4 backdrop-blur-md sm:px-6">
          <div className="flex items-center gap-3 min-w-0">
            <button
              onClick={() => setSidebarOpen(true)}
              className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 lg:hidden"
            >
              <Menu className="h-5 w-5" />
            </button>
            <h1 className="truncate text-sm font-bold text-white">
              {sectionLabels[section]}
            </h1>
          </div>

          <div className="flex items-center gap-3">
            <div className="hidden sm:flex items-center gap-2 rounded-lg border border-slate-800 bg-slate-900 px-2.5 py-1 font-mono text-[11px] text-slate-300">
              <span className="h-2 w-2 rounded-full bg-emerald-500 animate-pulse" />
              <span>WS: LIVE</span>
              <span className="text-slate-600">|</span>
              <span className={queueMetrics.inQueue > 0 ? 'text-amber-400' : ''}>
                QUEUE: {queueMetrics.inQueue}
              </span>
              <span className="text-slate-600">|</span>
              <span>PG:17 OK</span>
              <span className="text-slate-600">|</span>
              <span>{nowStr || '--:--:--'}</span>
            </div>

            <button
              onClick={refreshAll}
              className="flex h-8 w-8 items-center justify-center rounded-lg border border-slate-800 bg-slate-900 text-slate-300 hover:bg-slate-800 hover:text-white cursor-pointer"
              title="Làm mới dữ liệu"
            >
              <RefreshCw
                className={`h-3.5 w-3.5 ${fetchingStats ? 'animate-spin' : ''}`}
              />
            </button>

            <Button
              size="sm"
              onClick={() => setProductModalOpen(true)}
              className="h-8 text-xs"
            >
              <Plus className="mr-1 h-3.5 w-3.5" />
              Thêm SP
            </Button>
          </div>
        </header>

        {/* Workspace Content */}
        <main className="flex-1 p-4 sm:p-6 space-y-5 overflow-x-hidden">
          {/* OVERVIEW NOC DASHBOARD */}
          {section === 'overview' && (
            <>
              {/* KPI Telemetry Strip */}
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
                <div className="rounded-xl border border-slate-800 bg-slate-900/70 p-4">
                  <div className="flex items-center justify-between text-xs text-slate-400">
                    <span className="font-mono uppercase">Doanh thu</span>
                    <DollarSign className="h-4 w-4 text-emerald-400" />
                  </div>
                  <p className="mt-2 font-mono text-2xl font-bold text-white">
                    {formatCurrency(stats?.totalRevenue ?? 0)}
                  </p>
                  <p className="mt-1 text-[11px] text-emerald-400">
                    Không tính đơn đã hủy
                  </p>
                </div>

                <div className="rounded-xl border border-slate-800 bg-slate-900/70 p-4">
                  <div className="flex items-center justify-between text-xs text-slate-400">
                    <span className="font-mono uppercase">Đơn hàng</span>
                    <ShoppingBag className="h-4 w-4 text-indigo-400" />
                  </div>
                  <p className="mt-2 font-mono text-2xl font-bold text-white">
                    {stats?.totalOrders ?? 0}
                  </p>
                  <p className="mt-1 flex items-center gap-1 text-[11px] text-amber-400">
                    <Clock className="h-3 w-3" />
                    {stats?.pendingOrders ?? 0} đơn chờ xác nhận
                  </p>
                </div>

                <div className="rounded-xl border border-slate-800 bg-slate-900/70 p-4">
                  <div className="flex items-center justify-between text-xs text-slate-400">
                    <span className="font-mono uppercase">Sản phẩm</span>
                    <Package className="h-4 w-4 text-violet-400" />
                  </div>
                  <p className="mt-2 font-mono text-2xl font-bold text-white">
                    {stats?.totalProducts ?? 0}
                  </p>
                  <p className="mt-1 flex items-center gap-1 text-[11px] text-slate-400">
                    {lowStockProducts.length > 0 ? (
                      <span className="text-rose-400 flex items-center gap-1">
                        <AlertTriangle className="h-3 w-3" />
                        {lowStockProducts.length} SP sắp hết hàng (≤5)
                      </span>
                    ) : (
                      <span className="text-emerald-400 flex items-center gap-1">
                        <CheckCircle2 className="h-3 w-3" />
                        Tồn kho ổn định
                      </span>
                    )}
                  </p>
                </div>

                <div className="rounded-xl border border-slate-800 bg-slate-900/70 p-4">
                  <div className="flex items-center justify-between text-xs text-slate-400">
                    <span className="font-mono uppercase">Khách hàng</span>
                    <Users className="h-4 w-4 text-sky-400" />
                  </div>
                  <p className="mt-2 font-mono text-2xl font-bold text-white">
                    {stats?.totalCustomers ?? 0}
                  </p>
                  <p className="mt-1 text-[11px] text-slate-400">
                    {categories.length} danh mục · {brands.length} thương hiệu
                  </p>
                </div>
              </div>

              {/* Dual Panels: Recent Orders + Inventory Alerts */}
              <div className="grid grid-cols-1 gap-5 xl:grid-cols-3">
                <div className="xl:col-span-2 rounded-xl border border-slate-800 bg-slate-900/70 overflow-hidden">
                  <div className="flex items-center justify-between border-b border-slate-800 px-4 py-3">
                    <h2 className="font-mono text-xs font-bold uppercase tracking-wider text-slate-300">
                      Đơn hàng gần nhất
                    </h2>
                    <button
                      onClick={() => setSection('orders')}
                      className="text-xs text-indigo-400 hover:underline cursor-pointer"
                    >
                      Xem tất cả →
                    </button>
                  </div>
                  <div className="overflow-x-auto">
                    <table className="w-full text-left text-xs">
                      <thead className="border-b border-slate-800 bg-slate-950/50 font-mono text-[11px] uppercase text-slate-500">
                        <tr>
                          <th className="px-4 py-2.5">Mã đơn</th>
                          <th className="px-4 py-2.5">Người nhận</th>
                          <th className="px-4 py-2.5">Tổng tiền</th>
                          <th className="px-4 py-2.5">Trạng thái</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-slate-800/80">
                        {orders.slice(0, 6).map((o) => (
                          <tr
                            key={o.id}
                            className="hover:bg-slate-800/40 transition-colors"
                          >
                            <td className="px-4 py-2.5 font-mono font-semibold text-indigo-300">
                              {o.orderCode}
                            </td>
                            <td className="px-4 py-2.5">
                              <p className="font-medium text-slate-200">
                                {o.shippingName}
                              </p>
                              <p className="text-[11px] text-slate-500">
                                {o.shippingPhone}
                              </p>
                            </td>
                            <td className="px-4 py-2.5 font-mono font-semibold text-emerald-400">
                              {formatCurrency(o.totalAmount)}
                            </td>
                            <td className="px-4 py-2.5">
                              <span
                                className={`rounded-md px-2 py-0.5 text-[11px] font-semibold ${ORDER_STATUS_META[o.status].color}`}
                              >
                                {ORDER_STATUS_META[o.status].label}
                              </span>
                            </td>
                          </tr>
                        ))}
                        {orders.length === 0 && (
                          <tr>
                            <td
                              colSpan={4}
                              className="px-4 py-6 text-center text-slate-500"
                            >
                              Chưa có đơn hàng nào
                            </td>
                          </tr>
                        )}
                      </tbody>
                    </table>
                  </div>
                </div>

                {/* Right Panel: Quick Status & Coupons */}
                <div className="rounded-xl border border-slate-800 bg-slate-900/70 p-4 space-y-4">
                  <h2 className="font-mono text-xs font-bold uppercase tracking-wider text-slate-300">
                    Trạng thái kho & Ưu đãi
                  </h2>

                  <div className="space-y-2">
                    <p className="text-[11px] font-semibold text-slate-400">
                      Mã giảm giá đang chạy ({coupons.filter((c) => c.isActive).length})
                    </p>
                    {coupons.slice(0, 4).map((c) => (
                      <div
                        key={c.id}
                        className="flex items-center justify-between rounded-lg border border-slate-800 bg-slate-950/60 px-3 py-2 text-xs"
                      >
                        <span className="font-mono font-bold text-indigo-400">
                          {c.code}
                        </span>
                        <span className="text-slate-400 font-mono">
                          {c.usedCount}/{c.usageLimit ?? '∞'} lượt
                        </span>
                      </div>
                    ))}
                  </div>

                  <div className="border-t border-slate-800 pt-3 space-y-2">
                    <p className="text-[11px] font-semibold text-slate-400">
                      Top bán chạy
                    </p>
                    {[...products]
                      .sort((a, b) => b.soldCount - a.soldCount)
                      .slice(0, 4)
                      .map((p) => (
                        <div
                          key={p.id}
                          className="flex items-center justify-between text-xs"
                        >
                          <span className="truncate pr-2 text-slate-300">
                            {p.name}
                          </span>
                          <span className="shrink-0 font-mono text-emerald-400">
                            {p.soldCount} đã bán
                          </span>
                        </div>
                      ))}
                  </div>
                </div>
              </div>
            </>
          )}

          {/* ORDERS SECTION */}
          {section === 'orders' && (
            <div className="space-y-4">
              <div className="relative max-w-sm">
                <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-500" />
                <input
                  value={searchText}
                  onChange={(e) => setSearchText(e.target.value)}
                  placeholder="Tìm mã đơn, tên hoặc SĐT..."
                  className="h-9 w-full rounded-lg border border-slate-800 bg-slate-900 pl-9 pr-3 text-xs text-slate-100 placeholder:text-slate-500 focus:border-indigo-500 focus:outline-none"
                />
              </div>

              <div className="overflow-x-auto rounded-xl border border-slate-800 bg-slate-900/70">
                <table className="w-full text-left text-xs">
                  <thead className="border-b border-slate-800 bg-slate-950/60 font-mono text-[11px] uppercase text-slate-500">
                    <tr>
                      <th className="px-4 py-3">Mã đơn</th>
                      <th className="px-4 py-3">Khách hàng</th>
                      <th className="px-4 py-3">Mặt hàng</th>
                      <th className="px-4 py-3">Tổng tiền</th>
                      <th className="px-4 py-3">Thanh toán</th>
                      <th className="px-4 py-3">Trạng thái</th>
                      <th className="px-4 py-3">Ngày đặt</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-800/80">
                    {filteredOrders.map((o) => (
                      <tr key={o.id} className="hover:bg-slate-800/40">
                        <td className="px-4 py-3 font-mono font-bold text-indigo-300">
                          {o.orderCode}
                        </td>
                        <td className="px-4 py-3">
                          <p className="font-semibold text-slate-200">
                            {o.shippingName}
                          </p>
                          <p className="text-[11px] text-slate-500">
                            {o.shippingPhone}
                          </p>
                        </td>
                        <td className="px-4 py-3 font-mono text-slate-400">
                          {o.orderDetails?.length || 0} SP
                        </td>
                        <td className="px-4 py-3 font-mono font-semibold text-emerald-400">
                          {formatCurrency(o.totalAmount)}
                        </td>
                        <td className="px-4 py-3">
                          <span
                            className={`rounded-md px-2 py-0.5 text-[11px] font-semibold ${PAYMENT_STATUS_META[o.paymentStatus].color}`}
                          >
                            {PAYMENT_STATUS_META[o.paymentStatus].label}
                          </span>
                        </td>
                        <td className="px-4 py-3">
                          <select
                            value={o.status}
                            onChange={(e) =>
                              updateOrderStatusMutation.mutate({
                                id: o.id,
                                status: e.target.value as OrderStatus,
                              })
                            }
                            className="rounded-lg border border-slate-700 bg-slate-950 px-2 py-1 text-xs font-semibold text-slate-200 focus:border-indigo-500 focus:outline-none"
                          >
                            <option value="pending">Chờ xác nhận</option>
                            <option value="confirmed">Đã xác nhận</option>
                            <option value="shipping">Đang giao</option>
                            <option value="delivered">Đã giao</option>
                            <option value="cancelled">Đã hủy</option>
                          </select>
                        </td>
                        <td className="px-4 py-3 font-mono text-slate-500">
                          <div>{formatDate(o.createdAt)}</div>
                          {o.deliveryProofUrl && (
                            <a
                              href={o.deliveryProofUrl}
                              target="_blank"
                              rel="noreferrer"
                              className="mt-1 inline-flex items-center gap-1 text-[11px] font-sans font-semibold text-emerald-400 hover:underline"
                            >
                              <Camera className="h-3 w-3" />
                              Ảnh Shipper
                            </a>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}

          {/* COMPLAINTS SECTION */}
          {section === 'complaints' && (
            <div className="space-y-4">
              {complaints.length === 0 ? (
                <div className="rounded-xl border border-slate-800 bg-slate-900/70 p-10 text-center text-xs text-slate-500">
                  Chưa có khiếu nại nào từ khách hàng.
                </div>
              ) : (
                complaints.map((c) => (
                  <div
                    key={c.id}
                    className="rounded-xl border border-slate-800 bg-slate-900/70 p-4 space-y-2.5"
                  >
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div>
                        <p className="text-sm font-bold text-white">
                          {c.subject}
                        </p>
                        <p className="text-[11px] text-slate-400">
                          Khách: <strong>{c.user?.displayName || 'User'}</strong>{' '}
                          ({c.user?.email}) · {formatDate(c.createdAt)}
                          {c.order && (
                            <span className="ml-2 font-mono text-indigo-400">
                              Đơn {c.order.orderCode}
                            </span>
                          )}
                        </p>
                      </div>
                      <div className="flex items-center gap-2">
                        <span
                          className={`rounded-md px-2 py-0.5 text-[11px] font-semibold ${COMPLAINT_STATUS_META[c.status].color}`}
                        >
                          {COMPLAINT_STATUS_META[c.status].label}
                        </span>
                        <Button
                          size="sm"
                          className="h-7 text-xs"
                          onClick={() => {
                            setReplyTarget(c);
                            setReplyText(c.staffReply || '');
                            setReplyStatus(
                              c.status === 'open' ? 'resolved' : c.status,
                            );
                          }}
                        >
                          {c.staffReply ? 'Cập nhật phản hồi' : 'Trả lời'}
                        </Button>
                      </div>
                    </div>

                    <p className="text-xs text-slate-300 whitespace-pre-wrap">
                      {c.content}
                    </p>

                    {c.evidenceUrls?.length > 0 && (
                      <div className="flex gap-2">
                        {c.evidenceUrls.map((url, idx) => (
                          <a
                            key={idx}
                            href={url}
                            target="_blank"
                            rel="noreferrer"
                            className="h-14 w-14 overflow-hidden rounded-lg border border-slate-700"
                          >
                            <img
                              src={url}
                              alt="Evidence"
                              className="h-full w-full object-cover"
                            />
                          </a>
                        ))}
                      </div>
                    )}

                    {c.staffReply && (
                      <div className="rounded-lg border border-emerald-800/60 bg-emerald-950/30 p-3 text-xs text-emerald-200">
                        <p className="font-semibold text-emerald-400">
                          Phản hồi ({c.handledBy?.displayName || 'Staff'}):
                        </p>
                        <p className="mt-1 whitespace-pre-wrap">{c.staffReply}</p>
                      </div>
                    )}
                  </div>
                ))
              )}
            </div>
          )}

          {/* SHOPS C2C SECTION */}
          {section === 'shops' && (
            <div className="overflow-x-auto rounded-xl border border-slate-800 bg-slate-900/70">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-slate-800 bg-slate-950/60 font-mono text-[11px] uppercase text-slate-500">
                  <tr>
                    <th className="px-4 py-3">Gian hàng</th>
                    <th className="px-4 py-3">Chủ shop</th>
                    <th className="px-4 py-3">Giấy tờ</th>
                    <th className="px-4 py-3">Điểm phạt</th>
                    <th className="px-4 py-3">Ví khả dụng</th>
                    <th className="px-4 py-3">Trạng thái / Duyệt</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-800/80">
                  {shops.map((s) => (
                    <tr key={s.id} className="hover:bg-slate-800/40">
                      <td className="px-4 py-3 font-semibold text-white">
                        {s.name}
                      </td>
                      <td className="px-4 py-3 text-slate-400">
                        {s.owner?.displayName} ({s.owner?.email})
                      </td>
                      <td className="px-4 py-3">
                        {s.businessLicenseUrl ? (
                          <a
                            href={s.businessLicenseUrl}
                            target="_blank"
                            rel="noreferrer"
                            className="text-indigo-400 hover:underline"
                          >
                            Xem giấy tờ
                          </a>
                        ) : (
                          <span className="text-slate-500">-</span>
                        )}
                      </td>
                      <td className="px-4 py-3 font-mono text-amber-400">
                        {s.penaltyPoints}/10
                      </td>
                      <td className="px-4 py-3 font-mono text-emerald-400">
                        {formatCurrency(s.availableBalance)}
                      </td>
                      <td className="px-4 py-3 flex items-center gap-2">
                        <select
                          value={s.status}
                          onChange={(e) =>
                            reviewShopMutation.mutate({
                              id: s.id,
                              status: e.target.value as ShopStatus,
                            })
                          }
                          className="rounded-lg border border-slate-700 bg-slate-950 px-2 py-1 text-xs font-semibold text-slate-200"
                        >
                          <option value="pending">Chờ duyệt</option>
                          <option value="approved">Đã duyệt</option>
                          <option value="suspended">Đình chỉ</option>
                        </select>
                        <Button
                          size="sm"
                          variant="outline"
                          className="h-7 px-2 text-[11px] border-rose-800 text-rose-400 hover:bg-rose-950"
                          onClick={() =>
                            reviewShopMutation.mutate({
                              id: s.id,
                              status: s.status,
                              addPenaltyPoints: 2,
                            })
                          }
                        >
                          +2 phạt
                        </Button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {/* CAMPAIGNS SECTION */}
          {section === 'campaigns' && (
            <div className="space-y-4">
              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  if (campName.trim()) createCampaignMutation.mutate();
                }}
                className="grid grid-cols-1 gap-3 rounded-xl border border-slate-800 bg-slate-900/70 p-4 sm:grid-cols-4"
              >
                <Input
                  placeholder="Tên sự kiện (VD: Siêu Sale 12.12)"
                  value={campName}
                  onChange={(e) => setCampName(e.target.value)}
                  className="bg-slate-950 border-slate-800 text-slate-100 sm:col-span-2"
                  required
                />
                <Input
                  type="number"
                  placeholder="Giảm tối thiểu (%)"
                  value={campDiscount}
                  onChange={(e) => setCampDiscount(e.target.value)}
                  className="bg-slate-950 border-slate-800 text-slate-100"
                />
                <div className="flex gap-2">
                  <Input
                    type="number"
                    placeholder="Max slot"
                    value={campSlots}
                    onChange={(e) => setCampSlots(e.target.value)}
                    className="bg-slate-950 border-slate-800 text-slate-100"
                  />
                  <Button
                    type="submit"
                    isLoading={createCampaignMutation.isPending}
                  >
                    Tạo
                  </Button>
                </div>
              </form>

              <div className="space-y-4">
                {campaigns.map((c) => (
                  <div
                    key={c.id}
                    className="rounded-xl border border-slate-800 bg-slate-900/70 p-4 space-y-3"
                  >
                    <div className="flex items-center justify-between">
                      <div>
                        <p className="font-bold text-sm text-white">{c.name}</p>
                        <p className="text-[11px] text-slate-400">
                          Giảm tối thiểu {c.minDiscountPercent}% · Tối đa{' '}
                          {c.maxSlots} slot ·{' '}
                          {c.campaignProducts?.length || 0} SP đăng ký
                        </p>
                      </div>
                    </div>
                    {c.campaignProducts && c.campaignProducts.length > 0 && (
                      <div className="divide-y divide-slate-800 text-xs">
                        {c.campaignProducts.map((cp) => (
                          <div
                            key={cp.id}
                            className="flex flex-wrap items-center justify-between gap-2 py-2"
                          >
                            <div>
                              <span className="font-semibold text-slate-200">
                                {cp.product?.name}
                              </span>{' '}
                              <span className="text-slate-400">
                                ({cp.shop?.name || 'Sàn'}) · Giá sự kiện:{' '}
                                <strong className="text-emerald-400">
                                  {formatCurrency(cp.campaignPrice)}
                                </strong>
                              </span>
                            </div>
                            <div className="flex items-center gap-2">
                              <span className="font-mono text-[11px] text-amber-300">
                                {cp.status}
                              </span>
                              {cp.status === 'pending' && (
                                <>
                                  <Button
                                    size="sm"
                                    className="h-7 px-2 text-[11px]"
                                    onClick={() =>
                                      reviewCampaignRegMutation.mutate({
                                        id: cp.id,
                                        status: 'approved',
                                      })
                                    }
                                  >
                                    Duyệt
                                  </Button>
                                  <Button
                                    size="sm"
                                    variant="destructive"
                                    className="h-7 px-2 text-[11px]"
                                    onClick={() =>
                                      reviewCampaignRegMutation.mutate({
                                        id: cp.id,
                                        status: 'rejected',
                                      })
                                    }
                                  >
                                    Từ chối
                                  </Button>
                                </>
                              )}
                            </div>
                          </div>
                        ))}
                      </div>
                    )}
                  </div>
                ))}
              </div>
            </div>
          )}

          {/* PRODUCTS SECTION */}
          {section === 'products' && (
            <div className="space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div className="relative max-w-sm flex-1">
                  <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-500" />
                  <input
                    value={searchText}
                    onChange={(e) => setSearchText(e.target.value)}
                    placeholder="Tìm tên sản phẩm hoặc SKU..."
                    className="h-9 w-full rounded-lg border border-slate-800 bg-slate-900 pl-9 pr-3 text-xs text-slate-100 placeholder:text-slate-500 focus:border-indigo-500 focus:outline-none"
                  />
                </div>
                <div className="flex items-center gap-2">
                  <Button
                    size="sm"
                    variant="outline"
                    onClick={() => setTrashResource('products')}
                  >
                    <Trash2 className="mr-1.5 h-4 w-4" />
                    Thùng rác
                  </Button>
                  <Button size="sm" onClick={() => setProductModalOpen(true)}>
                    <Plus className="mr-1.5 h-4 w-4" />
                    Thêm sản phẩm
                  </Button>
                </div>
              </div>

              <div className="overflow-x-auto rounded-xl border border-slate-800 bg-slate-900/70">
                <table className="w-full text-left text-xs">
                  <thead className="border-b border-slate-800 bg-slate-950/60 font-mono text-[11px] uppercase text-slate-500">
                    <tr>
                      <th className="px-4 py-3">Sản phẩm</th>
                      <th className="px-4 py-3">SKU</th>
                      <th className="px-4 py-3">Danh mục / Brand</th>
                      <th className="px-4 py-3">Giá bán</th>
                      <th className="px-4 py-3">Tồn kho</th>
                      <th className="px-4 py-3">Đã bán</th>
                      <th className="px-4 py-3 text-right">Xóa</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-800/80">
                    {filteredProducts.map((p) => (
                      <tr key={p.id} className="hover:bg-slate-800/40">
                        <td className="px-4 py-3 font-semibold text-slate-100">
                          {p.name}
                        </td>
                        <td className="px-4 py-3 font-mono text-slate-400">
                          {p.sku}
                        </td>
                        <td className="px-4 py-3 text-slate-400">
                          {p.category?.name || '-'} · {p.brand?.name || '-'}
                        </td>
                        <td className="px-4 py-3 font-mono font-semibold text-emerald-400">
                          {formatCurrency(p.salePrice ?? p.price)}
                        </td>
                        <td className="px-4 py-3 font-mono">
                          <span
                            className={
                              p.stock <= 5
                                ? 'text-rose-400 font-bold'
                                : 'text-slate-200'
                            }
                          >
                            {p.stock}
                          </span>
                        </td>
                        <td className="px-4 py-3 font-mono text-slate-400">
                          {p.soldCount}
                        </td>
                        <td className="px-4 py-3 text-right space-x-2">
                          {p.approvalStatus === 'pending' && (
                            <Button
                              size="sm"
                              className="h-7 px-2 text-[11px]"
                              onClick={() =>
                                approveProductMutation.mutate({
                                  id: p.id,
                                  status: 'approved',
                                })
                              }
                            >
                              Duyệt SP
                            </Button>
                          )}
                          <button
                            onClick={() => deleteProductMutation.mutate(p.id)}
                            className="text-slate-500 hover:text-rose-400 cursor-pointer"
                          >
                            <Trash2 className="h-4 w-4 inline" />
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}

          {/* CATALOG SECTION */}
          {section === 'catalog' && (
            <div className="grid grid-cols-1 gap-5 md:grid-cols-2">
              <div className="rounded-xl border border-slate-800 bg-slate-900/70 p-4">
                <h2 className="mb-3 flex items-center gap-2 font-mono text-xs font-bold uppercase text-slate-300">
                  <Layers className="h-4 w-4 text-indigo-400" />
                  Danh mục ({categories.length})
                  <button
                    type="button"
                    onClick={() => setTrashResource('categories')}
                    className="ml-auto flex cursor-pointer items-center gap-1 rounded-md border border-slate-700 px-2 py-1 text-[11px] normal-case text-slate-400 hover:border-rose-500 hover:text-rose-400"
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                    Thùng rác
                  </button>
                </h2>
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    if (catName.trim()) createCategoryMutation.mutate();
                  }}
                  className="mb-4 flex gap-2"
                >
                  <Input
                    placeholder="Tên danh mục mới..."
                    value={catName}
                    onChange={(e) => setCatName(e.target.value)}
                    className="bg-slate-950 border-slate-800 text-slate-100"
                  />
                  <select
                    value={catParentId}
                    onChange={(e) => setCatParentId(e.target.value)}
                    className="h-9 rounded-lg border border-slate-800 bg-slate-950 px-2 text-xs text-slate-100 focus:border-indigo-500 focus:outline-none max-w-[40%]"
                    title="Danh mục cha"
                  >
                    <option value="">— Danh mục gốc —</option>
                    {categoryTree.map(({ cat, depth }) => (
                      <option key={cat.id} value={cat.id}>
                        {'\u00a0\u00a0'.repeat(depth)}
                        {depth > 0 ? '└ ' : ''}
                        {cat.name}
                      </option>
                    ))}
                  </select>
                  <Button
                    type="submit"
                    size="sm"
                    isLoading={createCategoryMutation.isPending}
                  >
                    Thêm
                  </Button>
                </form>
                <div className="divide-y divide-slate-800/80 text-xs">
                  {categoryTree.map(({ cat: c, depth }) => (
                    <div
                      key={c.id}
                      className="flex items-center justify-between gap-2 py-2.5"
                      style={{ paddingLeft: depth * 16 }}
                    >
                      <span className="min-w-0 truncate">
                        {depth > 0 && (
                          <span className="mr-1 text-slate-600">└</span>
                        )}
                        <strong className="text-slate-200">{c.name}</strong>{' '}
                        <span className="font-mono text-slate-500">
                          ({c.slug})
                        </span>
                      </span>
                      <select
                        value={c.parentId ?? ''}
                        onChange={(e) =>
                          updateCategoryParentMutation.mutate({
                            id: c.id,
                            parentId: e.target.value || null,
                          })
                        }
                        className="h-9 rounded-lg border border-slate-800 bg-slate-950 px-2 text-xs text-slate-100 focus:border-indigo-500 focus:outline-none ml-auto h-7 max-w-[45%] shrink-0 text-[11px]"
                        title="Đổi danh mục cha"
                      >
                        <option value="">— Gốc —</option>
                        {categoryTree
                          .filter(({ cat }) => !categoryDescendants(c.id).has(cat.id))
                          .map(({ cat, depth: d }) => (
                            <option key={cat.id} value={cat.id}>
                              {'\u00a0\u00a0'.repeat(d)}
                              {cat.name}
                            </option>
                          ))}
                      </select>
                      <button
                        onClick={() => setSpecCategory(c)}
                        className="flex shrink-0 cursor-pointer items-center gap-1 rounded-md border border-slate-700 px-1.5 py-0.5 text-[11px] text-slate-400 hover:border-indigo-500 hover:text-indigo-300"
                        title="Mẫu thông số kỹ thuật"
                      >
                        <ListChecks className="h-3.5 w-3.5" />
                        {c.specFields?.length ?? 0}
                      </button>
                      <button
                        onClick={() => deleteCategoryMutation.mutate(c.id)}
                        className="text-slate-500 hover:text-rose-400 cursor-pointer"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                  ))}
                </div>
              </div>

              <div className="rounded-xl border border-slate-800 bg-slate-900/70 p-4">
                <h2 className="mb-3 flex items-center gap-2 font-mono text-xs font-bold uppercase text-slate-300">
                  <Award className="h-4 w-4 text-indigo-400" />
                  Thương hiệu ({brands.length})
                  <button
                    type="button"
                    onClick={() => setTrashResource('brands')}
                    className="ml-auto flex cursor-pointer items-center gap-1 rounded-md border border-slate-700 px-2 py-1 text-[11px] normal-case text-slate-400 hover:border-rose-500 hover:text-rose-400"
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                    Thùng rác
                  </button>
                </h2>
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    if (brandName.trim()) createBrandMutation.mutate();
                  }}
                  className="mb-4 flex gap-2"
                >
                  <Input
                    placeholder="Tên thương hiệu mới..."
                    value={brandName}
                    onChange={(e) => setBrandName(e.target.value)}
                    className="bg-slate-950 border-slate-800 text-slate-100"
                  />
                  <Button
                    type="submit"
                    size="sm"
                    isLoading={createBrandMutation.isPending}
                  >
                    Thêm
                  </Button>
                </form>
                <div className="divide-y divide-slate-800/80 text-xs">
                  {brands.map((b) => (
                    <div
                      key={b.id}
                      className="flex items-center justify-between py-2.5"
                    >
                      <span>
                        <strong className="text-slate-200">{b.name}</strong>{' '}
                        <span className="font-mono text-slate-500">
                          ({b.slug})
                        </span>
                      </span>
                      <button
                        onClick={() => deleteBrandMutation.mutate(b.id)}
                        className="text-slate-500 hover:text-rose-400 cursor-pointer"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                  ))}
                </div>
              </div>
            </div>
          )}

          {/* COUPONS SECTION */}
          {section === 'coupons' && (
            <div className="space-y-4">
              <div className="flex justify-end">
                <Button
                  size="sm"
                  variant="outline"
                  onClick={() => setTrashResource('coupons')}
                >
                  <Trash2 className="mr-1.5 h-4 w-4" />
                  Thùng rác
                </Button>
              </div>
              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  if (cCode.trim() && cValue) createCouponMutation.mutate();
                }}
                className="grid grid-cols-1 gap-3 rounded-xl border border-slate-800 bg-slate-900/70 p-4 sm:grid-cols-6"
              >
                <Input
                  placeholder="Mã (VD: SALE10)"
                  value={cCode}
                  onChange={(e) => setCCode(e.target.value.toUpperCase())}
                  className="bg-slate-950 border-slate-800 text-slate-100 font-mono"
                  required
                />
                <select
                  value={cType}
                  onChange={(e) => setCType(e.target.value as DiscountType)}
                  className="h-10 rounded-xl border border-slate-800 bg-slate-950 px-3 text-xs text-slate-200"
                >
                  <option value="percent">Phần trăm (%)</option>
                  <option value="fixed">Số tiền (VND)</option>
                </select>
                <Input
                  type="number"
                  placeholder="Giá trị giảm"
                  value={cValue}
                  onChange={(e) => setCValue(e.target.value)}
                  className="bg-slate-950 border-slate-800 text-slate-100"
                  required
                />
                <Input
                  type="number"
                  placeholder="Đơn tối thiểu"
                  value={cMinOrder}
                  onChange={(e) => setCMinOrder(e.target.value)}
                  className="bg-slate-950 border-slate-800 text-slate-100"
                />
                <Input
                  placeholder="Mô tả"
                  value={cDesc}
                  onChange={(e) => setCDesc(e.target.value)}
                  className="bg-slate-950 border-slate-800 text-slate-100"
                />
                <Button type="submit" isLoading={createCouponMutation.isPending}>
                  Tạo mã
                </Button>
              </form>

              <div className="overflow-x-auto rounded-xl border border-slate-800 bg-slate-900/70">
                <table className="w-full text-left text-xs">
                  <thead className="border-b border-slate-800 bg-slate-950/60 font-mono text-[11px] uppercase text-slate-500">
                    <tr>
                      <th className="px-4 py-3">Mã</th>
                      <th className="px-4 py-3">Mức giảm</th>
                      <th className="px-4 py-3">Đơn tối thiểu</th>
                      <th className="px-4 py-3">Đã dùng</th>
                      <th className="px-4 py-3 text-right">Xóa</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-800/80">
                    {coupons.map((c) => (
                      <tr key={c.id} className="hover:bg-slate-800/40">
                        <td className="px-4 py-3 font-mono font-bold text-indigo-400">
                          {c.code}
                        </td>
                        <td className="px-4 py-3 font-mono text-emerald-400">
                          {c.discountType === 'percent'
                            ? `${Number(c.discountValue)}%`
                            : formatCurrency(c.discountValue)}
                        </td>
                        <td className="px-4 py-3 font-mono text-slate-300">
                          {formatCurrency(c.minOrderAmount)}
                        </td>
                        <td className="px-4 py-3 font-mono text-slate-400">
                          {c.usedCount} / {c.usageLimit ?? '∞'}
                        </td>
                        <td className="px-4 py-3 text-right">
                          <button
                            onClick={() => deleteCouponMutation.mutate(c.id)}
                            className="text-slate-500 hover:text-rose-400 cursor-pointer"
                          >
                            <Trash2 className="h-4 w-4 inline" />
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}

          {/* CUSTOMERS SECTION */}
          {section === 'customers' && (
            <div className="overflow-x-auto rounded-xl border border-slate-800 bg-slate-900/70">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-slate-800 bg-slate-950/60 font-mono text-[11px] uppercase text-slate-500">
                  <tr>
                    <th className="px-4 py-3">Họ tên</th>
                    <th className="px-4 py-3">Email</th>
                    <th className="px-4 py-3">Điện thoại</th>
                    <th className="px-4 py-3">Địa chỉ</th>
                    <th className="px-4 py-3">Điểm thưởng</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-800/80">
                  {customers.map((c) => (
                    <tr key={c.id} className="hover:bg-slate-800/40">
                      <td className="px-4 py-3 font-semibold text-slate-100">
                        {c.fullName}
                      </td>
                      <td className="px-4 py-3 text-slate-400">
                        {c.email || '-'}
                      </td>
                      <td className="px-4 py-3 font-mono text-slate-300">
                        {c.phone || '-'}
                      </td>
                      <td className="px-4 py-3 text-slate-400">
                        {c.address || '-'}
                      </td>
                      <td className="px-4 py-3 font-mono font-bold text-amber-400">
                        {c.loyaltyPoints}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {/* USERS & ROLES SECTION */}
          {section === 'users' && (
            <div className="overflow-x-auto rounded-xl border border-slate-800 bg-slate-900/70">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-slate-800 bg-slate-950/60 font-mono text-[11px] uppercase text-slate-500">
                  <tr>
                    <th className="px-4 py-3">Tên hiển thị</th>
                    <th className="px-4 py-3">Username</th>
                    <th className="px-4 py-3">Email</th>
                    <th className="px-4 py-3">Vai trò (Role)</th>
                    <th className="px-4 py-3">Ngày tạo</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-800/80">
                  {users.map((u) => (
                    <tr key={u.id} className="hover:bg-slate-800/40">
                      <td className="px-4 py-3 font-semibold text-slate-100">
                        {u.displayName}
                      </td>
                      <td className="px-4 py-3 font-mono text-slate-400">
                        @{u.username}
                      </td>
                      <td className="px-4 py-3 text-slate-400">{u.email}</td>
                      <td className="px-4 py-3">
                        <select
                          value={u.role}
                          disabled={u.id === user?.id || user?.role !== 'admin'}
                          onChange={(e) =>
                            updateUserRoleMutation.mutate({
                              id: u.id,
                              role: e.target.value as UserRole,
                            })
                          }
                          className="rounded-lg border border-slate-700 bg-slate-950 px-2 py-1 font-mono text-xs text-indigo-300 disabled:opacity-50"
                        >
                          <option value="admin">admin</option>
                          <option value="staff">staff</option>
                          <option value="shipper">shipper</option>
                          <option value="seller">seller</option>
                          <option value="customer">customer</option>
                        </select>
                      </td>
                      <td className="px-4 py-3 font-mono text-slate-500">
                        {formatDate(u.createdAt)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </main>
      </div>

      {/* Reply Complaint Modal */}
      <Modal
        isOpen={!!replyTarget}
        onClose={() => setReplyTarget(null)}
        title={`Trả lời khiếu nại: ${replyTarget?.subject ?? ''}`}
        maxWidth="md"
      >
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (!replyText.trim()) return;
            replyComplaintMutation.mutate();
          }}
          className="space-y-4 text-slate-900 dark:text-slate-100"
        >
          <div>
            <label className="text-xs font-semibold">Trạng thái xử lý</label>
            <select
              value={replyStatus}
              onChange={(e) =>
                setReplyStatus(e.target.value as ComplaintStatus)
              }
              className="mt-1 h-10 w-full rounded-xl border border-slate-200 bg-white px-3 text-sm dark:border-slate-800 dark:bg-slate-900"
            >
              <option value="in_progress">Đang xử lý</option>
              <option value="resolved">Đã giải quyết</option>
              <option value="rejected">Từ chối</option>
            </select>
          </div>
          <div>
            <label className="text-xs font-semibold">
              Nội dung phản hồi cho khách *
            </label>
            <Textarea
              value={replyText}
              onChange={(e) => setReplyText(e.target.value)}
              rows={4}
              placeholder="Nhập phương án hỗ trợ / đền bù / giải đáp cho khách hàng..."
              className="mt-1"
              required
            />
          </div>
          <div className="flex justify-end gap-2">
            <Button
              type="button"
              variant="ghost"
              onClick={() => setReplyTarget(null)}
            >
              Hủy
            </Button>
            <Button
              type="submit"
              isLoading={replyComplaintMutation.isPending}
              disabled={!replyText.trim()}
            >
              Gửi phản hồi
            </Button>
          </div>
        </form>
      </Modal>

      {/* Create Product Modal */}
      <Modal
        isOpen={productModalOpen}
        onClose={() => setProductModalOpen(false)}
        title="Thêm sản phẩm mới"
        maxWidth="lg"
      >
        <form
          onSubmit={(e) => {
            e.preventDefault();
            createProductMutation.mutate();
          }}
          className="space-y-3.5 text-slate-900 dark:text-slate-100"
        >
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div>
              <label className="text-xs font-semibold">Tên sản phẩm *</label>
              <Input
                value={pName}
                onChange={(e) => setPName(e.target.value)}
                required
                className="mt-1"
              />
            </div>
            <div>
              <label className="text-xs font-semibold">
                Mã SKU (để trống sẽ tự tạo)
              </label>
              <div className="mt-1 flex gap-1.5">
                <Input
                  value={pSku}
                  onChange={(e) => setPSku(e.target.value.toUpperCase())}
                  placeholder="Tự động tạo nếu để trống"
                  className="font-mono"
                />
                <Button
                  type="button"
                  size="sm"
                  variant="outline"
                  onClick={() => {
                    const prefix =
                      pName
                        .normalize('NFD')
                        .replace(/[\u0300-\u036f]/g, '')
                        .replace(/[^a-zA-Z0-9]/g, '')
                        .slice(0, 3)
                        .toUpperCase() || 'PRD';
                    const rand = Math.random()
                      .toString(36)
                      .substring(2, 7)
                      .toUpperCase();
                    setPSku(`${prefix}-${rand}`);
                  }}
                  className="shrink-0 h-10 px-2.5 text-xs"
                >
                  Tạo mã
                </Button>
              </div>
            </div>
            <div>
              <label className="text-xs font-semibold">Giá gốc (VND) *</label>
              <Input
                type="number"
                value={pPrice}
                onChange={(e) => setPPrice(e.target.value)}
                required
                className="mt-1"
              />
            </div>
            <div>
              <label className="text-xs font-semibold">Giá khuyến mãi</label>
              <Input
                type="number"
                value={pSalePrice}
                onChange={(e) => setPSalePrice(e.target.value)}
                className="mt-1"
              />
            </div>
            <div>
              <label className="text-xs font-semibold">Danh mục</label>
              <select
                value={pCatId}
                onChange={(e) => {
                  setPCatId(e.target.value);
                  setPSpecs({});
                }}
                className="mt-1 h-10 w-full rounded-xl border border-slate-200 bg-white px-3 text-sm dark:border-slate-800 dark:bg-slate-900"
              >
                <option value="">-- Chọn danh mục --</option>
                {categoryTree.map(({ cat, depth }) => (
                  <option key={cat.id} value={cat.id}>
                    {'\u00a0\u00a0'.repeat(depth)}
                    {depth > 0 ? '└ ' : ''}
                    {cat.name}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="text-xs font-semibold">Thương hiệu</label>
              <select
                value={pBrandId}
                onChange={(e) => setPBrandId(e.target.value)}
                className="mt-1 h-10 w-full rounded-xl border border-slate-200 bg-white px-3 text-sm dark:border-slate-800 dark:bg-slate-900"
              >
                <option value="">-- Chọn thương hiệu --</option>
                {brands.map((b) => (
                  <option key={b.id} value={b.id}>
                    {b.name}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="text-xs font-semibold">Tồn kho</label>
              <Input
                type="number"
                value={pStock}
                onChange={(e) => setPStock(e.target.value)}
                className="mt-1"
              />
            </div>
            <div className="sm:col-span-2">
              <ImageUpload
                label="Ảnh đại diện sản phẩm"
                value={pThumb}
                onChange={setPThumb}
                placeholder="Bấm để chọn ảnh sản phẩm từ máy tính"
              />
            </div>
          </div>

          <SpecInputs
            categoryId={pCatId}
            fields={pSpecFields}
            value={pSpecs}
            onChange={setPSpecs}
          />

          <div>
            <label className="text-xs font-semibold">Mô tả</label>
            <Textarea
              value={pDesc}
              onChange={(e) => setPDesc(e.target.value)}
              rows={3}
              className="mt-1"
            />
          </div>

          <label className="flex items-center gap-2 text-xs font-semibold cursor-pointer">
            <input
              type="checkbox"
              checked={pFeatured}
              onChange={(e) => setPFeatured(e.target.checked)}
            />
            Đánh dấu sản phẩm nổi bật
          </label>

          <div className="flex justify-end gap-2 pt-2 border-t border-slate-100 dark:border-slate-800">
            <Button
              type="button"
              variant="ghost"
              onClick={() => setProductModalOpen(false)}
            >
              Hủy
            </Button>
            <Button type="submit" isLoading={createProductMutation.isPending}>
              Lưu sản phẩm
            </Button>
          </div>
        </form>
      </Modal>

      <SpecTemplateEditor
        category={specCategory}
        onClose={() => setSpecCategory(null)}
      />

      <TrashModal
        resource={trashResource}
        onClose={() => setTrashResource(null)}
        canForceDelete={user?.role === 'admin'}
      />
    </div>
  );
}
