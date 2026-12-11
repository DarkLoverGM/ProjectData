import AuthInput from "./AuthInput";

// Ô nhập captcha + ảnh SVG (bấm để đổi mã). `captcha` lấy từ useCaptcha(), còn lại là props của register()
export default function CaptchaField({ captcha, placeholder = "Captcha...", ...props }) {
  return (
    <div className="mt-4 flex items-start gap-2">
      <AuthInput placeholder={placeholder} clearable={false} className="flex-1" autoComplete="off" {...props} />
      {/* Không có children: SVG do useCaptcha ghi thẳng vào nút qua ref */}
      <button
        type="button"
        ref={captcha.svgRef}
        onClick={captcha.refresh}
        title="Đổi mã khác"
        aria-label="Đổi mã captcha khác"
        className="flex h-[50px] w-[120px] shrink-0 cursor-pointer select-none items-center justify-center overflow-hidden rounded-lg border border-fg/10 bg-white transition hover:border-red-400/60"
      ></button>
    </div>
  );
}
