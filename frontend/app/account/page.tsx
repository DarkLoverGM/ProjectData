'use client';

import * as React from 'react';
import Link from 'next/link';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { User as UserIcon, Award, MapPin } from 'lucide-react';
import { api } from '@/lib/api';
import { Customer, CustomerGender } from '@/lib/types';
import { useAuthStore } from '@/store/useAuthStore';
import { StoreLayout } from '@/components/layout/StoreLayout';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { toast } from 'sonner';

export default function AccountPage() {
  const queryClient = useQueryClient();
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated);
  const user = useAuthStore((s) => s.user);

  const { data: customer, isLoading } = useQuery<Customer>({
    queryKey: ['customer', 'me'],
    queryFn: async () => (await api.get('/customers/me')).data,
    enabled: isAuthenticated,
  });

  const [fullName, setFullName] = React.useState('');
  const [phone, setPhone] = React.useState('');
  const [address, setAddress] = React.useState('');
  const [city, setCity] = React.useState('');
  const [district, setDistrict] = React.useState('');
  const [ward, setWard] = React.useState('');
  const [gender, setGender] = React.useState<CustomerGender | ''>('');

  React.useEffect(() => {
    if (customer) {
      setFullName(customer.fullName || '');
      setPhone(customer.phone || '');
      setAddress(customer.address || '');
      setCity(customer.city || '');
      setDistrict(customer.district || '');
      setWard(customer.ward || '');
      setGender(customer.gender || '');
    }
  }, [customer]);

  const updateMutation = useMutation({
    mutationFn: async () => {
      return (
        await api.patch('/customers/me', {
          fullName: fullName.trim() || undefined,
          phone: phone.trim() || undefined,
          address: address.trim() || undefined,
          city: city.trim() || undefined,
          district: district.trim() || undefined,
          ward: ward.trim() || undefined,
          gender: gender || undefined,
        })
      ).data;
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['customer', 'me'] });
      toast.success('Đã cập nhật hồ sơ khách hàng!');
    },
    onError: () => toast.error('Không thể cập nhật thông tin'),
  });

  if (!isAuthenticated) {
    return (
      <StoreLayout>
        <div className="mx-auto max-w-md rounded-2xl border bg-white p-10 text-center dark:border-slate-800 dark:bg-slate-900">
          <p className="text-sm font-semibold">Vui lòng đăng nhập để xem hồ sơ</p>
          <Link href="/login" className="mt-4 inline-block">
            <Button size="sm">Đăng nhập</Button>
          </Link>
        </div>
      </StoreLayout>
    );
  }

  return (
    <StoreLayout>
      <div className="mx-auto max-w-2xl space-y-6">
        <div className="flex items-center justify-between rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900">
          <div className="flex items-center gap-3">
            <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-indigo-50 text-indigo-600 dark:bg-indigo-950/60">
              <UserIcon className="h-6 w-6" />
            </div>
            <div>
              <h1 className="text-lg font-bold text-slate-900 dark:text-slate-100">
                {user?.displayName}
              </h1>
              <p className="text-xs text-slate-400">
                {user?.email} · Vai trò: {user?.role}
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2 rounded-xl bg-amber-50 px-3.5 py-2 text-amber-700 dark:bg-amber-950/40 dark:text-amber-300">
            <Award className="h-5 w-5" />
            <div>
              <p className="text-[10px] uppercase font-semibold">Điểm thưởng</p>
              <p className="text-sm font-bold">{customer?.loyaltyPoints ?? 0} điểm</p>
            </div>
          </div>
        </div>

        <form
          onSubmit={(e) => {
            e.preventDefault();
            updateMutation.mutate();
          }}
          className="space-y-4 rounded-2xl border border-slate-200/80 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900"
        >
          <div className="flex items-center gap-2 border-b border-slate-100 pb-3 dark:border-slate-800">
            <MapPin className="h-4 w-4 text-indigo-600" />
            <h2 className="text-sm font-bold text-slate-900 dark:text-slate-100">
              Thông tin khách hàng & Địa chỉ giao hàng mặc định
            </h2>
          </div>

          {isLoading ? (
            <p className="text-xs text-slate-400 py-4">Đang tải...</p>
          ) : (
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <div>
                <label className="text-xs font-semibold text-slate-600 dark:text-slate-300">
                  Họ và tên
                </label>
                <Input
                  value={fullName}
                  onChange={(e) => setFullName(e.target.value)}
                  className="mt-1"
                />
              </div>

              <div>
                <label className="text-xs font-semibold text-slate-600 dark:text-slate-300">
                  Số điện thoại
                </label>
                <Input
                  value={phone}
                  onChange={(e) => setPhone(e.target.value)}
                  className="mt-1"
                />
              </div>

              <div className="sm:col-span-2">
                <label className="text-xs font-semibold text-slate-600 dark:text-slate-300">
                  Địa chỉ (Số nhà, tên đường)
                </label>
                <Input
                  value={address}
                  onChange={(e) => setAddress(e.target.value)}
                  className="mt-1"
                />
              </div>

              <div>
                <label className="text-xs font-semibold text-slate-600 dark:text-slate-300">
                  Phường / Xã
                </label>
                <Input
                  value={ward}
                  onChange={(e) => setWard(e.target.value)}
                  className="mt-1"
                />
              </div>

              <div>
                <label className="text-xs font-semibold text-slate-600 dark:text-slate-300">
                  Quận / Huyện
                </label>
                <Input
                  value={district}
                  onChange={(e) => setDistrict(e.target.value)}
                  className="mt-1"
                />
              </div>

              <div>
                <label className="text-xs font-semibold text-slate-600 dark:text-slate-300">
                  Tỉnh / Thành phố
                </label>
                <Input
                  value={city}
                  onChange={(e) => setCity(e.target.value)}
                  className="mt-1"
                />
              </div>

              <div>
                <label className="text-xs font-semibold text-slate-600 dark:text-slate-300">
                  Giới tính
                </label>
                <select
                  value={gender}
                  onChange={(e) => setGender(e.target.value as CustomerGender | '')}
                  className="mt-1 h-10 w-full rounded-xl border border-slate-200 bg-white px-3 text-sm dark:border-slate-800 dark:bg-slate-900"
                >
                  <option value="">Chọn giới tính</option>
                  <option value="male">Nam</option>
                  <option value="female">Nữ</option>
                  <option value="other">Khác</option>
                </select>
              </div>
            </div>
          )}

          <div className="pt-2">
            <Button type="submit" isLoading={updateMutation.isPending}>
              Lưu thông tin
            </Button>
          </div>
        </form>
      </div>
    </StoreLayout>
  );
}
