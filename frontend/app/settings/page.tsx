'use client';

import * as React from 'react';
import { useRouter } from 'next/navigation';
import { useMutation } from '@tanstack/react-query';
import { Settings, Lock, ShieldAlert, LogOut } from 'lucide-react';
import { api } from '@/lib/api';
import { useAuthStore } from '@/store/useAuthStore';
import { StoreLayout } from '@/components/layout/StoreLayout';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { toast } from 'sonner';

export default function SettingsPage() {
  const router = useRouter();
  const logout = useAuthStore((s) => s.logout);
  const currentUser = useAuthStore((s) => s.user);

  const [currentPassword, setCurrentPassword] = React.useState('');
  const [newPassword, setNewPassword] = React.useState('');
  const [confirmPassword, setConfirmPassword] = React.useState('');

  const changePasswordMutation = useMutation({
    mutationFn: async () => {
      if (newPassword !== confirmPassword) {
        throw new Error('Mật khẩu xác nhận không khớp');
      }
      if (newPassword.length < 6) {
        throw new Error('Mật khẩu mới phải có ít nhất 6 ký tự');
      }
      await api.patch('/auth/password', { currentPassword, newPassword });
    },
    onSuccess: () => {
      toast.success('Đã đổi mật khẩu thành công! Vui lòng đăng nhập lại.');
      logout();
      router.push('/login');
    },
    onError: (err: any) => {
      toast.error(
        err.response?.data?.message || err.message || 'Không thể đổi mật khẩu',
      );
    },
  });

  const logoutAllMutation = useMutation({
    mutationFn: async () => {
      await api.post('/auth/logout-all');
    },
    onSuccess: () => {
      toast.success('Đã đăng xuất khỏi mọi thiết bị!');
      logout();
      router.push('/login');
    },
  });

  return (
    <StoreLayout>
      <div className="mx-auto max-w-2xl space-y-6">
        <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900">
          <div className="flex items-center gap-2.5">
            <Settings className="h-5 w-5 text-indigo-600" />
            <h1 className="text-lg font-bold text-slate-900 dark:text-slate-100">
              Cài đặt bảo mật
            </h1>
          </div>
          <p className="mt-1 text-xs text-slate-400">
            Tài khoản @{currentUser?.username}
          </p>
        </div>

        <div className="rounded-2xl border border-slate-200/80 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
          <div className="mb-4 flex items-center gap-2">
            <Lock className="h-4 w-4 text-indigo-600" />
            <h2 className="text-sm font-semibold">Đổi mật khẩu</h2>
          </div>

          <form
            onSubmit={(e) => {
              e.preventDefault();
              changePasswordMutation.mutate();
            }}
            className="max-w-md space-y-3.5"
          >
            <div>
              <label className="text-xs font-semibold text-slate-700 dark:text-slate-300">
                Mật khẩu hiện tại
              </label>
              <Input
                type="password"
                value={currentPassword}
                onChange={(e) => setCurrentPassword(e.target.value)}
                className="mt-1"
                required
              />
            </div>
            <div>
              <label className="text-xs font-semibold text-slate-700 dark:text-slate-300">
                Mật khẩu mới
              </label>
              <Input
                type="password"
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                className="mt-1"
                required
              />
            </div>
            <div>
              <label className="text-xs font-semibold text-slate-700 dark:text-slate-300">
                Xác nhận mật khẩu mới
              </label>
              <Input
                type="password"
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                className="mt-1"
                required
              />
            </div>
            <Button
              type="submit"
              size="sm"
              isLoading={changePasswordMutation.isPending}
            >
              Cập nhật mật khẩu
            </Button>
          </form>
        </div>

        <div className="rounded-2xl border border-slate-200/80 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
          <div className="mb-2 flex items-center gap-2 text-rose-600">
            <ShieldAlert className="h-4 w-4" />
            <h2 className="text-sm font-semibold">Thu hồi phiên đăng nhập</h2>
          </div>
          <p className="mb-4 text-xs text-slate-500">
            Đăng xuất khỏi tất cả các trình duyệt và thiết bị đang đăng nhập.
          </p>
          <Button
            variant="destructive"
            size="sm"
            onClick={() => logoutAllMutation.mutate()}
            isLoading={logoutAllMutation.isPending}
          >
            <LogOut className="mr-1.5 h-3.5 w-3.5" />
            Đăng xuất mọi thiết bị
          </Button>
        </div>
      </div>
    </StoreLayout>
  );
}
