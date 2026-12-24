'use client';

import * as React from 'react';
import { useQuery } from '@tanstack/react-query';
import { ListChecks } from 'lucide-react';
import { api } from '@/lib/api';
import type { SpecDraft } from '@/lib/specs';
import type { SpecFacet, SpecField } from '@/lib/types';
import { Input } from '@/components/ui/input';

const selectClass =
  'mt-1 h-10 w-full rounded-xl border border-slate-200 bg-white px-3 text-sm text-slate-900 dark:border-slate-800 dark:bg-slate-900 dark:text-slate-100';

interface SpecInputsProps {
  categoryId: string;
  fields: SpecField[];
  value: SpecDraft;
  onChange: (next: SpecDraft) => void;
}

/**
 * Ô nhập thông số kỹ thuật theo mẫu của danh mục đang chọn.
 * Ô chữ có gợi ý các giá trị đã dùng trong danh mục để nhập thống nhất.
 */
export function SpecInputs({
  categoryId,
  fields,
  value,
  onChange,
}: SpecInputsProps) {
  const listId = React.useId();

  const { data: facets } = useQuery<{ fields: SpecFacet[] }>({
    queryKey: ['spec-facets', categoryId],
    queryFn: async () =>
      (await api.get(`/products/spec-facets?categoryId=${categoryId}`)).data,
    enabled: !!categoryId && fields.some((f) => f.type === 'text'),
    staleTime: 60_000,
  });
  const suggestions = React.useMemo(() => {
    const map = new Map<string, string[]>();
    for (const f of facets?.fields ?? []) {
      if (f.values) map.set(f.key, f.values.map((v) => v.value));
    }
    return map;
  }, [facets]);

  if (!fields.length) return null;

  const set = (key: string, v: string) => onChange({ ...value, [key]: v });

  return (
    <div className="rounded-2xl border border-slate-200 p-4 dark:border-slate-800">
      <div className="mb-3 flex items-center gap-2 text-xs font-bold">
        <ListChecks className="h-4 w-4 text-indigo-600" />
        Thông số kỹ thuật
        <span className="font-normal text-slate-400">
          (dùng để lọc &amp; so sánh sản phẩm)
        </span>
      </div>
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
        {fields.map((f) => {
          const label = (
            <label className="text-xs font-semibold">
              {f.label}
              {f.unit ? ` (${f.unit})` : ''}
              {f.required && <span className="text-rose-600"> *</span>}
            </label>
          );
          const v = value[f.key] ?? '';

          if (f.type === 'select') {
            return (
              <div key={f.key}>
                {label}
                <select
                  value={v}
                  onChange={(e) => set(f.key, e.target.value)}
                  required={f.required}
                  className={selectClass}
                >
                  <option value="">-- Chọn --</option>
                  {f.options?.map((o) => (
                    <option key={o} value={o}>
                      {o}
                    </option>
                  ))}
                </select>
              </div>
            );
          }

          if (f.type === 'boolean') {
            return (
              <div key={f.key}>
                {label}
                <select
                  value={v}
                  onChange={(e) => set(f.key, e.target.value)}
                  required={f.required}
                  className={selectClass}
                >
                  <option value="">-- Không rõ --</option>
                  <option value="true">Có</option>
                  <option value="false">Không</option>
                </select>
              </div>
            );
          }

          const hints = suggestions.get(f.key);
          return (
            <div key={f.key}>
              {label}
              <Input
                type={f.type === 'number' ? 'number' : 'text'}
                step="any"
                value={v}
                onChange={(e) => set(f.key, e.target.value)}
                required={f.required}
                list={hints?.length ? `${listId}-${f.key}` : undefined}
                className="mt-1"
              />
              {hints?.length ? (
                <datalist id={`${listId}-${f.key}`}>
                  {hints.map((h) => (
                    <option key={h} value={h} />
                  ))}
                </datalist>
              ) : null}
            </div>
          );
        })}
      </div>
    </div>
  );
}
