import React from "react";

const ICONS = {
  momo: { icon: "fa-wallet", cls: "text-pink-600 dark-mode:text-pink-300" },
  vnpay: { icon: "fa-building-columns", cls: "text-sky-600 dark-mode:text-sky-300" },
};

/** Chọn cổng thanh toán; cổng chưa cấu hình key trên server thì bị khoá */
export default function ProviderPicker({ providers = [], value, onChange, disabled }) {
  return (
    <div className="grid gap-2" role="radiogroup" aria-label="Phương thức thanh toán">
      {providers.map((p) => {
        const meta = ICONS[p.id] || { icon: "fa-credit-card", cls: "text-fg-2" };
        const active = value === p.id;
        return (
          <button
            key={p.id}
            type="button"
            role="radio"
            aria-checked={active}
            disabled={disabled || !p.enabled}
            onClick={() => onChange(p.id)}
            className={`flex items-center gap-3 rounded-lg border px-3 py-2.5 text-left text-sm transition disabled:cursor-not-allowed disabled:opacity-50 ${
              active ? "border-red-400/60 bg-red-500/10 text-fg" : "border-fg/10 bg-fg/[0.04] text-fg-2 hover:bg-fg/[0.08]"
            }`}
          >
            <i className={`fa-solid ${meta.icon} w-5 text-center text-base ${meta.cls}`}></i>
            <span className="flex-1 font-medium">{p.label}</span>
            {!p.enabled ? (
              <span className="text-[11px] text-fg-4">Chưa cấu hình</span>
            ) : (
              <i className={`fa-${active ? "solid" : "regular"} fa-circle${active ? "-check" : ""} text-red-500`}></i>
            )}
          </button>
        );
      })}
    </div>
  );
}

/** Cổng đầu tiên dùng được, để chọn sẵn */
export const firstEnabled = (providers = []) => providers.find((p) => p.enabled)?.id || "";
