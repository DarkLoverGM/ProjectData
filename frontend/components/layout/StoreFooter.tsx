import * as React from 'react';
import Link from 'next/link';
import { ShieldCheck, ShoppingBag } from 'lucide-react';

export const StoreFooter: React.FC = () => {
  return (
    <footer className="mt-auto border-t border-stone-200/80 bg-white dark:border-stone-800 dark:bg-stone-950">
      <div className="mx-auto max-w-7xl px-4 py-10 sm:px-6 lg:px-8">
        <div className="grid grid-cols-1 gap-8 md:grid-cols-3">
          <div>
            <Link href="/" className="flex items-center gap-2">
              <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-rose-600 text-white">
                <ShoppingBag className="h-5 w-5" />
              </div>
              <span className="text-lg font-extrabold text-stone-900 dark:text-stone-100">
                Shop<span className="text-rose-600">Nova</span>
              </span>
            </Link>
            <p className="mt-3 text-xs text-stone-500 leading-relaxed max-w-xs">
              Sàn thương mại điện tử C2C thế hệ mới — kiểm duyệt gian hàng minh bạch, giữ tiền Escrow 100% và trò chuyện trực tiếp với người bán.
            </p>
            <div className="mt-3 inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-3 py-1 text-[11px] font-semibold text-[#006855] dark:bg-emerald-950/50 dark:text-emerald-300">
              <ShieldCheck className="h-3.5 w-3.5" />
              Bảo vệ người mua Escrow 100%
            </div>
          </div>
          <div>
            <h4 className="text-sm font-bold text-stone-900 dark:text-stone-100">
              Khám phá & Mua bán
            </h4>
            <ul className="mt-3 space-y-2 text-xs text-stone-500">
              <li>
                <Link href="/products" className="hover:text-rose-600">
                  Tất cả sản phẩm
                </Link>
              </li>
              <li>
                <Link href="/seller" className="hover:text-rose-600">
                  Mở gian hàng & Đăng bán C2C
                </Link>
              </li>
              <li>
                <Link href="/messages" className="hover:text-rose-600">
                  Tin nhắn mua bán trực tiếp
                </Link>
              </li>
              <li>
                <Link href="/orders" className="hover:text-rose-600">
                  Tra cứu đơn hàng
                </Link>
              </li>
            </ul>
          </div>
          <div>
            <h4 className="text-sm font-bold text-stone-900 dark:text-stone-100">
              Cam kết sàn C2C
            </h4>
            <ul className="mt-3 space-y-2 text-xs text-stone-500">
              <li>Tiền chỉ chuyển cho Shop sau khi giao hàng thành công</li>
              <li>Miễn phí vận chuyển cho đơn từ 500.000đ</li>
              <li>Hỗ trợ khiếu nại & hoàn tiền minh bạch 24/7</li>
            </ul>
          </div>
        </div>
        <div className="mt-8 border-t border-stone-100 pt-6 text-center text-xs text-stone-400 dark:border-stone-800">
          © 2026 ShopNova C2C Marketplace · NestJS & Next.js Fullstack
        </div>
      </div>
    </footer>
  );
};
