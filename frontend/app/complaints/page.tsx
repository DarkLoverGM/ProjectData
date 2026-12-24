'use client';

import * as React from 'react';
import Link from 'next/link';
import { useSearchParams } from 'next/navigation';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  MessageSquareWarning,
  Send,
  CheckCircle2,
  Image as ImageIcon,
} from 'lucide-react';
import { api } from '@/lib/api';
import { Complaint, Order, PaginatedResponse } from '@/lib/types';
import { COMPLAINT_STATUS_META, formatDate } from '@/lib/utils';
import { useAuthStore } from '@/store/useAuthStore';
import { StoreLayout } from '@/components/layout/StoreLayout';
import { Button } from '@/components/ui/button';
import { ImageUpload } from '@/components/ui/image-upload';
import { Input } from '@/components/ui/input';
import { Textarea } from '@/components/ui/textarea';
import { toast } from 'sonner';

function ComplaintsContent() {
  const searchParams = useSearchParams();
  const queryClient = useQueryClient();
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated);

  const [orderId, setOrderId] = React.useState(
    searchParams.get('orderId') || '',
  );
  const [subject, setSubject] = React.useState('');
  const [content, setContent] = React.useState('');
  const [evidenceUrl, setEvidenceUrl] = React.useState('');

  const { data: myOrdersData } = useQuery<PaginatedResponse<Order>>({
    queryKey: ['orders', 'me', 'for-complaint'],
    queryFn: async () => (await api.get('/orders/me?limit=50')).data,
    enabled: isAuthenticated,
  });

  const { data: complaintsData, isLoading } = useQuery<
    PaginatedResponse<Complaint>
  >({
    queryKey: ['complaints', 'me'],
    queryFn: async () => (await api.get('/complaints/me?limit=50')).data,
    enabled: isAuthenticated,
  });

  const createMutation = useMutation({
    mutationFn: async () =>
      (
        await api.post('/complaints', {
          orderId: orderId || undefined,
          subject: subject.trim(),
          content: content.trim(),
          evidenceUrls: evidenceUrl.trim() ? [evidenceUrl.trim()] : undefined,
        })
      ).data,
    onSuccess: () => {
      setSubject('');
      setContent('');
      setEvidenceUrl('');
      queryClient.invalidateQueries({ queryKey: ['complaints', 'me'] });
      toast.success('Đã gửi khiếu nại! Nhân viên sẽ phản hồi sớm nhất.');
    },
    onError: (e: any) =>
      toast.error(e.response?.data?.message || 'Không thể gửi khiếu nại'),
  });

  if (!isAuthenticated) {
    return (
      <div className="mx-auto max-w-md rounded-2xl border bg-white p-10 text-center dark:border-slate-800 dark:bg-slate-900">
        <p className="text-sm font-semibold">
          Vui lòng đăng nhập để gửi và theo dõi khiếu nại
        </p>
        <Link href="/login" className="mt-4 inline-block">
          <Button size="sm">Đăng nhập</Button>
        </Link>
      </div>
    );
  }

  const complaints = complaintsData?.items ?? [];
  const orders = myOrdersData?.items ?? [];

  return (
    <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
      {/* Left: New Complaint Form */}
      <form
        onSubmit={(e) => {
          e.preventDefault();
          if (!subject.trim() || !content.trim()) return;
          createMutation.mutate();
        }}
        className="space-y-4 rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900 h-fit"
      >
        <div className="flex items-center gap-2">
          <MessageSquareWarning className="h-5 w-5 text-rose-500" />
          <h1 className="text-base font-bold text-slate-900 dark:text-slate-100">
            Gửi khiếu nại / Hỗ trợ
          </h1>
        </div>

        <div>
          <label className="text-xs font-semibold text-slate-600 dark:text-slate-300">
            Đơn hàng liên quan (tùy chọn)
          </label>
          <select
            value={orderId}
            onChange={(e) => setOrderId(e.target.value)}
            className="mt-1 h-10 w-full rounded-xl border border-slate-200 bg-white px-3 text-sm dark:border-slate-800 dark:bg-slate-900"
          >
            <option value="">-- Không gắn đơn hàng --</option>
            {orders.map((o) => (
              <option key={o.id} value={o.id}>
                {o.orderCode} ({formatDate(o.createdAt)})
              </option>
            ))}
          </select>
        </div>

        <div>
          <label className="text-xs font-semibold text-slate-600 dark:text-slate-300">
            Tiêu đề khiếu nại *
          </label>
          <Input
            placeholder="VD: Sản phẩm bị trầy xước khi nhận hàng"
            value={subject}
            onChange={(e) => setSubject(e.target.value)}
            className="mt-1"
            required
          />
        </div>

        <div>
          <label className="text-xs font-semibold text-slate-600 dark:text-slate-300">
            Nội dung chi tiết *
          </label>
          <Textarea
            placeholder="Mô tả rõ vấn đề bạn gặp phải để nhân viên hỗ trợ nhanh nhất..."
            value={content}
            onChange={(e) => setContent(e.target.value)}
            rows={4}
            className="mt-1"
            required
          />
        </div>

        <ImageUpload
          label="Ảnh bằng chứng (tùy chọn)"
          value={evidenceUrl}
          onChange={setEvidenceUrl}
          placeholder="Bấm để chọn ảnh bằng chứng từ máy"
        />

        <Button
          type="submit"
          className="w-full"
          isLoading={createMutation.isPending}
        >
          <Send className="mr-1.5 h-4 w-4" />
          Gửi khiếu nại
        </Button>
      </form>

      {/* Right: Complaint History */}
      <div className="space-y-4 lg:col-span-2">
        <h2 className="text-lg font-bold text-slate-900 dark:text-slate-100">
          Lịch sử khiếu nại của tôi ({complaints.length})
        </h2>

        {isLoading ? (
          <div className="space-y-3">
            {[1, 2].map((i) => (
              <div
                key={i}
                className="h-32 rounded-2xl bg-slate-200 dark:bg-slate-800 animate-pulse"
              />
            ))}
          </div>
        ) : complaints.length === 0 ? (
          <div className="rounded-2xl border border-slate-200 bg-white p-10 text-center text-sm text-slate-400 dark:border-slate-800 dark:bg-slate-900">
            Bạn chưa gửi khiếu nại nào.
          </div>
        ) : (
          complaints.map((c) => (
            <div
              key={c.id}
              className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900"
            >
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h3 className="font-bold text-sm text-slate-900 dark:text-slate-100">
                  {c.subject}
                </h3>
                <span
                  className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${COMPLAINT_STATUS_META[c.status].color}`}
                >
                  {COMPLAINT_STATUS_META[c.status].label}
                </span>
              </div>

              <p className="mt-1 text-xs text-slate-400">
                Gửi ngày {formatDate(c.createdAt)}
                {c.order && (
                  <span className="ml-2 font-mono text-indigo-600">
                    · Đơn {c.order.orderCode}
                  </span>
                )}
              </p>

              <p className="mt-2.5 text-sm text-slate-700 dark:text-slate-300 whitespace-pre-wrap">
                {c.content}
              </p>

              {c.evidenceUrls?.length > 0 && (
                <div className="mt-3 flex gap-2">
                  {c.evidenceUrls.map((url, idx) => (
                    <a
                      key={idx}
                      href={url}
                      target="_blank"
                      rel="noreferrer"
                      className="h-16 w-16 overflow-hidden rounded-lg border"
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
                <div className="mt-4 rounded-xl border border-emerald-200 bg-emerald-50/60 p-3.5 dark:border-emerald-900 dark:bg-emerald-950/30">
                  <p className="flex items-center gap-1.5 text-xs font-bold text-emerald-700 dark:text-emerald-300">
                    <CheckCircle2 className="h-4 w-4" />
                    Phản hồi từ {c.handledBy?.displayName || 'Nhân viên hỗ trợ'}
                    {c.repliedAt && (
                      <span className="font-normal text-emerald-600/70">
                        · {formatDate(c.repliedAt)}
                      </span>
                    )}
                  </p>
                  <p className="mt-1.5 text-sm text-slate-800 dark:text-slate-200 whitespace-pre-wrap">
                    {c.staffReply}
                  </p>
                </div>
              )}
            </div>
          ))
        )}
      </div>
    </div>
  );
}

export default function ComplaintsPage() {
  return (
    <StoreLayout>
      <React.Suspense
        fallback={
          <div className="py-10 text-center text-sm text-slate-400">
            Đang tải trang khiếu nại...
          </div>
        }
      >
        <ComplaintsContent />
      </React.Suspense>
    </StoreLayout>
  );
}
