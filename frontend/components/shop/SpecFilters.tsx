'use client';

import * as React from 'react';
import { useQuery } from '@tanstack/react-query';
import { api } from '@/lib/api';
import type { SpecFacet } from '@/lib/types';
import { cn } from '@/lib/utils';
import { Input } from '@/components/ui/input';

/** Bộ lọc đang chọn: danh sách giá trị, khoảng số, hoặc true (boolean) */
export type SpecFilterState = Record<
  string,
  string[] | { min?: string; max?: string } | true
>;

/** Chuyển bộ lọc thành tham số `specs` (JSON) của API /products */
export function specFilterToParam(state: SpecFilterState): string | null {
  const out: Record<string, unknown> = {};
  for (const [key, v] of Object.entries(state)) {
    if (v === true) out[key] = true;
    else if (Array.isArray(v)) {
      if (v.length) out[key] = v;
    } else {
      const range: { min?: number; max?: number } = {};
      if (v.min) range.min = Number(v.min);
      if (v.max) range.max = Number(v.max);
      if (range.min !== undefined || range.max !== undefined) out[key] = range;
    }
  }
  return Object.keys(out).length ? JSON.stringify(out) : null;
}

interface SpecFiltersProps {
  categoryId: string;
  value: SpecFilterState;
  onChange: (next: SpecFilterState) => void;
}

/** Bộ lọc thông số kỹ thuật của danh mục đang chọn (dựng từ spec-facets) */
export function SpecFilters({ categoryId, value, onChange }: SpecFiltersProps) {
  const { data, isLoading } = useQuery<{ fields: SpecFacet[] }>({
    queryKey: ['spec-facets', categoryId],
    queryFn: async () =>
      (await api.get(`/products/spec-facets?categoryId=${categoryId}`)).data,
    enabled: !!categoryId,
    staleTime: 60_000,
  });

  if (!categoryId) return null;
  if (isLoading) {
    return <div className="h-16 animate-pulse rounded-xl bg-slate-100 dark:bg-slate-800" />;
  }
  const facets = data?.fields ?? [];
  if (!facets.length) return null;

  const set = (key: string, v: SpecFilterState[string] | undefined) => {
    const next = { ...value };
    if (v === undefined) delete next[key];
    else next[key] = v;
    onChange(next);
  };

  const chip = (active: boolean) =>
    cn(
      'cursor-pointer rounded-full border px-2.5 py-1 text-xs transition-colors',
      active
        ? 'border-indigo-600 bg-indigo-600 text-white'
        : 'border-slate-200 bg-white text-slate-700 hover:border-indigo-400 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-300',
    );

  return (
    <div className="mt-4 grid grid-cols-1 gap-4 border-t border-slate-100 pt-4 sm:grid-cols-2 lg:grid-cols-3 dark:border-slate-800">
      {facets.map((f) => {
        const title = (
          <div className="mb-1.5 text-xs font-semibold text-slate-600 dark:text-slate-400">
            {f.label}
            {f.unit ? ` (${f.unit})` : ''}
          </div>
        );

        if (f.type === 'number') {
          const cur = (value[f.key] as { min?: string; max?: string }) ?? {};
          const setRange = (patch: { min?: string; max?: string }) => {
            const r = { ...cur, ...patch };
            set(f.key, r.min || r.max ? r : undefined);
          };
          return (
            <div key={f.key}>
              {title}
              <div className="flex items-center gap-1.5">
                <Input
                  type="number"
                  step="any"
                  placeholder={`Từ ${f.min}`}
                  value={cur.min ?? ''}
                  onChange={(e) => setRange({ min: e.target.value })}
                  className="h-8 text-xs"
                />
                <Input
                  type="number"
                  step="any"
                  placeholder={`Đến ${f.max}`}
                  value={cur.max ?? ''}
                  onChange={(e) => setRange({ max: e.target.value })}
                  className="h-8 text-xs"
                />
              </div>
            </div>
          );
        }

        if (f.type === 'boolean') {
          const active = value[f.key] === true;
          return (
            <div key={f.key}>
              {title}
              <button
                type="button"
                onClick={() => set(f.key, active ? undefined : true)}
                className={chip(active)}
              >
                Có ({f.count})
              </button>
            </div>
          );
        }

        const selected = (value[f.key] as string[] | undefined) ?? [];
        return (
          <div key={f.key}>
            {title}
            <div className="flex flex-wrap gap-1.5">
              {f.values?.map(({ value: v, count }) => {
                const active = selected.includes(v);
                return (
                  <button
                    key={v}
                    type="button"
                    onClick={() => {
                      const next = active
                        ? selected.filter((x) => x !== v)
                        : [...selected, v];
                      set(f.key, next.length ? next : undefined);
                    }}
                    className={chip(active)}
                  >
                    {v} <span className="opacity-60">({count})</span>
                  </button>
                );
              })}
            </div>
          </div>
        );
      })}
    </div>
  );
}
