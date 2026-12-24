'use client';

import * as React from 'react';
import { StoreHeader } from './StoreHeader';
import { StoreFooter } from './StoreFooter';

export const StoreLayout: React.FC<{ children: React.ReactNode }> = ({
  children,
}) => {
  return (
    <div className="flex min-h-screen flex-col bg-[#FAF9F7] text-stone-900 dark:bg-[#111010] dark:text-stone-100">
      <StoreHeader />
      <main className="mx-auto w-full max-w-7xl flex-1 px-4 py-6 sm:px-6 lg:px-8">
        {children}
      </main>
      <StoreFooter />
    </div>
  );
};
