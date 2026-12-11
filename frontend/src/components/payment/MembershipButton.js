import React, { useCallback, useEffect, useRef, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import Modal from "../ui/Modal";
import ProviderPicker, { firstEnabled } from "./ProviderPicker";
import { api, checkout, fmtDate, formatVnd, loadPaymentConfig } from "../../utils/payment";

// Giống PaymentService.membershipAmount bên server (chỉ để hiển thị, server tự tính lại)
const priceFor = (monthly, months, discount) => Math.floor((monthly * months * (100 - discount)) / 100 / 1000) * 1000;

/**
 * Nút "Tham gia" hội viên của 1 kênh (trang xem video, trang profile).
 * Chủ kênh thấy link quản lý gói; kênh chưa có gói thì không hiện gì.
 * openSignal: đổi giá trị để mở hộp thoại từ bên ngoài (vd. video bị khoá -> "Tham gia để xem").
 */
export default function MembershipButton({ channelId, user, openSignal, onInfo, className = "" }) {
  const navigate = useNavigate();
  const [info, setInfo] = useState(null);
  const [config, setConfig] = useState(null);
  const [open, setOpen] = useState(false);
  const [tierId, setTierId] = useState("");
  const [months, setMonths] = useState(1);
  const [provider, setProvider] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  // Giữ callback mới nhất mà không làm load() chạy lại mỗi lần cha render
  const onInfoRef = useRef(onInfo);
  onInfoRef.current = onInfo;

  const load = useCallback(async () => {
    if (!channelId) return;
    const { ok, data } = await api(`/api/channels/${channelId}/membership`);
    if (ok) {
      setInfo(data);
      onInfoRef.current?.(data);
    }
  }, [channelId]);

  useEffect(() => {
    setInfo(null);
    load().catch(() => {});
  }, [load, user?.id]);

  const openDialog = useCallback(async () => {
    if (!user) return navigate("/login");
    setError("");
    try {
      const cfg = config || (await loadPaymentConfig());
      setConfig(cfg);
      setProvider((p) => p || firstEnabled(cfg.providers));
    } catch (err) {
      return setError(err.message);
    }
    // Đang là hội viên thì chọn sẵn gói hiện tại để gia hạn
    setTierId((id) => id || info?.membership?.tierId || info?.tiers?.[0]?.id || "");
    setOpen(true);
  }, [user, navigate, config, info]);

  useEffect(() => {
    if (openSignal) openDialog();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [openSignal]);

  if (!info) return null;
  if (info.isOwner) {
    return (
      <Link
        to="/studio/monetization"
        className={`flex items-center gap-1.5 rounded-full border border-fg/10 bg-fg/[0.05] px-3 py-1.5 text-xs font-semibold text-fg-2 transition hover:bg-fg/10 hover:text-fg ${className}`}
        title="Quản lý gói hội viên và doanh thu"
      >
        <i className="fa-solid fa-crown text-amber-500"></i>
        <span>{info.memberCount} hội viên</span>
      </Link>
    );
  }
  // Kênh chưa mở gói và mình cũng không phải hội viên (gói có thể đã bị ẩn) -> không hiện
  if (!info.tiers.length && !info.membership) return null;

  const tier = info.tiers.find((t) => t.id === tierId);
  const discount = config?.months.find((m) => m.months === months)?.discountPercent || 0;
  const total = tier ? priceFor(tier.price, months, discount) : 0;

  const pay = async () => {
    if (!tier) return setError("Hãy chọn 1 gói.");
    if (!provider) return setError("Hãy chọn phương thức thanh toán.");
    setBusy(true);
    setError("");
    const err = await checkout({ type: "membership", provider, tierId: tier.id, months });
    if (err) {
      setError(err);
      setBusy(false);
    }
  };

  const member = info.membership;
  return (
    <>
      <button
        type="button"
        onClick={openDialog}
        title={member ? `Hội viên đến ${fmtDate(member.expiresAt)}` : "Tham gia hội viên kênh"}
        className={`flex items-center gap-1.5 rounded-full px-3 py-1.5 text-xs font-semibold transition ${
          member
            ? "border border-amber-400/40 bg-amber-500/15 text-amber-700 hover:bg-amber-500/25 dark-mode:text-amber-200"
            : "bg-gradient-to-r from-amber-500 to-orange-500 text-white shadow-md shadow-amber-500/25 hover:brightness-110"
        } ${className}`}
      >
        <i className="fa-solid fa-crown text-sm"></i>
        <span>{member ? member.tierName || "Hội viên" : "Tham gia"}</span>
      </button>
      {error && !open && <span className="text-xs text-red-600 dark-mode:text-red-300">{error}</span>}

      <Modal
        modal={open}
        onClose={() => !busy && setOpen(false)}
        header="Hội viên kênh"
        body={
          <div className="space-y-4 text-left text-sm">
            {member && (
              <p className="rounded-lg border border-amber-400/30 bg-amber-500/10 px-3 py-2 text-xs text-amber-800 dark-mode:text-amber-200">
                Bạn đang là hội viên <strong>{member.tierName}</strong> đến <strong>{fmtDate(member.expiresAt)}</strong>.
                Mua thêm sẽ được cộng nối tiếp vào hạn hiện tại.
              </p>
            )}

            {info.tiers.length === 0 ? (
              <p className="text-fg-3">Kênh tạm ngừng bán gói hội viên.</p>
            ) : (
              <div className="space-y-2" role="radiogroup" aria-label="Gói hội viên">
                {info.tiers.map((t) => (
                  <button
                    key={t.id}
                    type="button"
                    role="radio"
                    aria-checked={tierId === t.id}
                    disabled={busy}
                    onClick={() => setTierId(t.id)}
                    className={`w-full rounded-lg border p-3 text-left transition ${
                      tierId === t.id ? "border-amber-400/70 bg-amber-500/10" : "border-fg/10 bg-fg/[0.04] hover:bg-fg/[0.08]"
                    }`}
                  >
                    <span className="flex items-center justify-between gap-2">
                      <span className="font-semibold text-fg">{t.name}</span>
                      <span className="whitespace-nowrap font-semibold text-amber-700 dark-mode:text-amber-300">
                        {formatVnd(t.price)}<span className="text-xs font-normal text-fg-3">/tháng</span>
                      </span>
                    </span>
                    {t.perks && <span className="mt-1 block whitespace-pre-line text-xs text-fg-3">{t.perks}</span>}
                  </button>
                ))}
              </div>
            )}

            {tier && config && (
              <>
                <div>
                  <p className="mb-1.5 font-medium text-fg">Thời hạn</p>
                  <div className="grid grid-cols-4 gap-1.5">
                    {config.months.map((m) => (
                      <button
                        key={m.months}
                        type="button"
                        disabled={busy}
                        onClick={() => setMonths(m.months)}
                        className={`rounded-lg border px-1 py-2 text-center text-xs font-semibold transition ${
                          months === m.months ? "border-red-400/60 bg-red-500/10 text-fg" : "border-fg/10 bg-fg/[0.04] text-fg-2 hover:bg-fg/[0.08]"
                        }`}
                      >
                        {m.months} tháng
                        {m.discountPercent > 0 && (
                          <span className="block text-[10px] font-medium text-emerald-600 dark-mode:text-emerald-300">-{m.discountPercent}%</span>
                        )}
                      </button>
                    ))}
                  </div>
                </div>

                <div>
                  <p className="mb-1.5 font-medium text-fg">Thanh toán qua</p>
                  <ProviderPicker providers={config.providers} value={provider} onChange={setProvider} disabled={busy} />
                </div>

                <div className="flex items-center justify-between rounded-lg bg-fg/[0.06] px-3 py-2">
                  <span className="text-fg-3">Tổng cộng</span>
                  <span className="text-lg font-bold text-fg">{formatVnd(total)}</span>
                </div>
              </>
            )}

            {error && <p className="text-xs text-red-600 dark-mode:text-red-300">{error}</p>}

            <button
              type="button"
              onClick={pay}
              disabled={busy || !tier || !provider}
              className="w-full rounded-full bg-red-500 py-2.5 text-sm font-semibold text-white shadow-lg shadow-red-500/20 transition hover:bg-red-600 disabled:opacity-50"
            >
              {busy ? "Đang chuyển tới cổng thanh toán..." : member ? "Gia hạn / đổi gói" : "Tham gia ngay"}
            </button>
          </div>
        }
      />
    </>
  );
}
