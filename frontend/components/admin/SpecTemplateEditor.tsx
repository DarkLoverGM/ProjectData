'use client';

import * as React from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import type { AxiosError } from 'axios';
import { ArrowDown, ArrowUp, Plus, Trash2 } from 'lucide-react';
import { toast } from 'sonner';
import { api } from '@/lib/api';
import type { Category, SpecField, SpecFieldType } from '@/lib/types';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Modal } from '@/components/ui/modal';

const TYPE_LABEL: Record<SpecFieldType, string> = {
  text: 'Chữ',
  number: 'Số',
  select: 'Lựa chọn',
  boolean: 'Có / Không',
};

/** Một dòng đang sửa: options nhập dạng "128GB, 256GB, 512GB" */
type Row = Omit<SpecField, 'options'> & { options: string; id: number };

let rowSeq = 0;
const toRow = (f: SpecField): Row => ({
  ...f,
  unit: f.unit ?? '',
  options: (f.options ?? []).join(', '),
  id: ++rowSeq,
});

/** "Kích thước màn hình" -> "kichThuocManHinh" */
function keyFromLabel(label: string): string {
  const words = label
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/gi, 'd')
    .replace(/[^a-zA-Z0-9]+/g, ' ')
    .trim()
    .toLowerCase()
    .split(' ')
    .filter(Boolean);
  const key = words
    .map((w, i) => (i ? w[0].toUpperCase() + w.slice(1) : w))
    .join('')
    .replace(/^\d+/, '');
  return key.slice(0, 40);
}

interface Props {
  category: Category | null;
  onClose: () => void;
}

/** Admin: chỉnh mẫu thông số kỹ thuật của một danh mục */
export function SpecTemplateEditor({ category, onClose }: Props) {
  return (
    <Modal
      isOpen={!!category}
      onClose={onClose}
      title={`Mẫu thông số: ${category?.name ?? ''}`}
      description="Sản phẩm thuộc danh mục này sẽ nhập thông số theo mẫu; trường đánh dấu “Lọc” hiện thành bộ lọc ở trang sản phẩm."
      maxWidth="2xl"
    >
      {category && (
        <EditorBody key={category.id} category={category} onClose={onClose} />
      )}
    </Modal>
  );
}

