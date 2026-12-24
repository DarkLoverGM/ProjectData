'use client';

import * as React from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Search,
  ShoppingCart,
  ShoppingBag,
  User as UserIcon,
  Package,
  ShieldCheck,
  LogOut,
  Settings,
  Truck,
  MessageSquareWarning,
  MessageCircle,
  Store,
  PlusCircle,
  Ticket,
} from 'lucide-react';
import { api } from '@/lib/api';
import { getSocket } from '@/lib/socket';
import { useAuthStore } from '@/store/useAuthStore';
import { useCartStore } from '@/store/useCartStore';
import { Avatar } from '@/components/ui/avatar';
import { DropdownMenu, DropdownItem } from '@/components/ui/dropdown';

export const StoreHeader: React.FC = () => {
  const router = useRouter();
  const queryClient = useQueryClient();
  const user = useAuthStore((s) => s.user);
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated);
  const logout = useAuthStore((s) => s.logout);
  const cartItems = useCartStore((s) => s.items);
  const totalCartQty = cartItems.reduce((sum, i) => sum + i.quantity, 0);

  const [searchQuery, setSearchQuery] = React.useState('');

  const { data: unreadData } = useQuery<{ unreadCount: number }>({
    queryKey: ['chat', 'unread'],
    queryFn: async () => (await api.get('/chat/unread-count')).data,
    enabled: isAuthenticated,
    staleTime: 15_000,
  });

  React.useEffect(() => {
    if (!isAuthenticated) return;
    const socket = getSocket();
    const onChatMsg = () => {
      queryClient.invalidateQueries({ queryKey: ['chat', 'unread'] });
      queryClient.invalidateQueries({ queryKey: ['chat', 'conversations'] });
    };
    socket.on('chat:message', onChatMsg);
    return () => {
      socket.off('chat:message', onChatMsg);
    };
  }, [isAuthenticated, queryClient]);

  const unreadChatCount = unreadData?.unreadCount ?? 0;

  const handleSearch = (e: React.FormEvent) => {
    e.preventDefault();
    if (searchQuery.trim()) {
      router.push(`/products?q=${encodeURIComponent(searchQuery.trim())}`);
    } else {
      router.push('/products');
    }
  };

  const isAdminOrStaff = user?.role === 'admin' || user?.role === 'staff';
  const isShipper = user?.role === 'shipper' || user?.role === 'admin';

  return (
    <header className="sticky top-0 z-40 w-full border-b border-stone-200/80 bg-[#FAF9F7]/90 backdrop-blur-md dark:border-stone-800/80 dark:bg-[#111010]/90">
      <div className="mx-auto flex h-16 max-w-7xl items-center justify-between gap-4 px-4 sm:px-6 lg:px-8">
        {/* Brand */}
        <div className="flex items-center gap-6">
          <Link href="/" className="flex items-center gap-2.5 group">
            <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-gradient-to-tr from-rose-600 via-rose-500 to-orange-500 text-white shadow-md shadow-rose-500/25 transition-transform group-hover:scale-105">
              <ShoppingBag className="h-5 w-5" />
            </div>
            <div className="leading-tight">
              <span className="text-xl font-extrabold tracking-tight text-stone-900 dark:text-stone-100">
                Shop<span className="text-rose-600">Nova</span>
              </span>
              <span className="hidden sm:block text-[10px] font-semibold uppercase tracking-wider text-[#006855] dark:text-emerald-400">
                C2C Escrow 100%
              </span>
            </div>
          </Link>

          <nav className="hidden lg:flex items-center gap-5 text-sm font-medium text-stone-600 dark:text-stone-300">
            <Link href="/" className="hover:text-rose-600 transition-colors">
              Khám phá
            </Link>
            <Link
              href="/products"
              className="hover:text-rose-600 transition-colors"
            >
              Sản phẩm
            </Link>
            {isAuthenticated && (
              <>
                <Link
                  href="/orders"
                  className="hover:text-rose-600 transition-colors"
                >
                  Đơn hàng
                </Link>
                <Link
                  href="/complaints"
                  className="hover:text-rose-600 transition-colors"
                >
                  Khiếu nại
                </Link>
              </>
            )}
            {isShipper && (
              <Link
                href="/shipper"
                className="flex items-center gap-1 text-[#006855] dark:text-emerald-400 font-semibold hover:opacity-80"
              >
                <Truck className="h-4 w-4" />
                Shipper
              </Link>
            )}
            {isAdminOrStaff && (
              <Link
                href="/admin"
                className="flex items-center gap-1 text-stone-900 dark:text-amber-400 font-semibold hover:text-rose-600"
              >
                <ShieldCheck className="h-4 w-4" />
                NOC
              </Link>
            )}
          </nav>
        </div>

        {/* Search */}
        <form
          onSubmit={handleSearch}
          className="relative hidden flex-1 max-w-md md:block"
        >
          <Search className="absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-stone-400" />
          <input
            type="text"
            placeholder="Tìm sản phẩm, gian hàng, thương hiệu..."
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            className="h-10 w-full rounded-full border border-stone-200 bg-white pl-10 pr-4 text-sm text-stone-900 shadow-xs transition-all placeholder:text-stone-400 focus:border-rose-500 focus:ring-2 focus:ring-rose-500/15 focus:outline-none dark:border-stone-800 dark:bg-stone-900 dark:text-stone-100"
          />
        </form>

        {/* Actions */}
        <div className="flex items-center gap-1.5 sm:gap-2.5">
          {isAuthenticated && (
            <Link
              href="/seller"
              className="hidden sm:inline-flex items-center gap-1.5 rounded-full bg-rose-600 px-3.5 py-2 text-xs font-bold text-white shadow-sm shadow-rose-600/20 hover:bg-rose-700 transition-all active:scale-[0.98]"
            >
              <PlusCircle className="h-3.5 w-3.5" />
              Đăng bán
            </Link>
          )}

          {isAuthenticated && (
            <Link
              href="/messages"
              className="relative flex h-10 w-10 items-center justify-center rounded-xl text-stone-700 hover:bg-stone-200/60 dark:text-stone-200 dark:hover:bg-stone-800 transition-colors"
              title="Tin nhắn 1-1"
            >
              <MessageCircle className="h-5 w-5" />
              {unreadChatCount > 0 && (
                <span className="absolute -right-0.5 -top-0.5 flex h-5 min-w-5 items-center justify-center rounded-full bg-[#006855] px-1 text-[10px] font-bold text-white shadow-sm ring-2 ring-[#FAF9F7] dark:ring-[#111010]">
                  {unreadChatCount > 99 ? '99+' : unreadChatCount}
                </span>
              )}
            </Link>
          )}

          <Link
            href="/cart"
            className="relative flex h-10 w-10 items-center justify-center rounded-xl text-stone-700 hover:bg-stone-200/60 dark:text-stone-200 dark:hover:bg-stone-800 transition-colors"
            title="Giỏ hàng"
          >
            <ShoppingCart className="h-5 w-5" />
            {totalCartQty > 0 && (
              <span className="absolute -right-0.5 -top-0.5 flex h-5 min-w-5 items-center justify-center rounded-full bg-rose-600 px-1 text-[10px] font-bold text-white shadow-sm ring-2 ring-[#FAF9F7] dark:ring-[#111010]">
                {totalCartQty > 99 ? '99+' : totalCartQty}
              </span>
            )}
          </Link>

          {isAuthenticated && user ? (
            <DropdownMenu
              align="right"
              trigger={
                <div className="flex items-center gap-2 rounded-xl p-1 hover:bg-stone-200/60 dark:hover:bg-stone-800 transition-colors">
                  <Avatar
                    src={user.avatarUrl}
                    name={user.displayName || user.username}
                    size="sm"
                  />
                  <div className="hidden text-left lg:block">
                    <p className="text-xs font-semibold text-stone-800 dark:text-stone-100 leading-tight">
                      {user.displayName}
                    </p>
                    <p className="text-[10px] uppercase tracking-wide text-rose-600 dark:text-rose-400 font-bold">
                      {user.role}
                    </p>
                  </div>
                </div>
              }
            >
              <div className="border-b border-stone-100 px-3 py-2 dark:border-stone-800">
                <p className="font-semibold text-sm text-stone-900 dark:text-stone-100">
                  {user.displayName}
                </p>
                <p className="text-xs text-stone-500">{user.email}</p>
              </div>
              <div className="py-1">
                <DropdownItem
                  icon={<Store />}
                  onClick={() => router.push('/seller')}
                >
                  Kênh Người bán C2C
                </DropdownItem>
                <DropdownItem
                  icon={<MessageCircle />}
                  onClick={() => router.push('/messages')}
                >
                  Tin nhắn mua bán
                </DropdownItem>
                <DropdownItem
                  icon={<UserIcon />}
                  onClick={() => router.push('/account')}
                >
                  Hồ sơ & Địa chỉ
                </DropdownItem>
                <DropdownItem
                  icon={<Package />}
                  onClick={() => router.push('/orders')}
                >
                  Đơn hàng của tôi
                </DropdownItem>
                <DropdownItem
                  icon={<Ticket />}
                  onClick={() => router.push('/vouchers')}
                >
                  Kho voucher
                </DropdownItem>
                <DropdownItem
                  icon={<MessageSquareWarning />}
                  onClick={() => router.push('/complaints')}
                >
                  Khiếu nại & Hỗ trợ
                </DropdownItem>
                {isShipper && (
                  <DropdownItem
                    icon={<Truck />}
                    onClick={() => router.push('/shipper')}
                  >
                    Cổng giao hàng Shipper
                  </DropdownItem>
                )}
                {isAdminOrStaff && (
                  <DropdownItem
                    icon={<ShieldCheck />}
                    onClick={() => router.push('/admin')}
                  >
                    Trung tâm NOC Admin
                  </DropdownItem>
                )}
                <DropdownItem
                  icon={<Settings />}
                  onClick={() => router.push('/settings')}
                >
                  Đổi mật khẩu & Bảo mật
                </DropdownItem>
              </div>
              <div className="border-t border-stone-100 pt-1 dark:border-stone-800">
                <DropdownItem
                  destructive
                  icon={<LogOut />}
                  onClick={() => {
                    logout();
                    router.push('/login');
                  }}
                >
                  Đăng xuất
                </DropdownItem>
              </div>
            </DropdownMenu>
          ) : (
            <div className="flex items-center gap-2">
              <Link
                href="/login"
                className="rounded-xl px-3.5 py-2 text-sm font-semibold text-stone-700 hover:bg-stone-200/60 dark:text-stone-200 dark:hover:bg-stone-800 transition-colors"
              >
                Đăng nhập
              </Link>
              <Link
                href="/register"
                className="rounded-xl bg-rose-600 px-3.5 py-2 text-sm font-semibold text-white shadow-sm hover:bg-rose-700 transition-colors"
              >
                Đăng ký
              </Link>
            </div>
          )}
        </div>
      </div>
    </header>
  );
};
