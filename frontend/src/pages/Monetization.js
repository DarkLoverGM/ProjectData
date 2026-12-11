import React, { useCallback, useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { AnimatePresence, motion } from "motion/react";
import { listItem, swap } from "../utils/motion";
import { api, fmtDate, fmtDateTime, formatVnd, PROVIDER_LABEL } from "../utils/payment";

/*
 * Studio > Kiếm tiền (API: MembershipController, PaymentService.creatorRevenue)
 * - Doanh thu: tổng, thực nhận sau phí nền tảng, theo tháng (hội viên / Super Thanks)
 * - Quản lý gói hội viên: thêm, sửa, ẩn / hiện, xoá (gói đang có hội viên thì server chỉ cho ẩn)
 * - Danh sách hội viên còn hạn, giao dịch gần đây
 */

// Màu 2 chuỗi đã chạy qua bộ kiểm palette (nền sáng + tối, mù màu): amber-600 / pink-600
const SERIES = [
  { key: "membership", label: "Hội viên", bar: "bg-amber-600" },
  { key: "superThanks", label: "Super Thanks", bar: "bg-pink-600" },
];

const inputClass =
  "w-full rounded-lg border border-fg/10 bg-fg/[0.06] p-2.5 text-sm text-fg outline-none transition placeholder:text-fg-4 focus:border-red-400/60 disabled:opacity-60";

const Card = ({ icon, label, value, sub }) => (
  <div className="rounded-lg border border-fg/10 bg-fg/[0.05] p-4">
    <p className="flex items-center gap-2 text-xs text-fg-3">
      <i className={`fa-solid ${icon}`}></i>
      {label}
    </p>
    <p className="mt-1 text-2xl font-bold text-fg">{value}</p>
    {sub && <p className="mt-0.5 text-xs text-fg-4">{sub}</p>}
  </div>
);

const Notice = ({ status }) =>
  status ? (
    <p
      className={`rounded-lg border px-3 py-2 text-sm ${
        status.error
          ? "border-red-400/30 bg-red-500/10 text-red-700 dark-mode:text-red-300"
          : "border-emerald-400/30 bg-emerald-500/10 text-emerald-700 dark-mode:text-emerald-300"
      }`}
    >
      {status.text}
    </p>
  ) : null;

const monthLabel = (ym) => {
  const [y, m] = ym.split("-");
  return `T${Number(m)}/${y.slice(2)}`;
};

/* ---------------- Biểu đồ doanh thu 6 tháng (cột chồng) ---------------- */

function RevenueChart({ monthly }) {
  const [hover, setHover] = useState(null);
  const [asTable, setAsTable] = useState(false);
  const max = Math.max(...monthly.map((m) => m.total), 1);

  return (
    <section className="rounded-lg border border-fg/10 bg-fg/[0.05] p-4">
      <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
        <h2 className="font-semibold text-fg">Doanh thu 6 tháng gần nhất</h2>
        <div className="flex items-center gap-3 text-xs text-fg-3">
          {SERIES.map((s) => (
            <span key={s.key} className="flex items-center gap-1.5">
              <span className={`h-2.5 w-2.5 rounded-sm ${s.bar}`}></span>
              {s.label}
            </span>
          ))}
          <button type="button" onClick={() => setAsTable((v) => !v)} className="font-semibold text-fg-2 hover:text-fg hover:underline">
            {asTable ? "Xem biểu đồ" : "Xem bảng"}
          </button>
        </div>
      </div>

      {asTable ? (
        <table className="w-full text-sm">
          <thead className="text-xs text-fg-3">
            <tr>
              <th className="py-1 text-left font-medium">Tháng</th>
              {SERIES.map((s) => <th key={s.key} className="py-1 text-right font-medium">{s.label}</th>)}
              <th className="py-1 text-right font-medium">Tổng</th>
            </tr>
          </thead>
          <tbody>
            {monthly.map((m) => (
              <tr key={m.month} className="border-t border-fg/10 text-fg">
                <td className="py-1.5">{monthLabel(m.month)}</td>
                {SERIES.map((s) => <td key={s.key} className="py-1.5 text-right">{formatVnd(m[s.key])}</td>)}
                <td className="py-1.5 text-right font-semibold">{formatVnd(m.total)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : (
        <div className="relative">
          {/* Trục y chỉ ghi mức cao nhất, lưới nhạt để không lấn dữ liệu */}
          <div className="pointer-events-none absolute inset-x-0 top-0 border-t border-dashed border-fg/10">
            <span className="absolute -top-2 right-0 bg-surface-2 px-1 text-[10px] text-fg-4">{formatVnd(max)}</span>
          </div>
          <div className="flex h-44 items-end gap-3 border-b border-fg/15 pt-3 sm:gap-6" role="img"
            aria-label={`Doanh thu theo tháng: ${monthly.map((m) => `${monthLabel(m.month)} ${formatVnd(m.total)}`).join(", ")}`}>
            {monthly.map((m) => (
              <div
                key={m.month}
                className="relative flex h-full flex-1 cursor-default flex-col justify-end"
                onMouseEnter={() => setHover(m.month)}
                onMouseLeave={() => setHover(null)}
                onFocus={() => setHover(m.month)}
                onBlur={() => setHover(null)}
                tabIndex={0}
              >
                {/* Cột chồng: hội viên ở dưới, Super Thanks ở trên, khe 2px giữa 2 phần, đầu cột bo 4px */}
                <div className="mx-auto flex w-full max-w-[40px] flex-col-reverse gap-[2px]">
                  {SERIES.map((s, i) =>
                    m[s.key] > 0 ? (
                      <div
                        key={s.key}
                        className={`${s.bar} ${i === SERIES.length - 1 || !m[SERIES[i + 1].key] ? "rounded-t" : ""} transition-opacity ${
                          hover && hover !== m.month ? "opacity-50" : ""
                        }`}
                        style={{ height: `${Math.max((m[s.key] / max) * 152, 3)}px` }}
                      />
                    ) : null
                  )}
                </div>
                {hover === m.month && (
                  <div className="absolute bottom-full left-1/2 z-10 mb-1 w-max -translate-x-1/2 rounded-lg border border-fg/10 bg-surface-2 px-3 py-2 text-xs shadow-xl shadow-black/30">
                    <p className="mb-1 font-semibold text-fg">{monthLabel(m.month)}</p>
                    {SERIES.map((s) => (
                      <p key={s.key} className="flex items-center gap-1.5 text-fg-2">
                        <span className={`h-2 w-2 rounded-sm ${s.bar}`}></span>
                        {s.label}: <span className="font-semibold text-fg">{formatVnd(m[s.key])}</span>
                      </p>
                    ))}
                  </div>
                )}
              </div>
            ))}
          </div>
          <div className="mt-1 flex gap-3 sm:gap-6">
            {monthly.map((m) => <span key={m.month} className="flex-1 text-center text-[11px] text-fg-3">{monthLabel(m.month)}</span>)}
          </div>
        </div>
      )}
    </section>
  );
}

/* ---------------- Form gói hội viên ---------------- */

function TierForm({ initial, limits, onSubmit, onCancel, busy }) {
  const [name, setName] = useState(initial?.name || "");
  const [price, setPrice] = useState(initial?.price ? String(initial.price) : "");
  const [perks, setPerks] = useState(initial?.perks || "");
  const [error, setError] = useState("");

  const submit = (e) => {
    e.preventDefault();
    const value = Number(price);
    if (!name.trim()) return setError("Tên gói không được để trống.");
    if (name.trim().length > 50) return setError("Tên gói tối đa 50 ký tự.");
    if (!Number.isInteger(value) || value < limits.priceMin || value > limits.priceMax) {
      return setError(`Giá mỗi tháng từ ${formatVnd(limits.priceMin)} đến ${formatVnd(limits.priceMax)}.`);
    }
    if (value % 1000 !== 0) return setError("Giá phải là bội số của 1.000đ.");
    if (perks.length > 500) return setError("Quyền lợi tối đa 500 ký tự.");
    setError("");
    onSubmit({ name: name.trim(), price: value, perks: perks.trim() }).then((err) => err && setError(err));
  };

  return (
    <form onSubmit={submit} noValidate className="space-y-3 rounded-lg border border-fg/10 bg-fg/[0.04] p-3">
      <div className="grid gap-3 sm:grid-cols-[1fr_180px]">
        <label className="block space-y-1">
          <span className="text-xs font-medium text-fg-2">Tên gói</span>
          <input className={inputClass} value={name} maxLength={50} onChange={(e) => setName(e.target.value)} disabled={busy} placeholder="VD: Fan cứng" />
        </label>
        <label className="block space-y-1">
          <span className="text-xs font-medium text-fg-2">Giá / tháng (đồng)</span>
          <input className={inputClass} type="number" inputMode="numeric" step={1000} min={limits.priceMin} max={limits.priceMax}
            value={price} onChange={(e) => setPrice(e.target.value.replace(/\D/g, ""))} disabled={busy} placeholder="29000" />
        </label>
      </div>
      <label className="block space-y-1">
        <span className="flex justify-between text-xs font-medium text-fg-2">
          Quyền lợi <span className="text-fg-4">{perks.length}/500</span>
        </span>
        <textarea className={`${inputClass} resize-y`} rows={2} maxLength={500} value={perks} onChange={(e) => setPerks(e.target.value)}
          disabled={busy} placeholder="Huy hiệu khi bình luận, xem video dành riêng cho hội viên..." />
      </label>
      {error && <p className="text-xs text-red-600 dark-mode:text-red-300">{error}</p>}
      <div className="flex gap-2">
        <button type="submit" disabled={busy} className="rounded-full bg-red-500 px-4 py-1.5 text-sm font-semibold text-white hover:bg-red-600 disabled:opacity-50">
          {busy ? "Đang lưu..." : initial ? "Lưu" : "Tạo gói"}
        </button>
        <button type="button" onClick={onCancel} disabled={busy} className="rounded-full border border-fg/10 px-4 py-1.5 text-sm font-semibold text-fg-2 hover:bg-fg/[0.08]">
          Huỷ
        </button>
      </div>
    </form>
  );
}

function TierManager({ onChanged }) {
  const [data, setData] = useState(null);
  const [editing, setEditing] = useState(null); // "new" | tierId
  const [busy, setBusy] = useState(false);
  const [status, setStatus] = useState(null);

  const load = useCallback(async () => {
    const { ok, data: body } = await api("/api/studio/membership/tiers");
    if (ok) setData(body);
  }, []);

  useEffect(() => {
    load().catch(() => {});
  }, [load]);

  const run = async (request, okText) => {
    setBusy(true);
    setStatus(null);
    try {
      const { ok, data: body } = await request();
      if (!ok) return body.message || "Thao tác thất bại.";
      setStatus({ text: body.message || okText });
      setEditing(null);
      await load();
      onChanged();
      return null;
    } catch {
      return "Không kết nối được tới máy chủ.";
    } finally {
      setBusy(false);
    }
  };

  const runWithNotice = async (request, okText) => {
    const err = await run(request, okText);
    if (err) setStatus({ error: true, text: err });
  };

  const remove = (tier) => {
    if (!window.confirm(`Xoá gói "${tier.name}"? Nếu gói đang có hội viên, gói sẽ chỉ bị ẩn.`)) return;
    runWithNotice(() => api(`/api/studio/membership/tiers/${tier.id}`, { method: "DELETE" }), "Đã xoá gói.");
  };

  if (!data) return <div className="h-32 animate-pulse rounded-lg bg-fg/[0.06]" />;
  const activeCount = data.tiers.filter((t) => t.active).length;

  return (
    <section className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h2 className="font-semibold text-fg">Gói hội viên</h2>
          <p className="text-xs text-fg-3">
            Đang bán {activeCount}/{data.limits.maxTiers} gói. Đổi giá chỉ áp dụng cho lần mua sau.
          </p>
        </div>
        {editing !== "new" && activeCount < data.limits.maxTiers && (
          <button type="button" onClick={() => setEditing("new")} className="rounded-full bg-red-500 px-4 py-1.5 text-sm font-semibold text-white hover:bg-red-600">
            <i className="fa-solid fa-plus mr-1.5"></i>Thêm gói
          </button>
        )}
      </div>
      <Notice status={status} />

      <AnimatePresence>
        {editing === "new" && (
          <motion.div {...swap}>
            <TierForm limits={data.limits} busy={busy} onCancel={() => setEditing(null)}
              onSubmit={(body) => run(() => api("/api/studio/membership/tiers", { method: "POST", body }), "Đã tạo gói.")} />
          </motion.div>
        )}
      </AnimatePresence>

      {data.tiers.length === 0 && editing !== "new" ? (
        <p className="rounded-lg border border-dashed border-fg/15 p-6 text-center text-sm text-fg-3">
          Chưa có gói nào. Tạo gói đầu tiên để người xem có thể tham gia hội viên kênh của bạn.
        </p>
      ) : (
        <div className="space-y-2">
          {data.tiers.map((t, i) =>
            editing === t.id ? (
              <TierForm key={t.id} initial={t} limits={data.limits} busy={busy} onCancel={() => setEditing(null)}
                onSubmit={(body) => run(() => api(`/api/studio/membership/tiers/${t.id}`, { method: "PATCH", body }), "Đã lưu gói.")} />
            ) : (
              <motion.div key={t.id} {...listItem(i)}
                className={`flex flex-wrap items-start gap-3 rounded-lg border p-3 ${t.active ? "border-fg/10 bg-fg/[0.04]" : "border-dashed border-fg/15 opacity-70"}`}>
                <i className="fa-solid fa-crown mt-1 text-amber-500"></i>
                <div className="min-w-0 flex-1">
                  <p className="font-semibold text-fg">
                    {t.name} <span className="ml-1 text-sm font-normal text-fg-3">{formatVnd(t.price)}/tháng</span>
                    {!t.active && <span className="ml-2 rounded-full bg-fg/10 px-2 py-0.5 text-[11px] font-semibold text-fg-3">Đã ẩn</span>}
                  </p>
                  {t.perks && <p className="mt-0.5 whitespace-pre-line text-xs text-fg-3">{t.perks}</p>}
                </div>
                <div className="flex gap-1">
                  <button type="button" disabled={busy} onClick={() => setEditing(t.id)} title="Sửa"
                    className="rounded-full p-2 text-fg-3 hover:bg-fg/10 hover:text-fg"><i className="fa-solid fa-pen"></i></button>
                  <button type="button" disabled={busy} title={t.active ? "Ẩn (ngừng bán)" : "Bán lại"}
                    onClick={() => runWithNotice(() => api(`/api/studio/membership/tiers/${t.id}`, { method: "PATCH", body: { active: !t.active } }),
                      t.active ? "Đã ẩn gói." : "Đã mở bán lại.")}
                    className="rounded-full p-2 text-fg-3 hover:bg-fg/10 hover:text-fg"><i className={`fa-solid ${t.active ? "fa-eye-slash" : "fa-eye"}`}></i></button>
                  <button type="button" disabled={busy} onClick={() => remove(t)} title="Xoá"
                    className="rounded-full p-2 text-red-500 hover:bg-red-500/10"><i className="fa-solid fa-trash"></i></button>
                </div>
              </motion.div>
            )
          )}
        </div>
      )}
    </section>
  );
}

/* ---------------- Trang ---------------- */

export default function Monetization() {
  const [revenue, setRevenue] = useState(null);
  const [members, setMembers] = useState(null);
  const [authError, setAuthError] = useState(false);
  const [error, setError] = useState("");

  const load = useCallback(async () => {
    try {
      const [r, m] = await Promise.all([api("/api/studio/revenue"), api("/api/studio/membership/members")]);
      if (r.status === 401 || r.status === 403) return setAuthError(true);
      if (!r.ok) return setError(r.data.message || "Không tải được doanh thu.");
      setError("");
      setRevenue(r.data);
      if (m.ok) setMembers(m.data.members);
    } catch {
      setError("Không kết nối được tới máy chủ.");
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  if (authError) {
    return (
      <div className="mx-auto max-w-md rounded-lg border border-fg/10 bg-fg/[0.05] p-8 text-center">
        <i className="fa-solid fa-sack-dollar mb-3 text-3xl text-red-500"></i>
        <p className="text-sm text-fg-3">Đăng nhập để quản lý doanh thu kênh.</p>
        <Link to="/login" className="mt-4 inline-block rounded-full bg-red-500 px-5 py-2 text-sm font-semibold text-white hover:bg-red-600">Đăng nhập</Link>
      </div>
    );
  }

  const s = revenue?.summary;
  return (
    <div className="space-y-5">
      <header>
        <Link to="/studio" className="text-xs font-semibold text-fg-3 hover:text-fg"><i className="fa-solid fa-arrow-left mr-1"></i>Studio</Link>
        <h1 className="mt-1 flex items-center gap-2 text-2xl font-bold text-fg">
          <i className="fa-solid fa-sack-dollar text-red-500"></i>Kiếm tiền
        </h1>
        <p className="mt-0.5 text-sm text-fg-3">
          Hội viên kênh và Super Thanks. Nền tảng giữ {revenue?.platformFeePercent ?? 30}% phí, phần còn lại là của bạn.
        </p>
      </header>

      <Notice status={error ? { error: true, text: error } : null} />

      {!s ? (
        <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">{[0, 1, 2, 3].map((i) => <div key={i} className="h-24 animate-pulse rounded-lg bg-fg/[0.06]" />)}</div>
      ) : (
        <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
          <Card icon="fa-coins" label="Tổng doanh thu" value={formatVnd(s.gross)} sub={`${s.orders} giao dịch`} />
          <Card icon="fa-wallet" label="Thực nhận" value={formatVnd(s.net)} sub={`Sau ${revenue.platformFeePercent}% phí nền tảng`} />
          <Card icon="fa-crown" label="Hội viên đang hoạt động" value={s.activeMembers} sub={`Doanh thu ${formatVnd(s.membership)}`} />
          <Card icon="fa-heart" label="Super Thanks" value={formatVnd(s.superThanks)} sub={`${s.superThanksCount} lượt tặng`} />
        </div>
      )}

      {revenue && <RevenueChart monthly={revenue.monthly} />}

      <div className="grid gap-5 lg:grid-cols-[minmax(0,1.2fr)_minmax(0,1fr)]">
        <TierManager onChanged={load} />

        <section className="space-y-2">
          <h2 className="font-semibold text-fg">Hội viên ({members?.length ?? 0})</h2>
          {!members ? (
            <div className="h-24 animate-pulse rounded-lg bg-fg/[0.06]" />
          ) : members.length === 0 ? (
            <p className="rounded-lg border border-dashed border-fg/15 p-6 text-center text-sm text-fg-3">Chưa có hội viên nào.</p>
          ) : (
            <div className="max-h-80 space-y-1 overflow-y-auto pr-1">
              {members.map((m) => (
                <Link key={m.userId} to={`/user/${m.userId}`} className="flex items-center gap-2.5 rounded-lg p-2 hover:bg-fg/[0.06]">
                  <img src={m.avatar || "/default-avatar.png"} alt="" className="h-8 w-8 rounded-full object-cover" />
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-sm font-semibold text-fg">{m.username || "Người dùng"}</p>
                    <p className="text-xs text-fg-3">{m.tierName} · đến {fmtDate(m.expiresAt)}</p>
                  </div>
                </Link>
              ))}
            </div>
          )}
        </section>
      </div>

      <section>
        <h2 className="mb-2 font-semibold text-fg">Giao dịch gần đây</h2>
        {!revenue ? null : revenue.recent.length === 0 ? (
          <p className="rounded-lg border border-dashed border-fg/15 p-6 text-center text-sm text-fg-3">Chưa có giao dịch nào.</p>
        ) : (
          <div className="overflow-x-auto rounded-lg border border-fg/10">
            <table className="w-full min-w-[600px] text-left text-sm">
              <thead className="bg-fg/[0.05] text-xs text-fg-3">
                <tr>
                  <th className="px-3 py-2 font-medium">Thời gian</th>
                  <th className="px-3 py-2 font-medium">Người mua</th>
                  <th className="px-3 py-2 font-medium">Nội dung</th>
                  <th className="px-3 py-2 font-medium">Cổng</th>
                  <th className="px-3 py-2 text-right font-medium">Số tiền</th>
                </tr>
              </thead>
              <tbody>
                {revenue.recent.map((o) => (
                  <tr key={o.id} className="border-t border-fg/10">
                    <td className="whitespace-nowrap px-3 py-2 text-fg-3">{fmtDateTime(o.paidAt)}</td>
                    <td className="px-3 py-2 text-fg">{o.buyerName || "—"}</td>
                    <td className="px-3 py-2 text-fg-2">
                      {o.type === "membership" ? (
                        <><i className="fa-solid fa-crown mr-1.5 text-amber-500"></i>{o.tierName} · {o.months} tháng</>
                      ) : (
                        <><i className="fa-solid fa-heart mr-1.5 text-pink-500"></i>{o.videoTitle}{o.message ? ` · “${o.message}”` : ""}</>
                      )}
                    </td>
                    <td className="px-3 py-2 text-fg-2">{PROVIDER_LABEL[o.provider] || o.provider}</td>
                    <td className="whitespace-nowrap px-3 py-2 text-right font-semibold text-fg">{formatVnd(o.amount)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
}
