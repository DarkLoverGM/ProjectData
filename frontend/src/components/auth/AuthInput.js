import { useRef, useState } from "react";

const iconBtn =
  "absolute top-1/2 -translate-y-1/2 text-fg-3 transition hover:text-fg peer-placeholder-shown:hidden";

/**
 * Input không điều khiển cho các trang auth, dùng với register() của react-hook-form:
 * <AuthInput {...register("email", rules)} error={errors.email?.message} />
 * Gạch đỏ khi focus và ẩn nút xoá/hiện mật khẩu khi ô trống đều làm bằng CSS
 * (peer-focus / peer-placeholder-shown) nên gõ phím không re-render.
 * Cần có `placeholder` để peer-placeholder-shown hoạt động.
 */
export default function AuthInput({ ref, type = "text", clearable = true, error, className = "mt-4", inputClassName = "", ...props }) {
  const inputRef = useRef(null);
  // State cục bộ: bấm con mắt chỉ re-render ô này, không re-render cả form
  const [visible, setVisible] = useState(false);
  const isPassword = type === "password";

  // Gộp ref của register() với ref nội bộ dùng cho nút xoá
  const setRef = (el) => {
    inputRef.current = el;
    if (typeof ref === "function") ref(el);
    else if (ref) ref.current = el;
  };

  return (
    <div className={className}>
      <div className="relative">
        <input
          ref={setRef}
          type={isPassword && visible ? "text" : type}
          aria-invalid={!!error}
          className={`peer w-full rounded-lg border border-fg/10 bg-fg/[0.06] p-3 text-fg outline-none transition placeholder:text-fg-4 focus:border-red-400/60 focus:bg-fg/[0.09] ${error ? "border-red-400/60" : ""} ${inputClassName}`}
          {...props}
        />
        <span className="absolute left-0 bottom-0 h-[2px] w-full origin-left scale-x-0 transform bg-red-500 transition-transform duration-300 peer-focus:scale-x-100" />

        {clearable && (
          <button
            type="button"
            className={`${iconBtn} right-3`}
            onClick={() => {
              inputRef.current.value = "";
              // Báo cho react-hook-form biết ô đã trống (register lắng nghe onChange)
              props.onChange?.({ target: inputRef.current, type: "change" });
              inputRef.current.focus();
            }}
          >
            <i className="fa-solid fa-xmark"></i>
          </button>
        )}

        {isPassword && (
          <button type="button" className={`${iconBtn} right-10`} onClick={() => setVisible((v) => !v)}>
            <i className={`fa-solid ${visible ? "fa-eye-slash" : "fa-eye"}`}></i>
          </button>
        )}
      </div>
      {error && <p className="mt-1 pl-1 text-xs text-red-600 dark-mode:text-red-300">{error}</p>}
    </div>
  );
}
