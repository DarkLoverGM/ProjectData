import type { Metadata } from 'next';
import './globals.css';
import { Providers } from '@/components/providers/Providers';

export const metadata: Metadata = {
  title: 'ShopNova C2C - Chợ TMĐT Đảm Bảo Escrow',
  description:
    'Sàn thương mại điện tử C2C hiện đại với giao dịch đảm bảo Escrow 100%, chat trực tiếp cùng người bán và sự kiện ưu đãi mỗi ngày.',
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="vi" className="h-full antialiased">
      <body className="min-h-full flex flex-col bg-[#FAF9F7] text-stone-900 dark:bg-[#111010] dark:text-stone-100 font-sans">
        <Providers>{children}</Providers>
      </body>
    </html>
  );
}
