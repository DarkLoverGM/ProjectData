'use client';

import * as React from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useMutation } from '@tanstack/react-query';
import { Sparkles, ArrowRight, Lock, User as UserIcon } from 'lucide-react';
import { api } from '@/lib/api';
import { AuthResponse } from '@/lib/types';
import { useAuthStore } from '@/store/useAuthStore';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { toast } from 'sonner';

export default function LoginPage() {
  const router = useRouter();
  const setAuth = useAuthStore((s) => s.setAuth);
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated);

  const [identifier, setIdentifier] = React.useState('');
  const [password, setPassword] = React.useState('');
  const [errorMsg, setErrorMsg] = React.useState('');

  React.useEffect(() => {
    if (isAuthenticated) {
      router.push('/');
    }
  }, [isAuthenticated, router]);

  const loginMutation = useMutation({
    mutationFn: async () => {
      setErrorMsg('');
      const res = await api.post<AuthResponse>('/auth/login', {
        identifier: identifier.trim(),
        password,
      });
      return res.data;
    },
    onSuccess: (data) => {
      setAuth(data);
      toast.success(`Chào mừng trở lại, ${data.user.displayName}!`);
      router.push('/');
    },
    onError: (err: any) => {
      const msg = err.response?.data?.message || 'Sai thông tin đăng nhập';
      setErrorMsg(Array.isArray(msg) ? msg[0] : msg);
    },
  });

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!identifier.trim() || !password) {
      setErrorMsg('Vui lòng điền đầy đủ tài khoản và mật khẩu');
      return;
    }
    loginMutation.mutate();
  };

  return (
    <div className="flex min-h-screen items-center justify-center bg-gradient-to-br from-slate-50 via-indigo-50/30 to-purple-50/30 p-4 dark:from-slate-950 dark:via-slate-900 dark:to-slate-950">
      <div className="w-full max-w-md overflow-hidden rounded-3xl border border-slate-200/80 bg-white/90 p-8 shadow-xl backdrop-blur-xl dark:border-slate-800 dark:bg-slate-900/90">
        {/* Brand */}
        <div className="text-center">
          <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-gradient-to-tr from-indigo-600 to-purple-600 text-white shadow-lg shadow-indigo-500/30">
            <Sparkles className="h-6 w-6" />
          </div>
          <h1 className="mt-4 text-2xl font-bold tracking-tight text-slate-900 dark:text-slate-100">
            Chào mừng trở lại
          </h1>
          <p className="mt-1 text-xs text-slate-500">
            Đăng nhập để mua sắm và theo dõi đơn hàng tại ShopNova
          </p>
        </div>

        {/* Error message */}
        {errorMsg && (
          <div className="mt-4 rounded-xl bg-rose-50 p-3 text-xs font-medium text-rose-600 dark:bg-rose-950/50 dark:text-rose-400">
            {errorMsg}
          </div>
        )}

        {/* Login Form */}
        <form onSubmit={handleSubmit} className="mt-6 space-y-4">
          <div>
            <label className="text-xs font-semibold text-slate-700 dark:text-slate-300">
              Email hoặc Username
            </label>
            <div className="relative mt-1">
              <UserIcon className="absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
              <Input
                type="text"
                placeholder="nguyen@example.com hoặc username"
                value={identifier}
                onChange={(e) => setIdentifier(e.target.value)}
                className="pl-10"
                required
              />
            </div>
          </div>

          <div>
            <div className="flex items-center justify-between">
              <label className="text-xs font-semibold text-slate-700 dark:text-slate-300">
                Mật khẩu
              </label>
            </div>
            <div className="relative mt-1">
              <Lock className="absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
              <Input
                type="password"
                placeholder="••••••••"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                className="pl-10"
                required
              />
            </div>
          </div>

          <Button
            type="submit"
            className="w-full mt-2"
            isLoading={loginMutation.isPending}
          >
            <span>Đăng nhập</span>
            <ArrowRight className="ml-1.5 h-4 w-4" />
          </Button>
        </form>

        {/* Quick demo accounts */}
        <div className="mt-5 rounded-2xl border border-slate-200/80 bg-slate-50/80 p-3.5 text-xs dark:border-slate-800 dark:bg-slate-800/50">
          <p className="font-semibold text-slate-700 dark:text-slate-300 mb-2">
            Tài khoản demo (nhấn để điền nhanh):
          </p>
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              onClick={() => {
                setIdentifier('admin@shopnova.vn');
                setPassword('password123');
              }}
              className="rounded-lg bg-indigo-100 px-2.5 py-1.5 font-semibold text-indigo-700 hover:bg-indigo-200 dark:bg-indigo-950 dark:text-indigo-300 cursor-pointer"
            >
              Admin (admin@shopnova.vn)
            </button>
            <button
              type="button"
              onClick={() => {
                setIdentifier('seller@shopnova.vn');
                setPassword('password123');
              }}
              className="rounded-lg bg-violet-100 px-2.5 py-1.5 font-semibold text-violet-700 hover:bg-violet-200 dark:bg-violet-950 dark:text-violet-300 cursor-pointer"
            >
              Seller (Shop)
            </button>
            <button
              type="button"
              onClick={() => {
                setIdentifier('shipper@shopnova.vn');
                setPassword('password123');
              }}
              className="rounded-lg bg-emerald-100 px-2.5 py-1.5 font-semibold text-emerald-700 hover:bg-emerald-200 dark:bg-emerald-950 dark:text-emerald-300 cursor-pointer"
            >
              Shipper
            </button>
            <button
              type="button"
              onClick={() => {
                setIdentifier('khachhang@shopnova.vn');
                setPassword('password123');
              }}
              className="rounded-lg bg-slate-200 px-2.5 py-1.5 font-semibold text-slate-700 hover:bg-slate-300 dark:bg-slate-700 dark:text-slate-200 cursor-pointer"
            >
              Khách hàng
            </button>
          </div>
        </div>

        {/* Switch to Register */}
        <div className="mt-6 text-center text-xs text-slate-500">
          Chưa có tài khoản?{' '}
          <Link
            href="/register"
            className="font-semibold text-indigo-600 hover:underline dark:text-indigo-400"
          >
            Đăng ký ngay
          </Link>
        </div>
      </div>
    </div>
  );
}
