import type { NextConfig } from "next";

const isDev = process.env.NODE_ENV !== "production";

/** Lấy origin (scheme://host:port) từ URL, kèm bản ws/wss cho Socket.IO */
function originsOf(url: string | undefined): string[] {
  if (!url) return [];
  try {
    const { origin, protocol, host } = new URL(url);
    const ws = protocol === "https:" ? `wss://${host}` : `ws://${host}`;
    return [origin, ws];
  } catch {
    return [];
  }
}

const backendOrigins = [
  ...new Set([
    ...originsOf(process.env.NEXT_PUBLIC_API_URL || "http://localhost:3000/api"),
    ...originsOf(process.env.NEXT_PUBLIC_SOCKET_URL || "http://localhost:3000"),
  ]),
];

/**
 * Content-Security-Policy: lớp chặn cuối nếu có lỗ XSS.
 * - Chỉ chạy script của chính trang (không tải script từ domain lạ).
 *   'unsafe-inline' vẫn cần cho script nội tuyến của Next.js; muốn bỏ phải chuyển sang nonce.
 * - Chỉ gọi API/WebSocket tới backend đã cấu hình.
 * - Ảnh cho phép mọi nguồn http(s) vì ảnh sản phẩm/avatar có thể là link ngoài.
 * - Không cho nhúng trang vào iframe của site khác (chống clickjacking).
 */
const csp = [
  "default-src 'self'",
  `script-src 'self' 'unsafe-inline'${isDev ? " 'unsafe-eval'" : ""}`,
  "style-src 'self' 'unsafe-inline'",
  "img-src 'self' data: blob: https: http:",
  "font-src 'self' data:",
  `connect-src 'self' ${backendOrigins.join(" ")}${isDev ? " ws: wss:" : ""}`,
  "media-src 'self' blob:",
  "object-src 'none'",
  "frame-src 'none'",
  "base-uri 'self'",
  "form-action 'self'",
  "frame-ancestors 'none'",
].join("; ");

const securityHeaders = [
  { key: "Content-Security-Policy", value: csp },
  { key: "X-Content-Type-Options", value: "nosniff" },
  { key: "X-Frame-Options", value: "DENY" },
  { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
  {
    key: "Permissions-Policy",
    value: "camera=(), microphone=(), geolocation=(), payment=()",
  },
];

const nextConfig: NextConfig = {
  /* config options here */
  // Docker: chỉ đóng gói file cần chạy (.next/standalone) -> image nhỏ, không cần node_modules đầy đủ
  output: "standalone",
  experimental: {
    agentFeedback: true,
  },
  cacheComponents: true,
  partialPrefetching: true,
  poweredByHeader: false,
  async headers() {
    return [{ source: "/:path*", headers: securityHeaders }];
  },
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
};

export default nextConfig;
