import React, { useState } from "react";
import { useNavigate } from "react-router-dom";
import Modal from "../ui/Modal";
import ProviderPicker, { firstEnabled } from "./ProviderPicker";
import { checkout, formatVnd, loadPaymentConfig } from "../../utils/payment";

/** Nút Super Thanks dưới video: tặng tiền cho người đăng, kèm bình luận nổi bật */
export default function SuperThanksButton({ videoId, user, uploaderId }) {
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const [config, setConfig] = useState(null);
  const [amount, setAmount] = useState(20000);
  const [custom, setCustom] = useState("");
  const [message, setMessage] = useState("");
  const [provider, setProvider] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  // Không tự tặng cho video của mình
  if (user && String(user.id) === String(uploaderId)) return null;

  const openDialog = async () => {
    if (!user) return navigate("/login");
    setError("");
    try {
      const cfg = config || (await loadPaymentConfig());
      setConfig(cfg);
      setProvider((p) => p || firstEnabled(cfg.providers));
      setOpen(true);
    } catch (err) {
      setError(err.message);
    }
  };

  const value = custom ? Number(custom) : amount;
  const limits = config?.superThanks;

  const validate = () => {
    if (!limits) return "Chưa tải xong cấu hình.";
    if (!Number.isInteger(value) || value < limits.min || value > limits.max) {
      return `Số tiền từ ${formatVnd(limits.min)} đến ${formatVnd(limits.max)}.`;
    }
    if (value % 1000 !== 0) return "Số tiền phải là bội số của 1.000đ.";
    if (message.trim().length > limits.messageMax) return `Lời nhắn tối đa ${limits.messageMax} ký tự.`;
    if (!provider) return "Hãy chọn phương thức thanh toán.";
    return null;
  };

  const pay = async () => {
    const invalid = validate();
    if (invalid) return setError(invalid);
    setBusy(true);
    setError("");
    const err = await checkout({ type: "super_thanks", provider, videoId, amount: value, message: message.trim() });
    if (err) {
      setError(err);
      setBusy(false);
    }
  };

  return (
    <>
      <button
        type="button"
        onClick={openDialog}
        title="Gửi Super Thanks cho người đăng"
        className="flex items-center gap-1.5 rounded-full border border-fg/10 bg-fg/[0.05] dark-mode:bg-black/25 px-3 py-1.5 text-xs font-semibold text-fg-2 transition-all duration-200 hover:bg-fg/10 hover:text-fg"
      >
        <i className="fa-solid fa-heart text-sm text-pink-500"></i>
        <span>Super Thanks</span>
      </button>
      {error && !open && <span className="text-xs text-red-600 dark-mode:text-red-300">{error}</span>}

      <Modal
        modal={open}
        onClose={() => !busy && setOpen(false)}
        header="Super Thanks"
        body={
          limits && (
            <div className="space-y-4 text-left text-sm">
              <p className="text-xs text-fg-3">
                Ủng hộ người đăng video. Lời nhắn của bạn sẽ hiện nổi bật trong phần bình luận.
              </p>
              <div className="grid grid-cols-3 gap-1.5">
                {limits.presets.map((p) => (
                  <button
                    key={p}
                    type="button"
                    disabled={busy}
                    onClick={() => {
                      setAmount(p);
                      setCustom("");
                    }}
                    className={`rounded-lg border py-2 text-xs font-semibold transition ${
                      !custom && amount === p ? "border-pink-400/70 bg-pink-500/10 text-fg" : "border-fg/10 bg-fg/[0.04] text-fg-2 hover:bg-fg/[0.08]"
                    }`}
                  >
                    {formatVnd(p)}
                  </button>
                ))}
              </div>
              <label className="block space-y-1">
                <span className="text-xs text-fg-3">Hoặc nhập số khác (đồng)</span>
                <input
                  type="number"
                  inputMode="numeric"
                  min={limits.min}
                  max={limits.max}
                  step={1000}
                  value={custom}
                  disabled={busy}
                  onChange={(e) => setCustom(e.target.value.replace(/\D/g, ""))}
                  placeholder={`${limits.min} - ${limits.max}`}
                  className="w-full rounded-lg border border-fg/10 bg-fg/[0.06] p-2.5 text-fg outline-none placeholder:text-fg-4 focus:border-red-400/60"
                />
              </label>
              <label className="block space-y-1">
                <span className="flex justify-between text-xs text-fg-3">
                  Lời nhắn (tuỳ chọn) <span>{message.length}/{limits.messageMax}</span>
                </span>
                <textarea
                  value={message}
                  maxLength={limits.messageMax}
                  disabled={busy}
                  onChange={(e) => setMessage(e.target.value)}
                  rows={2}
                  placeholder="Cảm ơn bạn vì video này!"
                  className="w-full resize-none rounded-lg border border-fg/10 bg-fg/[0.06] p-2.5 text-fg outline-none placeholder:text-fg-4 focus:border-red-400/60"
                />
              </label>
              <div>
                <p className="mb-1.5 font-medium text-fg">Thanh toán qua</p>
                <ProviderPicker providers={config.providers} value={provider} onChange={setProvider} disabled={busy} />
              </div>
              {error && <p className="text-xs text-red-600 dark-mode:text-red-300">{error}</p>}
              <button
                type="button"
                onClick={pay}
                disabled={busy}
                className="w-full rounded-full bg-pink-500 py-2.5 text-sm font-semibold text-white shadow-lg shadow-pink-500/20 transition hover:bg-pink-600 disabled:opacity-50"
              >
                {busy ? "Đang chuyển tới cổng thanh toán..." : `Gửi ${formatVnd(value || 0)}`}
              </button>
            </div>
          )
        }
      />
    </>
  );
}
