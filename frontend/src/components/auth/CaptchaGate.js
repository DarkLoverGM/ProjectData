import { useEffect, useState } from "react";
import { useForm } from "react-hook-form";
import Modal from "../ui/Modal";
import CaptchaField from "./CaptchaField";
import useCaptcha from "../../hooks/useCaptcha";
import { required } from "../../utils/validation";
import { finishCaptcha } from "../../utils/captchaGate";

const API_URL = process.env.REACT_APP_API_URL || "";

// Hộp captcha hiện khi request bị rate limit (src/utils/captchaGate.js). Đặt 1 lần ở AppRouter.
export default function CaptchaGate() {
  const [open, setOpen] = useState(false);

  useEffect(() => {
    const onRequired = () => setOpen(true);
    window.addEventListener("captcha:required", onRequired);
    return () => window.removeEventListener("captcha:required", onRequired);
  }, []);

  const close = (solved) => {
    setOpen(false);
    finishCaptcha(solved);
  };

  return (
    <Modal
      modal={open}
      type="error"
      onClose={() => close(false)}
      header="Xác nhận bạn không phải robot"
      // Chỉ mount form (và tạo captcha) khi hộp mở
      body={open && <CaptchaForm onSolved={() => close(true)} />}
    />
  );
}

function CaptchaForm({ onSolved }) {
  const captcha = useCaptcha();
  const { register, handleSubmit, setValue, setError, formState: { errors, isSubmitting } } = useForm();

  const onSubmit = async ({ captcha: userInput }) => {
    try {
      const res = await fetch(`${API_URL}/api/user/captcha/solve`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        credentials: "include",
        body: JSON.stringify({ captchaToken: captcha.tokenRef.current, userInput }),
      });
      if (res.ok) return onSolved();
      const data = await res.json().catch(() => ({}));
      setError("captcha", { message: data.error || "Captcha không đúng" });
    } catch {
      setError("captcha", { message: "Lỗi kết nối tới máy chủ" });
    }
    // Captcha dùng 1 lần -> sai thì lấy mã mới
    setValue("captcha", "");
    captcha.refresh();
  };

  return (
    <form onSubmit={handleSubmit(onSubmit)} className="text-left">
      <p className="text-sm text-fg-3">
        Bạn đang thao tác quá nhanh. Nhập mã bên dưới để tiếp tục.
      </p>
      <CaptchaField
        captcha={captcha}
        autoFocus
        error={errors.captcha?.message}
        {...register("captcha", required("Vui lòng nhập captcha"))}
      />
      <button
        type="submit"
        disabled={isSubmitting}
        className="mt-5 w-full rounded-full bg-red-500 p-3 text-sm font-semibold text-white shadow-lg shadow-red-500/20 transition hover:bg-red-600 disabled:opacity-60"
      >
        {isSubmitting ? "Đang kiểm tra..." : "Tiếp tục"}
      </button>
    </form>
  );
}
