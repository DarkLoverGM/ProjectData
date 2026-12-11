import React, { useCallback, useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { motion } from "motion/react";
import { listItem } from "../utils/motion";
import { api, fmtDate, fmtDateTime, formatVnd, ORDER_STATUS, ORDER_TYPE, PROVIDER_LABEL } from "../utils/payment";

const PAGE_SIZE = 10;

/** Giao dịch của tôi: các kênh đang là hội viên + lịch sử thanh toán (phân trang) */
export default function Purchases() {
  const [data, setData] = useState(null);
  const [page, setPage] = useState(1);
  const [error, setError] = useState("");
  const [authError, setAuthError] = useState(false);

  const load = useCallback(async () => {
    try {
      const { ok, status, data: body } = await api(`/api/payments/orders?page=${page}&limit=${PAGE_SIZE}`);
      if (status === 401 || status === 403) return setAuthError(true);
      if (!ok) return setError(body.message || "Không tải được giao dịch.");
      setError("");
      setData(body);
    } catch {
      setError("Không kết nối được tới máy chủ.");
    }
  }, [page]);

  useEffect(() => {
    load();
  }, [load]);

  if (authError) {
    return (
      <div className="mx-auto max-w-md rounded-lg border border-fg/10 bg-fg/[0.05] p-8 text-center">
        <i className="fa-solid fa-receipt mb-3 text-3xl text-red-500"></i>
        <p className="text-sm text-fg-3">Đăng nhập để xem giao dịch của bạn.</p>
        <Link to="/login" className="mt-4 inline-block rounded-full bg-red-500 px-5 py-2 text-sm font-semibold text-white hover:bg-red-600">
          Đăng nhập
        </Link>
      </div>
    );
  }

  const pages = data ? Math.max(1, Math.ceil(data.total / data.limit)) : 1;

  return (
    <div className="space-y-6">
      <header>
        <h1 className="flex items-center gap-2 text-2xl font-bold text-fg">
          <i className="fa-solid fa-receipt text-red-500"></i>Giao dịch của tôi
        </h1>
        <p className="mt-0.5 text-sm text-fg-3">Hội viên kênh đang tham gia và lịch sử thanh toán.</p>
      </header>

      {error && <p className="rounded-lg border border-red-400/30 bg-red-500/10 px-3 py-2 text-sm text-red-700 dark-mode:text-red-300">{error}</p>}

      <section>
        <h2 className="mb-2 text-lg font-semibold text-fg">Đang là hội viên</h2>
        {!data ? (
          <div className="h-20 animate-pulse rounded-lg bg-fg/[0.06]" />
        ) : data.memberships.length === 0 ? (
          <p className="rounded-lg border border-dashed border-fg/15 p-6 text-center text-sm text-fg-3">
            Bạn chưa tham gia hội viên kênh nào.
          </p>
        ) : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {data.memberships.map((m, i) => (
              <motion.div key={m.channelId} {...listItem(i)}>
                <Link
                  to={`/user/${m.channelId}`}
                  className="flex items-center gap-3 rounded-lg border border-amber-400/30 bg-amber-500/10 p-3 transition hover:bg-amber-500/15"
                >
                  <img src={m.channelAvatar || "/default-avatar.png"} alt="" className="h-10 w-10 rounded-full object-cover" />
                  <div className="min-w-0 flex-1">
                    <p className="truncate font-semibold text-fg">{m.channelName}</p>
                    <p className="text-xs text-amber-700 dark-mode:text-amber-300">
                      <i className="fa-solid fa-crown mr-1"></i>
                      {m.tierName} · đến {fmtDate(m.expiresAt)}
                    </p>
                  </div>
                </Link>
              </motion.div>
            ))}
          </div>
        )}
      </section>

      <section>
        <h2 className="mb-2 text-lg font-semibold text-fg">Lịch sử thanh toán</h2>
        {!data ? (
          <div className="space-y-2">{[0, 1, 2].map((i) => <div key={i} className="h-16 animate-pulse rounded-lg bg-fg/[0.06]" />)}</div>
        ) : data.items.length === 0 ? (
          <p className="rounded-lg border border-dashed border-fg/15 p-6 text-center text-sm text-fg-3">Chưa có giao dịch nào.</p>
        ) : (
          <>
            <div className="overflow-x-auto rounded-lg border border-fg/10">
              <table className="w-full min-w-[640px] text-left text-sm">
                <thead className="bg-fg/[0.05] text-xs text-fg-3">
                  <tr>
                    <th className="px-3 py-2 font-medium">Thời gian</th>
                    <th className="px-3 py-2 font-medium">Nội dung</th>
                    <th className="px-3 py-2 font-medium">Cổng</th>
                    <th className="px-3 py-2 text-right font-medium">Số tiền</th>
                    <th className="px-3 py-2 font-medium">Trạng thái</th>
                  </tr>
                </thead>
                <tbody>
                  {data.items.map((o) => (
                    <tr key={o.id} className="border-t border-fg/10">
                      <td className="whitespace-nowrap px-3 py-2 text-fg-3">{fmtDateTime(o.createdAt)}</td>
                      <td className="px-3 py-2 text-fg">
                        <Link to={`/payment/result?orderId=${o.id}`} className="hover:underline">
                          <i className={`fa-solid ${ORDER_TYPE[o.type]?.icon} mr-1.5 text-amber-500`}></i>
                          {o.type === "membership"
                            ? `${o.tierName || "Hội viên"} · ${o.channelName} · ${o.months} tháng`
                            : `Super Thanks · ${o.videoTitle || o.channelName}`}
                        </Link>
                      </td>
                      <td className="px-3 py-2 text-fg-2">{PROVIDER_LABEL[o.provider] || o.provider}</td>
                      <td className="whitespace-nowrap px-3 py-2 text-right font-semibold text-fg">{formatVnd(o.amount)}</td>
                      <td className="px-3 py-2">
                        <span className={`whitespace-nowrap rounded-full border px-2 py-0.5 text-[11px] font-semibold ${ORDER_STATUS[o.status]?.cls}`}>
                          {ORDER_STATUS[o.status]?.label}
                        </span>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="mt-3 flex items-center justify-end gap-2 text-sm text-fg-3">
              <span>Trang {data.page}/{pages}</span>
              <button type="button" disabled={page <= 1} onClick={() => setPage((p) => p - 1)}
                className="rounded-full border border-fg/10 px-3 py-1 hover:bg-fg/[0.08] disabled:opacity-40">‹ Trước</button>
              <button type="button" disabled={page >= pages} onClick={() => setPage((p) => p + 1)}
                className="rounded-full border border-fg/10 px-3 py-1 hover:bg-fg/[0.08] disabled:opacity-40">Sau ›</button>
            </div>
          </>
        )}
      </section>
    </div>
  );
}
