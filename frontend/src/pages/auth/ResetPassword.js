import { useNavigate, useLocation } from "react-router-dom";
import { useEffect, useState } from "react";
import { useForm } from "react-hook-form";
import AuthInput from "../../components/auth/AuthInput";
import CaptchaField from "../../components/auth/CaptchaField";
import StatusMessage from "../../components/auth/StatusMessage";
import useCaptcha from "../../hooks/useCaptcha";
import { matches, required } from "../../utils/validation";

const API_URL = process.env.REACT_APP_API_URL || "";

const fail = (text) => ({ type: "error", text });

const safeJson = async (res) => {
  try {
    return await res.json();
  } catch {
    return { message: "Unexpected server error" };
  }
};

export default function ResetPasswordForm() {
  const navigate = useNavigate();
  const { state } = useLocation();
  const email = state?.email || "";
  const captcha = useCaptcha();
  const { register, handleSubmit, setValue, formState: { errors, isSubmitting } } = useForm();
  const [status, setStatus] = useState(null);

  useEffect(() => {
    if (!email) navigate("/login/forgot");
  }, [email, navigate]);

  const onSubmit = async ({ newPassword, confirmPassword, captcha: userInput }) => {
    try {
      // Verify captcha
      const verifyRes = await fetch(`${API_URL}/api/user/verify-captcha`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        credentials: "include",
        body: JSON.stringify({ captchaToken: captcha.tokenRef.current, userInput }),
      });
      const verifyData = await safeJson(verifyRes);
      if (!verifyRes.ok) return setStatus(fail(verifyData.message || "Captcha không đúng"));

      // Reset password
      const resetRes = await fetch(`${API_URL}/api/user/forgot-password/reset`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email, newPassword, confirmPassword }),
      });
      const resetData = await safeJson(resetRes);

      if (resetRes.ok) setTimeout(() => navigate("/login"), 2000);
      setStatus({ type: resetRes.ok ? "success" : "error", text: resetData.message });
    } catch {
      setStatus(fail("Lỗi kết nối tới máy chủ"));
    } finally {
      // Captcha dùng 1 lần -> luôn lấy mã mới
      setValue("captcha", "");
      captcha.refresh();
    }
  };

  return (
    <>
        <div className="mb-1 text-center">
          <p className="text-xs font-semibold uppercase tracking-[0.18em] text-red-600 dark-mode:text-red-300">Bảo mật</p>
          <h2 className="mt-1 text-2xl font-bold text-fg">Đặt lại mật khẩu</h2>
          {email && <p className="mt-2 text-sm text-fg-3">{email}</p>}
        </div>

        <form onSubmit={handleSubmit(onSubmit)} noValidate>
          <AuthInput
            type="password"
            placeholder="New Password..."
            autoFocus
            error={errors.newPassword?.message}
            {...register("newPassword", required("Vui lòng nhập mật khẩu mới"))}
          />
          <AuthInput
            type="password"
            placeholder="Confirm Password..."
            error={errors.confirmPassword?.message}
            {...register("confirmPassword", matches("newPassword", "Password không khớp"))}
          />

          <CaptchaField captcha={captcha} error={errors.captcha?.message} {...register("captcha", required("Vui lòng nhập captcha"))} />

          {/* Submit */}
          <button
            type="submit"
            disabled={isSubmitting}
            className="mt-5 w-full rounded-full bg-red-500 p-3 text-sm font-semibold text-white shadow-lg shadow-red-500/20 transition hover:bg-red-600 disabled:opacity-60"
          >
            {isSubmitting ? "Đang xử lý..." : "Xác nhận đổi mật khẩu"}
          </button>

          <StatusMessage status={status} />
        </form>
    </>
  );
}
