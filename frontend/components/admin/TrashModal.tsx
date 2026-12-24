"use client";

import * as React from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { RotateCcw, Trash2 } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/lib/api";
import { Modal } from "@/components/ui/modal";

export type TrashResource = "products" | "categories" | "brands" | "coupons";

const LABELS: Record<TrashResource, string> = {
  products: "sản phẩm",
  categories: "danh mục",
  brands: "thương hiệu",
  coupons: "mã giảm giá",
};

interface TrashItem {
  id: string;
  name?: string;
  code?: string;
  sku?: string;
  deletedAt: string;
}

interface TrashModalProps {
  resource: TrashResource | null;
  onClose: () => void;
  /** Chỉ admin mới được xóa vĩnh viễn */
  canForceDelete: boolean;
}

export function TrashModal({
  resource,
  onClose,
  canForceDelete,
}: TrashModalProps) {
  const queryClient = useQueryClient();
  const label = resource ? LABELS[resource] : "";

  const { data: items = [], isLoading } = useQuery<TrashItem[]>({
    queryKey: ["admin", "trash", resource],
    queryFn: async () => (await api.get(`/${resource}/trash`)).data,
    enabled: !!resource,
  });

  const refresh = () => {
    queryClient.invalidateQueries({ queryKey: ["admin", "trash", resource] });
    queryClient.invalidateQueries({ queryKey: ["admin", resource] });
    queryClient.invalidateQueries({ queryKey: ["admin", "stats"] });
  };

  const onError = (e: any) =>
    toast.error(e.response?.data?.message || "Thao tác thất bại");

  const restoreMutation = useMutation({
    mutationFn: async (id: string) => api.patch(`/${resource}/${id}/restore`),
    onSuccess: () => {
      refresh();
      toast.success(`Đã khôi phục ${label}`);
    },
    onError,
  });

  const forceDeleteMutation = useMutation({
    mutationFn: async (id: string) =>
      api.delete(`/${resource}/${id}/permanent`),
    onSuccess: () => {
      refresh();
      toast.success(`Đã xóa vĩnh viễn ${label}`);
    },
    onError,
  });

  return (
    <Modal
      isOpen={!!resource}
      onClose={onClose}
      title={`Thùng rác ${label}`}
      description="Khôi phục hoặc xóa vĩnh viễn các mục đã xóa"
      maxWidth="xl"
    >
      <div className="max-h-[60vh] space-y-2 overflow-y-auto">
        {isLoading && <p className="text-sm text-slate-500">Đang tải...</p>}
        {!isLoading && items.length === 0 && (
          <p className="py-6 text-center text-sm text-slate-500">
            Thùng rác trống
          </p>
        )}
        {items.map((item) => (
          <div
            key={item.id}
            className="flex items-center justify-between gap-3 rounded-lg border border-slate-200 px-3 py-2 dark:border-slate-800"
          >
            <div className="min-w-0">
              <p className="truncate text-sm font-semibold">
                {item.name ?? item.code}
                {item.sku && (
                  <span className="ml-2 font-mono text-xs text-slate-500">
                    {item.sku}
                  </span>
                )}
              </p>
              <p className="text-xs text-slate-500">
                Xóa lúc {new Date(item.deletedAt).toLocaleString("vi-VN")}
              </p>
            </div>
            <div className="flex shrink-0 gap-2">
              <button
                onClick={() => restoreMutation.mutate(item.id)}
                disabled={restoreMutation.isPending}
                className="flex cursor-pointer items-center gap-1 rounded-md bg-emerald-600/10 px-2 py-1 text-xs font-semibold text-emerald-600 hover:bg-emerald-600/20 disabled:opacity-50"
              >
                <RotateCcw className="h-3.5 w-3.5" />
                Khôi phục
              </button>
              {canForceDelete && (
                <button
                  onClick={() => {
                    if (
                      confirm(
                        `Xóa vĩnh viễn "${item.name ?? item.code}"? Không thể hoàn tác.`,
                      )
                    )
                      forceDeleteMutation.mutate(item.id);
                  }}
                  disabled={forceDeleteMutation.isPending}
                  className="flex cursor-pointer items-center gap-1 rounded-md bg-rose-600/10 px-2 py-1 text-xs font-semibold text-rose-600 hover:bg-rose-600/20 disabled:opacity-50"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                  Xóa vĩnh viễn
                </button>
              )}
            </div>
          </div>
        ))}
      </div>
    </Modal>
  );
}
