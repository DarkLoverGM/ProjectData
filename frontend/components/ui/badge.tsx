import * as React from 'react';
import { cn } from '@/lib/utils';

export interface BadgeProps extends React.HTMLAttributes<HTMLDivElement> {
  variant?: 'default' | 'secondary' | 'outline' | 'destructive' | 'success';
}

export function Badge({
  className,
  variant = 'default',
  ...props
}: BadgeProps) {
  const variants = {
    default:
      'border-transparent bg-rose-50 text-rose-700 dark:bg-rose-950/50 dark:text-rose-300',
    secondary:
      'border-transparent bg-stone-100 text-stone-800 dark:bg-stone-800 dark:text-stone-300',
    outline:
      'border-stone-200 text-stone-800 dark:border-stone-800 dark:text-stone-300',
    destructive:
      'border-transparent bg-red-50 text-red-700 dark:bg-red-950/50 dark:text-red-300',
    success:
      'border-transparent bg-emerald-50 text-[#006855] dark:bg-emerald-950/50 dark:text-emerald-300',
  };

  return (
    <div
      className={cn(
        'inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-semibold transition-colors',
        variants[variant],
        className,
      )}
      {...props}
    />
  );
}

export function Skeleton({
  className,
  ...props
}: React.HTMLAttributes<HTMLDivElement>) {
  return (
    <div
      className={cn(
        'animate-pulse rounded-xl bg-slate-200/70 dark:bg-slate-800/70',
        className,
      )}
      {...props}
    />
  );
}
