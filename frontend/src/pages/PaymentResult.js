import React, { useEffect, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { motion } from "motion/react";
import { fadeUp } from "../utils/motion";
import { api, fmtDate, fmtDateTime, formatVnd, ORDER_STATUS, ORDER_TYPE, PROVIDER_LABEL } from "../utils/payment";

/*
 * Cổng thanh toán (MoMo / VNPay) đưa người dùng về đây qua server:
 *   /payment/result?orderId=...   (server đã kiểm tra chữ ký và cập nhật đơn)
 *   /payment/result?error=...     (chữ ký sai / không tìm thấy đơn)
 * Đơn còn "chờ" (cổng báo chậm) thì hỏi lại vài lần.
 */
const POLL_MS = 2000;
const MAX_POLLS = 10;

const STATE_VIEW = {
  paid: { icon: "fa-circle-check", color: "text-emerald-500", title: "Thanh toán thành công" },
  pending: { icon: "fa-hourglass-half", color: "text-amber-500", title: "Đang chờ xác nhận thanh toán" },
  failed: { icon: "fa-circle-xmark", color: "text-red-500", title: "Thanh toán không thành công" },
  expired: { icon: "fa-clock", color: "text-fg-4", title: "Giao dịch đã hết hạn" },
};

export default function PaymentResult() {
  const [params] = useSearchParams();
  const orderId = params.get("orderId");
  const errorCode = params.get("error");
  const [order, setOrder] = useState(null);
  const [error, setError] = useState(errorCode ? "Không xác thực được kết quả từ cổng thanh toán." : "");

  useEffect(() => {
    if (!orderId) return;
    let cancelled = false;
    let timer = null;
    let polls = 0;

    const load = async () => {
      try {
        const { ok, status, data } = await api(`/api/payments/orders/${encodeURIComponent(orderId)}`);
        if (cancelled) return;
        if (status === 401) return setError("Vui lòng đăng nhập để xem giao dịch.");
        if (!ok) return setError(data.message || "Không tìm thấy giao dịch.");
        setOrder(data);
        if (data.status === "pending" && ++polls < MAX_POLLS) timer = setTimeout(load, POLL_MS);
      } catch {
        if (!cancelled) setError("Không kết nối được tới máy chủ.");
      }
    };
    load();
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [orderId]);

  if (error || (!orderId && !errorCode)) {
    return (
      <div className="mx-auto max-w-md rounded-xl border border-red-400/30 bg-red-500/10 p-8 text-center">
        <i className="fa-solid fa-triangle-exclamation mb-3 text-3xl text-red-500"></i>
        <p className="font-semibold text-fg">{error || "Thiếu mã giao dịch."}</p>
        <Link to="/purchases" className="mt-4 inline-block text-sm font-semibold text-red-600 hover:underline dark-mode:text-red-300">
          Xem lịch sử giao dịch
        </Link>
      </div>
    );
  }

  if (!order) {
    return <div className="mx-auto mt-10 h-64 max-w-md animate-pulse rounded-xl bg-fg/[0.06]" />;
  }

  const view = STATE_VIEW[order.status] || STATE_VIEW.pending;
  const type = ORDER_TYPE[order.type] || {};
  const Row = ({ label, children }) => (
    <div className="flex justify-between gap-4 border-b border-fg/10 py-2 last:border-0">
      <span className="text-fg-3">{label}</span>
      <span className="text-right font-medium text-fg">{children}</span>
    </div>
  );

  return (
    <motion.div {...fadeUp} className="mx-auto max-w-md rounded-xl border border-fg/10 bg-fg/[0.05] p-6 shadow-xl shadow-black/10">
      <div className="text-center">
        <i className={`fa-solid ${view.icon} text-5xl ${view.color}`}></i>
        <h1 className="mt-3 text-xl font-bold text-fg">{view.title}</h1>
        <p className="mt-1 text-3xl font-bold text-fg">{formatVnd(order.amount)}</p>
        {order.status === "pending" && (
          <p className="mt-2 text-xs text-fg-3">Đang đợi cổng thanh toán xác nhận, trang sẽ tự cập nhật...</p>
        )}
        {order.status === "failed" && order.note && <p className="mt-2 text-xs text-red-600 dark-mode:text-red-300">{order.note}</p>}
      </div>

      <div className="mt-5 text-sm">
        <Row label="Loại">
          <i className={`fa-solid ${type.icon} mr-1.5 text-amber-500`}></i>
          {type.label}
        </Row>
        <Row label="Kênh">{order.channelName || "—"}</Row>
        {order.type === "membership" && (
          <>
            <Row label="Gói">{order.tierName} · {order.months} tháng</Row>
            {order.membershipExpiresAt && <Row label="Hội viên đến">{fmtDate(order.membershipExpiresAt)}</Row>}
          </>
        )}
        {order.type === "super_thanks" && <Row label="Video">{order.videoTitle || "—"}</Row>}
        <Row label="Cổng thanh toán">{PROVIDER_LABEL[order.provider] || order.provider}</Row>
        <Row label="Thời gian">{fmtDateTime(order.paidAt || order.createdAt)}</Row>
        <Row label="Mã đơn"><span className="break-all font-mono text-xs">{order.id}</span></Row>
      </div>

      <div className="mt-5 flex flex-wrap justify-center gap-2">
        {order.type === "super_thanks" && order.videoSlug ? (
          <Link to={`/watch/${order.videoSlug}/${order.videoId}`} className="rounded-full bg-red-500 px-5 py-2 text-sm font-semibold text-white hover:bg-red-600">
            Quay lại video
          </Link>
        ) : (
          <Link to={`/user/${order.channelId}`} className="rounded-full bg-red-500 px-5 py-2 text-sm font-semibold text-white hover:bg-red-600">
            Tới kênh
          </Link>
        )}
        <Link to="/purchases" className="rounded-full border border-fg/10 bg-fg/[0.06] px-5 py-2 text-sm font-semibold text-fg-2 hover:bg-fg/[0.12]">
          Lịch sử giao dịch
        </Link>
      </div>
      <span className={`mx-auto mt-4 block w-fit rounded-full border px-2 py-0.5 text-[11px] font-semibold ${ORDER_STATUS[order.status]?.cls}`}>
        {ORDER_STATUS[order.status]?.label}
      </span>
    </motion.div>
  );
}