function EditorBody({
  category,
  onClose,
}: {
  category: Category;
  onClose: () => void;
}) {
  const queryClient = useQueryClient();
  const [rows, setRows] = React.useState<Row[]>(() =>
    (category.specFields ?? []).map(toRow),
  );

  const update = (id: number, patch: Partial<Row>) =>
    setRows((rs) => rs.map((r) => (r.id === id ? { ...r, ...patch } : r)));
  const move = (index: number, delta: number) =>
    setRows((rs) => {
      const next = [...rs];
      const [r] = next.splice(index, 1);
      next.splice(index + delta, 0, r);
      return next;
    });

  const save = useMutation({
    mutationFn: async () => {
      const specFields: SpecField[] = rows.map((r) => ({
        key: r.key.trim() || keyFromLabel(r.label),
        label: r.label.trim(),
        type: r.type,
        ...(r.unit?.trim() ? { unit: r.unit.trim() } : {}),
        ...(r.type === 'select'
          ? {
              options: r.options
                .split(',')
                .map((o) => o.trim())
                .filter(Boolean),
            }
          : {}),
        filterable: !!r.filterable,
        required: !!r.required,
      }));
      return api.patch(`/categories/${category.id}`, { specFields });
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'categories'] });
      queryClient.invalidateQueries({ queryKey: ['categories'] });
      queryClient.invalidateQueries({ queryKey: ['spec-facets', category.id] });
      toast.success('Đã lưu mẫu thông số');
      onClose();
    },
    onError: (e: AxiosError<{ message?: string | string[] }>) => {
      const msg = e.response?.data?.message;
      toast.error(
        Array.isArray(msg) ? msg[0] : msg || 'Không thể lưu mẫu thông số',
      );
    },
  });

  const cell =
    'h-9 rounded-lg border border-slate-200 bg-white px-2 text-xs dark:border-slate-700 dark:bg-slate-900';

  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        save.mutate();
      }}
      className="space-y-3 text-slate-900 dark:text-slate-100"
    >
      {rows.length === 0 && (
        <p className="rounded-xl border border-dashed border-slate-300 p-6 text-center text-xs text-slate-500 dark:border-slate-700">
          Chưa có thông số nào. Bấm “Thêm thông số” để bắt đầu (vd: RAM, Bộ
          nhớ, Kích thước màn hình).
        </p>
      )}

      <div className="max-h-[55vh] space-y-2 overflow-y-auto pr-1">
        {rows.map((r, i) => (
          <div
            key={r.id}
            className="rounded-xl border border-slate-200 p-2.5 dark:border-slate-800"
          >
            <div className="grid grid-cols-12 gap-2">
              <Input
                value={r.label}
                onChange={(e) => update(r.id, { label: e.target.value })}
                placeholder="Tên hiển thị (vd: RAM)"
                required
                maxLength={60}
                className="col-span-12 h-9 text-xs sm:col-span-4"
              />
              <Input
                value={r.key}
                onChange={(e) => update(r.id, { key: e.target.value })}
                placeholder={keyFromLabel(r.label) || 'khóa (tự tạo)'}
                pattern="[a-zA-Z][a-zA-Z0-9_]{0,39}"
                title="Chữ cái, số, dấu _ và bắt đầu bằng chữ cái"
                className="col-span-6 h-9 font-mono text-xs sm:col-span-3"
              />
              <select
                value={r.type}
                onChange={(e) =>
                  update(r.id, { type: e.target.value as SpecFieldType })
                }
                className={`${cell} col-span-6 sm:col-span-3`}
              >
                {Object.entries(TYPE_LABEL).map(([v, l]) => (
                  <option key={v} value={v}>
                    {l}
                  </option>
                ))}
              </select>
              <Input
                value={r.unit ?? ''}
                onChange={(e) => update(r.id, { unit: e.target.value })}
                placeholder="Đơn vị"
                maxLength={20}
                disabled={r.type === 'boolean' || r.type === 'select'}
                className="col-span-12 h-9 text-xs sm:col-span-2"
              />
              {r.type === 'select' && (
                <Input
                  value={r.options}
                  onChange={(e) => update(r.id, { options: e.target.value })}
                  placeholder="Các lựa chọn, cách nhau bởi dấu phẩy: 8GB, 16GB, 32GB"
                  required
                  className="col-span-12 h-9 text-xs"
                />
              )}
            </div>
            <div className="mt-2 flex items-center gap-4 text-xs">
              <label className="flex cursor-pointer items-center gap-1.5">
                <input
                  type="checkbox"
                  checked={!!r.filterable}
                  onChange={(e) =>
                    update(r.id, { filterable: e.target.checked })
                  }
                />
                Lọc
              </label>
              <label className="flex cursor-pointer items-center gap-1.5">
                <input
                  type="checkbox"
                  checked={!!r.required}
                  onChange={(e) => update(r.id, { required: e.target.checked })}
                />
                Bắt buộc
              </label>
              <div className="ml-auto flex items-center gap-1 text-slate-400">
                <button
                  type="button"
                  disabled={i === 0}
                  onClick={() => move(i, -1)}
                  className="cursor-pointer p-1 hover:text-indigo-500 disabled:opacity-30"
                  title="Lên"
                >
                  <ArrowUp className="h-3.5 w-3.5" />
                </button>
                <button
                  type="button"
                  disabled={i === rows.length - 1}
                  onClick={() => move(i, 1)}
                  className="cursor-pointer p-1 hover:text-indigo-500 disabled:opacity-30"
                  title="Xuống"
                >
                  <ArrowDown className="h-3.5 w-3.5" />
                </button>
                <button
                  type="button"
                  onClick={() =>
                    setRows((rs) => rs.filter((x) => x.id !== r.id))
                  }
                  className="cursor-pointer p-1 hover:text-rose-500"
                  title="Xóa"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                </button>
              </div>
            </div>
          </div>
        ))}
      </div>

      <Button
        type="button"
        variant="outline"
        size="sm"
        onClick={() =>
          setRows((rs) => [
            ...rs,
            toRow({ key: '', label: '', type: 'text', filterable: true }),
          ])
        }
      >
        <Plus className="mr-1 h-3.5 w-3.5" />
        Thêm thông số
      </Button>

      <p className="text-[11px] text-slate-500">
        Đổi mẫu không xóa dữ liệu cũ: giá trị của thông số đã bỏ khỏi mẫu chỉ bị
        ẩn. Đổi khóa (key) sẽ làm sản phẩm cũ mất giá trị của thông số đó.
      </p>

      <div className="flex justify-end gap-2 border-t border-slate-100 pt-3 dark:border-slate-800">
        <Button type="button" variant="ghost" onClick={onClose}>
          Hủy
        </Button>
        <Button type="submit" isLoading={save.isPending}>
          Lưu mẫu
        </Button>
      </div>
    </form>
  );
}
