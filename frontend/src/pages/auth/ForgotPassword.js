import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import AuthInput from '../../components/auth/AuthInput';
import CooldownButton from '../../components/auth/CooldownButton';
import StatusMessage from '../../components/auth/StatusMessage';
import { emailRules, required } from '../../utils/validation';
const API_URL = process.env.REACT_APP_API_URL || "";

// POST tới API, trả về { ok, data }
const post = async (path, body) => {
  try {
    const res = await fetch(`${API_URL}${path}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    });
    return { ok: res.ok, data: await res.json().catch(() => ({})) };
  } catch (err) {
    console.error(`Lỗi ${path}:`, err);
    return { ok: false, data: { message: 'Lỗi kết nối đến máy chủ' } };
  }
};

export default function ForgotPasswordForm() {
  const navigate = useNavigate();
  const { register, handleSubmit, trigger, getValues, formState: { errors, isSubmitting } } = useForm();
  const [resending, setResending] = useState(false);

  // { otpSent, until (mốc hết chờ gửi lại), type, text }
  const [state, setState] = useState({ otpSent: false, until: 0 });
  const fail = (data, fallback) => setState((prev) => ({ ...prev, type: 'error', text: data.message || fallback }));

  const onSubmit = async ({ email, otp }) => {
    if (!state.otpSent) {
      const { ok, data } = await post('/api/user/find-user', { email });
      if (!ok) return fail(data, 'Không thể gửi OTP');
      return setState({ otpSent: true, until: Date.now() + 60_000, type: 'success', text: data.message || 'Đã gửi OTP thành công' });
    }

    const { ok, data } = await post('/api/user/forgot-password/verify', { email, otp });
    if (!ok) return fail(data, 'Xác thực OTP thất bại');
    navigate('/login/reset', { state: { email } });
  };

  // Gửi lại chỉ cần email hợp lệ, không kiểm tra ô OTP
  const resend = async () => {
    if (!(await trigger('email'))) return;
    setResending(true);
    const { ok, data } = await post('/api/user/forgot-password/resend-otp', { email: getValues('email') });
    setResending(false);
    if (!ok) return fail(data, 'Không thể gửi OTP');
    setState((prev) => ({ ...prev, until: Date.now() + 60_000, type: 'success', text: data.message || 'Đã gửi lại OTP thành công' }));
  };

  const { otpSent } = state;
  const pending = isSubmitting || resending;

  return (
    <>
        <div className="mb-5 text-center">
          <p className="text-xs font-semibold uppercase tracking-[0.18em] text-red-600 dark-mode:text-red-300">Khôi phục</p>
          <h2 className="mt-1 text-2xl font-bold text-fg">Quên mật khẩu</h2>
          <p className="mt-2 text-sm text-fg-3">
            {otpSent
              ? 'Nhập mã OTP vừa được gửi tới email của bạn.'
              : 'Nhập email đã đăng ký để nhận mã OTP.'}
          </p>
        </div>

        <form onSubmit={handleSubmit(onSubmit)} noValidate className="flex flex-col gap-2">
          <AuthInput
            type="email"
            placeholder="Email..."
            autoComplete="email"
            clearable={false}
            className="mt-1"
            error={errors.email?.message}
            {...register('email', emailRules)}
          />

          {otpSent && (
            <div className='mt-2 grid grid-cols-[7fr_3fr] items-start gap-2'>
              <AuthInput
                placeholder="Nhập mã OTP"
                inputMode="numeric"
                clearable={false}
                className=""
                inputClassName="tracking-[0.2em] placeholder:tracking-normal"
                error={errors.otp?.message}
                {...register('otp', required('Vui lòng nhập mã OTP'))}
              />
              <CooldownButton
                until={state.until}
                onClick={resend}
                disabled={pending}
                className="flex w-full items-center justify-center gap-2 rounded-full border border-fg/10 bg-fg/[0.08] px-3 py-3 text-sm font-semibold text-fg transition hover:bg-fg/[0.14] disabled:opacity-50"
              >
                {(left) => resending ? (
                  <>
                    <span className="h-4 w-4 animate-spin rounded-full border-2 border-fg/30 border-t-red-400"></span>
                    <span>Pending...</span>
                  </>
                ) : left ? `Wait ${left}s` : 'Resend'}
              </CooldownButton>
            </div>
          )}

          <button
            type="submit"
            disabled={pending}
            className="mt-4 w-full rounded-full bg-red-500 p-3 text-sm font-semibold text-white shadow-lg shadow-red-500/20 transition hover:bg-red-600 disabled:opacity-60"
          >
            {isSubmitting ? 'Đang xử lý...' : otpSent ? 'Xác nhận OTP' : 'Gửi OTP'}
          </button>
          <p className='text-md text-center'>You know password? <Link className='text-red-500 font-bold hover:text-black' to={"/login"}>Login here</Link></p>
          <StatusMessage status={state} className="mt-2" />
        </form>
    </>
  );
}
