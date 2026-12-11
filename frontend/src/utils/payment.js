// Gọi API thanh toán / hội viên (server-java: PaymentController, MembershipController)
const API_URL = process.env.REACT_APP_API_URL || "";

export const formatVnd = (n) => `${Number(n || 0).toLocaleString("vi-VN")}đ`;
export const fmtDate = (d) => (d ? new Date(d).toLocaleDateString("vi-VN") : "—");
export const fmtDateTime = (d) => (d ? new Date(d).toLocaleString("vi-VN") : "—");

export const ORDER_STATUS = {
  pending: { label: "Chờ thanh toán", cls: "border-amber-400/30 bg-amber-500/15 text-amber-700 dark-mode:text-amber-300" },
  paid: { label: "Thành công", cls: "border-emerald-400/30 bg-emerald-500/15 text-emerald-700 dark-mode:text-emerald-300" },
  failed: { label: "Thất bại", cls: "border-red-400/30 bg-red-500/15 text-red-700 dark-mode:text-red-300" },
  expired: { label: "Hết hạn", cls: "border-fg/15 bg-fg/[0.08] text-fg-3" },
};

export const ORDER_TYPE = {
  membership: { label: "Hội viên kênh", icon: "fa-crown" },
  super_thanks: { label: "Super Thanks", icon: "fa-heart" },
};

export const PROVIDER_LABEL = { momo: "MoMo", vnpay: "VNPay" };

/** fetch JSON kèm cookie đăng nhập. @returns {Promise<{ok, status, data}>} */
export async function api(path, { method = "GET", body } = {}) {
  const res = await fetch(`${API_URL}${path}`, {
    method,
    credentials: "include",
    headers: body ? { "Content-Type": "application/json" } : undefined,
    body: body ? JSON.stringify(body) : undefined,
  });
  const data = await res.json().catch(() => ({}));
  return { ok: res.ok, status: res.status, data };
}

// Bảng giá + cổng thanh toán ít khi đổi: tải 1 lần cho cả phiên
let configPromise = null;
export function loadPaymentConfig() {
  if (!configPromise) {
    configPromise = api("/api/payments/config").then((r) => {
      if (!r.ok) {
        configPromise = null;
        throw new Error("Không tải được cấu hình thanh toán");
      }
      return r.data;
    });
  }
  return configPromise;
}

/**
 * Tạo đơn rồi chuyển sang trang thanh toán của cổng. Trả về lỗi (chuỗi) nếu không tạo được đơn.
 * Thành công thì trình duyệt rời trang, cổng sẽ đưa người dùng về /payment/result.
 */
export async function checkout(body) {
  const { ok, status, data } = await api("/api/payments/checkout", { method: "POST", body });
  if (status === 401) return "Vui lòng đăng nhập để thanh toán.";
  if (!ok || !data.payUrl) return data.message || "Không tạo được giao dịch, vui lòng thử lại.";
  window.location.assign(data.payUrl);
  return null;
}
