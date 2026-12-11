import React, { useState } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import AvatarPicker from '../../components/user/AvatarPicker';
import AuthInput from '../../components/auth/AuthInput';
import CaptchaField from '../../components/auth/CaptchaField';
import CooldownButton from '../../components/auth/CooldownButton';
import StatusMessage from '../../components/auth/StatusMessage';
import useCaptcha from '../../hooks/useCaptcha';
import { emailRules, matches, required } from '../../utils/validation';
const API_URL = process.env.REACT_APP_API_URL || "";

// Thông báo dưới form: { type, text }
const fail = (text) => ({ type: 'error', text: `❌ ${text}` });
const ok = (text) => ({ type: 'success', text: `✅ ${text}` });

const Register = () => {
  const navigate = useNavigate();
  const captcha = useCaptcha();
  const {
    register, handleSubmit, trigger, getValues, setValue, setError, reset,
    formState: { errors, isSubmitting },
  } = useForm();
  // AvatarPicker là component điều khiển (dùng chung với ChangeInfo), chỉ re-render khi chọn ảnh.
  // `error`: lỗi định dạng/dung lượng ảnh, hiện thay cho thông báo của form
  const [avatar, setAvatar] = useState({ file: null, error: null });
  const [status, setStatus] = useState(null);
  const [sending, setSending] = useState(false);
  const [until, setUntil] = useState(0); // mốc hết chờ gửi lại mã

  // Gửi mã xác minh tới email (cần nhập captcha trước để chống spam)
  const sendCode = async () => {
    if (!(await trigger('email'))) return;
    const { email, captcha: captchaInput } = getValues();
    if (!captchaInput) {
      setError('captcha', { message: 'Vui lòng nhập CAPTCHA trước khi gửi mã' }, { shouldFocus: true });
      return;
    }

    setSending(true);
    try {
      const res = await fetch(`${API_URL}/api/user/register/send-code`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ email, captchaToken: captcha.tokenRef.current, captchaInput })
      });
      const data = await res.json().catch(() => ({}));

      // Captcha dùng 1 lần -> luôn lấy mã mới
      setValue('captcha', '');
      captcha.refresh();

      if (!res.ok) {
        if (data.retryAfter) setUntil(Date.now() + data.retryAfter * 1000);
        return setStatus(fail(data.message || 'Không gửi được mã xác minh'));
      }
      setUntil(Date.now() + 60_000);
      setStatus(ok(`Đã gửi mã xác minh tới ${email}, kiểm tra hộp thư (cả mục Spam)`));
    } catch (err) {
      console.log(err);
      setStatus(fail('Không thể kết nối tới server, vui lòng thử lại'));
    } finally {
      setSending(false);
    }
  };

  const onSubmit = async (values) => {
    setAvatar((a) => ({ ...a, error: null }));

    // multipart để gửi kèm avatar (không bắt buộc), không tự set Content-Type để trình duyệt thêm boundary
    const body = new FormData();
    for (const key of ['username', 'email', 'password', 'code']) body.append(key, values[key]);
    if (avatar.file) body.append('avatar', avatar.file);

    try {
      const res = await fetch(`${API_URL}/api/user/register`, {
        method: 'POST',
        body
      });

      const data = await res.json().catch(() => ({}));
      if (!res.ok) return setStatus(fail(data.error || data.message || 'Đăng ký thất bại'));

      reset();
      setAvatar({ file: null, error: null });
      setTimeout(() => { navigate('/login'); }, 3000);
      setStatus(ok("Đăng ký thành công! Waiting for redirect in 3s..."));
    } catch (err) {
      console.log(err)
      setStatus(fail('Không thể kết nối tới server, vui lòng thử lại'));
    }
  };

  // Chỉ cho gõ số vào ô mã xác minh
  const codeField = register('code', {
    ...required('Vui lòng nhập mã xác minh'),
    pattern: { value: /^\d{6}$/, message: 'Mã xác minh gồm 6 chữ số' },
  });
  const pending = isSubmitting || sending;

  return (
    <>
                  <div className="mb-5 text-center">
                    <p className="text-xs font-semibold uppercase tracking-[0.18em] text-red-600 dark-mode:text-red-300">Create account</p>
                    <h2 className="mt-1 text-2xl font-bold text-fg">Đăng ký tài khoản</h2>
                  </div>
                  <form onSubmit={handleSubmit(onSubmit)} noValidate>
                    <AvatarPicker
                      file={avatar.file}
                      onChange={(file) => setAvatar({ file, error: null })}
                      onError={(msg) => setAvatar((a) => ({ ...a, error: msg }))}
                    />
                    <AuthInput placeholder="Username..." error={errors.username?.message} {...register('username', required('Vui lòng nhập username'))} />
                    <AuthInput type="email" placeholder="Email..." error={errors.email?.message} {...register('email', emailRules)} />
                    <AuthInput type="password" placeholder="Password..." error={errors.password?.message} {...register('password', required('Vui lòng nhập mật khẩu'))} />
                    <AuthInput
                      type="password"
                      placeholder="Confirm Password..."
                      error={errors.confirmPassword?.message}
                      {...register('confirmPassword', matches('password', 'Mật khẩu không khớp'))}
                    />

                    <CaptchaField captcha={captcha} placeholder="Captcha (để gửi mã)..." error={errors.captcha?.message} {...register('captcha')} />

                    {/* Mã xác minh gửi về email */}
                    <div className="mt-4 flex items-start gap-2">
                      <AuthInput
                        inputMode="numeric"
                        autoComplete="one-time-code"
                        maxLength={6}
                        placeholder="Mã xác minh email..."
                        clearable={false}
                        className="flex-1"
                        inputClassName="tracking-[0.3em] placeholder:tracking-normal"
                        error={errors.code?.message}
                        {...codeField}
                        onChange={(e) => {
                          e.target.value = e.target.value.replace(/\D/g, '');
                          return codeField.onChange(e);
                        }}
                      />
                      <CooldownButton
                        until={until}
                        onClick={sendCode}
                        disabled={pending}
                        className="h-[50px] w-[120px] shrink-0 rounded-lg border border-red-400/40 bg-red-500/10 text-sm font-semibold text-red-700 dark-mode:text-red-200 transition hover:bg-red-500/20 disabled:cursor-not-allowed disabled:opacity-60"
                      >
                        {(left) => sending ? 'Đang gửi...' : left > 0 ? `Gửi lại (${left}s)` : 'Gửi mã'}
                      </CooldownButton>
                    </div>

                    <button
                      type="submit"
                      className="mt-5 w-full rounded-full bg-red-500 p-3 text-center font-semibold text-white shadow-lg shadow-red-500/20 transition hover:bg-red-600 disabled:opacity-60"
                      disabled={pending}
                    >
                      {isSubmitting ? 'Đang đăng ký...' : 'Đăng ký'}
                    </button>
                  </form>
                  <p className="mt-4 text-center text-sm text-fg-2">
                    Đã có tài khoản?{' '}
                    <Link to="/login" className="font-semibold text-red-600 dark-mode:text-red-300 transition hover:text-fg dark-mode:hover:text-fg">
                      Đăng nhập tại đây
                    </Link>
                  </p>
                  <StatusMessage status={avatar.error ? fail(avatar.error) : status} />
    </>
  );
};

export default Register;
