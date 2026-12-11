import { useState, useEffect, useCallback } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import AvatarPicker from '../components/user/AvatarPicker';
import BannerPicker from '../components/user/BannerPicker';
import UserAvatar from '../components/user/UserAvatar';
import { emailRules, matches, required } from '../utils/validation';
import { AnimatePresence, motion } from 'motion/react';
import { swap } from '../utils/motion';

const API_URL = process.env.REACT_APP_API_URL || "";

const TABS = [
  { key: 'profile', label: 'Hồ sơ', icon: 'fa-user', desc: 'Ảnh, tên và email' },
  { key: 'security', label: 'Bảo mật', icon: 'fa-lock', desc: 'Đổi mật khẩu đăng nhập' },
];

const inputClass =
  'w-full rounded-lg border border-fg/10 bg-fg/[0.06] p-3 text-fg outline-none transition placeholder:text-fg-4 focus:border-red-400/60 focus:bg-fg/[0.09]';

function FieldError({ error }) {
  return error ? <span className="mt-1 block text-xs text-red-600 dark-mode:text-red-300">{error}</span> : null;
}

/* Ô nhập có nhãn (props còn lại lấy từ register()), mật khẩu thì có nút hiện/ẩn.
   Nút ẩn khi ô trống nhờ peer-placeholder-shown nên cần placeholder (mặc định " ") */
function Field({ label, type = 'text', placeholder = ' ', hint, error, ...inputProps }) {
  const [show, setShow] = useState(false);
  const isPassword = type === 'password';

  return (
    <label className="block">
      <span className="mb-1.5 block text-sm font-medium text-fg-2">{label}</span>
      <div className="relative">
        <input
          type={isPassword && show ? 'text' : type}
          placeholder={placeholder}
          aria-invalid={!!error}
          className={`peer ${inputClass} ${isPassword ? 'pr-11' : ''}`}
          {...inputProps}
        />
        {isPassword && (
          <button
            type="button"
            onClick={() => setShow((s) => !s)}
            className="absolute right-3 top-1/2 -translate-y-1/2 text-fg-3 transition hover:text-fg peer-placeholder-shown:hidden"
            aria-label={show ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
          >
            <i className={`fa-solid ${show ? 'fa-eye-slash' : 'fa-eye'}`}></i>
          </button>
        )}
      </div>
      {hint && <span className="mt-1 block text-xs text-fg-3">{hint}</span>}
      <FieldError error={error} />
    </label>
  );
}

/* Captcha dùng 1 lần: server bắt buộc với mọi lần cập nhật */
function CaptchaField({ svg, onRefresh, error, ...inputProps }) {
  return (
    <div>
      <span className="mb-1.5 block text-sm font-medium text-fg-2">Mã xác nhận</span>
      <div className="flex gap-2">
        <input
          type="text"
          placeholder="Nhập mã bên cạnh"
          autoComplete="off"
          aria-invalid={!!error}
          className={`${inputClass} min-w-0 flex-1`}
          {...inputProps}
        />
        <button
          type="button"
          dangerouslySetInnerHTML={{ __html: svg }}
          onClick={onRefresh}
          className="flex h-[50px] w-[120px] shrink-0 cursor-pointer items-center justify-center overflow-hidden rounded-lg border border-fg/10 bg-white transition hover:border-red-400/60"
          title="Bấm để đổi mã khác"
          aria-label="Đổi mã captcha khác"
        ></button>
      </div>
      <FieldError error={error} />
    </div>
  );
}

function Alert({ status }) {
  if (!status) return null;
  const ok = status.type === 'success';
  return (
    <div
      role={ok ? 'status' : 'alert'}
      className={`flex items-start gap-2 rounded-lg border p-3 text-sm ${
        ok
          ? 'border-emerald-400/30 bg-emerald-500/10 text-emerald-700 dark-mode:text-emerald-200'
          : 'border-red-400/30 bg-red-500/10 text-red-700 dark-mode:text-red-200'
      }`}
    >
      <i className={`fa-solid ${ok ? 'fa-circle-check' : 'fa-circle-exclamation'} mt-0.5`}></i>
      <span>{status.text}</span>
    </div>
  );
}

function Panel({ title, desc, children, onSubmit }) {
  return (
    <form
      onSubmit={onSubmit}
      noValidate
      className="rounded-lg border border-fg/10 bg-fg/[0.06] shadow-2xl shadow-black/20"
    >
      <div className="border-b border-fg/10 px-5 py-4 sm:px-6">
        <h2 className="text-lg font-bold text-fg">{title}</h2>
        <p className="mt-0.5 text-sm text-fg-3">{desc}</p>
      </div>
      <div className="space-y-5 px-5 py-5 sm:px-6">{children}</div>
    </form>
  );
}

function SubmitRow({ busy, disabled, label, onReset }) {
  return (
    <div className="flex flex-wrap items-center justify-end gap-2 border-t border-fg/10 pt-5">
      {onReset && (
        <button
          type="button"
          onClick={onReset}
          disabled={busy}
          className="rounded-full px-4 py-2 text-sm font-medium text-fg-2 transition hover:bg-fg/10 hover:text-fg disabled:opacity-50"
        >
          Hoàn tác
        </button>
      )}
      <button
        type="submit"
        disabled={busy || disabled}
        className="rounded-full bg-red-500 px-5 py-2 text-sm font-semibold text-white shadow-lg shadow-red-500/20 transition hover:bg-red-600 disabled:cursor-not-allowed disabled:opacity-50"
      >
        {busy ? 'Đang lưu...' : label}
      </button>
    </div>
  );
}

export default function EditProfileForm({ onUpdated }) {
  const [searchParams, setSearchParams] = useSearchParams();
  const tab = searchParams.get('tab') === 'security' ? 'security' : 'profile';

  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState('');

  // Mỗi tab một form; ảnh (avatar/banner) chọn qua picker riêng nên vẫn giữ ở state
  const profileForm = useForm({ defaultValues: { username: '', email: '', captcha: '' } });
  const passwordForm = useForm({ defaultValues: { oldPassword: '', newPassword: '', confirmPassword: '', captcha: '' } });
  const resetProfileForm = profileForm.reset;
  const [avatarFile, setAvatarFile] = useState(null);
  const [bannerFile, setBannerFile] = useState(null);

  const [captchaToken, setCaptchaToken] = useState('');
  const [captchaSvg, setCaptchaSvg] = useState('');

  const [status, setStatus] = useState(null); // { type: 'success' | 'error', text }

  const fetchCaptcha = useCallback(async () => {
    try {
      const res = await fetch(`${API_URL}/api/user/create-captcha`, { credentials: 'include' });
      const data = await res.json();
      setCaptchaSvg(data.data.svg);
      setCaptchaToken(data.token);
    } catch {
      setStatus({ type: 'error', text: 'Không thể tải CAPTCHA' });
    }
  }, []);

  useEffect(() => {
    fetch(`${API_URL}/api/user/userinfo`, { credentials: 'include' })
      .then((res) => (res.ok ? res.json() : null))
      .then((data) => {
        if (data?.id) {
          setUser(data);
          resetProfileForm({ username: data.username || '', email: data.email || '' });
        }
      })
      .catch(() => setLoadError('Lỗi kết nối server'))
      .finally(() => setLoading(false));
    fetchCaptcha();
  }, [fetchCaptcha, resetProfileForm]);

  const switchTab = (key) => {
    setStatus(null);
    setSearchParams(key === 'profile' ? {} : { tab: key }, { replace: true });
  };

  const profileDirty = !!user && (profileForm.formState.dirtyFields.username || profileForm.formState.dirtyFields.email || !!avatarFile || !!bannerFile);

  const resetProfile = () => {
    resetProfileForm();
    setAvatarFile(null);
    setBannerFile(null);
    setStatus(null);
  };

  // Gửi lên /api/user/update (multipart để kèm avatar). Server chỉ đổi những field được gửi.
  // `form`: useForm của tab đang gửi, để xoá ô captcha sau khi dùng
  const submit = async (fields, captcha, form) => {
    const body = new FormData();
    Object.entries(fields).forEach(([k, v]) => v && body.append(k, v));
    body.append('captcha', captcha);
    body.append('captchaToken', captchaToken);

    setStatus(null);
    try {
      const res = await fetch(`${API_URL}/api/user/update`, {
        method: 'POST',
        credentials: 'include',
        body,
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setStatus({ type: 'error', text: data.message || data.error || 'Cập nhật thất bại' });
        return null;
      }
      return data;
    } catch {
      setStatus({ type: 'error', text: 'Lỗi kết nối đến server' });
      return null;
    } finally {
      // captcha chỉ dùng được 1 lần
      form.setValue('captcha', '');
      fetchCaptcha();
    }
  };

  const handleProfileSubmit = async (values) => {
    const username = values.username.trim();
    const email = values.email.trim();

    const data = await submit({
      username: username !== user.username ? username : '',
      email: email !== user.email ? email : '',
      avatar: avatarFile,
      banner: bannerFile,
    }, values.captcha, profileForm);
    if (!data) return;

    setUser((prev) => ({
      ...prev,
      username,
      email,
      avatar: data.avatar || prev.avatar,
      banner: data.banner || prev.banner,
    }));
    resetProfileForm({ username, email });
    setAvatarFile(null);
    setBannerFile(null);
    setStatus({ type: 'success', text: 'Đã lưu hồ sơ' });
    onUpdated?.(); // để header lấy lại tên/avatar mới
  };

  const handlePasswordSubmit = async ({ oldPassword, newPassword, captcha }) => {
    const data = await submit({ oldPassword, newPassword }, captcha, passwordForm);
    if (!data) return;

    passwordForm.reset();
    setStatus({ type: 'success', text: 'Đã đổi mật khẩu' });
  };

  const { register: profileField, formState: { errors: profileErrors } } = profileForm;
  const { register: passwordField, formState: { errors: passwordErrors } } = passwordForm;
  const captchaRules = required('Vui lòng nhập mã xác nhận');

  if (loading)
    return (
      <div className="flex min-h-[70vh] flex-col items-center justify-center gap-3">
        <div className="h-11 w-11 animate-spin rounded-full border-4 border-fg/20 border-t-red-500"></div>
        <p className="text-sm text-fg-2">Đang tải...</p>
      </div>
    );

  if (!user)
    return (
      <div className="flex min-h-[70vh] items-center justify-center">
        <div className="rounded-lg border border-fg/10 bg-fg/[0.06] p-6 text-center">
          <p className="text-lg text-fg-2">{loadError || 'Bạn chưa đăng nhập.'}</p>
          {!loadError && (
            <Link
              to="/login"
              className="mt-4 inline-block rounded-full bg-red-500 px-5 py-2 text-sm font-semibold text-white transition hover:bg-red-600"
            >
              Đăng nhập
            </Link>
          )}
        </div>
      </div>
    );

  const captchaProps = { svg: captchaSvg, onRefresh: fetchCaptcha };

  return (
    <div className="mx-auto w-full max-w-[960px] py-4">
      <div className="mb-5">
        <p className="text-xs font-semibold uppercase tracking-[0.18em] text-red-600 dark-mode:text-red-300">Tài khoản</p>
        <h1 className="mt-1 text-2xl font-bold text-fg">Cài đặt tài khoản</h1>
      </div>

      <div className="grid gap-5 lg:grid-cols-[260px_minmax(0,1fr)]">
        {/* Thẻ tóm tắt + chọn tab */}
        <aside className="space-y-3 lg:sticky lg:top-24 lg:self-start">
          <div className="flex items-center gap-3 rounded-lg border border-fg/10 bg-fg/[0.06] p-4">
            <UserAvatar src={user.avatar} name={user.username} size="h-14 w-14" text="text-xl" />
            <div className="min-w-0">
              <p className="truncate font-semibold text-fg">{user.username}</p>
              <p className="truncate text-xs text-fg-3">{user.email}</p>
              <Link
                to={`/user/${user.id}`}
                className="mt-1 inline-block text-xs font-medium text-red-600 transition hover:underline dark-mode:text-red-300"
              >
                Xem trang cá nhân
              </Link>
            </div>
          </div>

          <nav className="grid grid-cols-2 gap-1 rounded-lg border border-fg/10 bg-fg/[0.06] p-1 lg:grid-cols-1" aria-label="Mục cài đặt">
            {TABS.map((t) => {
              const active = tab === t.key;
              return (
                <button
                  key={t.key}
                  type="button"
                  onClick={() => switchTab(t.key)}
                  aria-current={active ? 'page' : undefined}
                  className={`relative flex items-center gap-3 rounded-md px-3 py-2.5 text-left text-sm transition ${
                    active ? 'text-white' : 'text-fg-2 hover:bg-fg/10 hover:text-fg'
                  }`}
                >
                  {/* Nền đỏ trượt sang tab được chọn */}
                  {active && (
                    <motion.span layoutId="settings-tab" className="absolute inset-0 rounded-md bg-red-500 shadow-lg shadow-red-500/20" />
                  )}
                  <i className={`fa-solid ${t.icon} relative w-4 text-center`}></i>
                  <span className="relative min-w-0">
                    <span className="block font-medium">{t.label}</span>
                    <span className={`hidden text-xs lg:block ${active ? 'text-white/80' : 'text-fg-3'}`}>{t.desc}</span>
                  </span>
                </button>
              );
            })}
          </nav>
        </aside>

        <AnimatePresence mode="wait" initial={false}>
        <motion.div key={tab} {...swap} className="min-w-0">
        {tab === 'profile' ? (
          <Panel title="Hồ sơ" desc="Thông tin hiển thị với người khác trên trang cá nhân và bình luận." onSubmit={profileForm.handleSubmit(handleProfileSubmit)}>
            <BannerPicker
              file={bannerFile}
              currentSrc={user.banner}
              onChange={(file) => { setStatus(null); setBannerFile(file); }}
              onError={(text) => setStatus({ type: 'error', text })}
            />
            <AvatarPicker
              file={avatarFile}
              currentSrc={user.avatar}
              name={profileForm.watch('username') || user.username}
              onChange={(file) => { setStatus(null); setAvatarFile(file); }}
              onError={(text) => setStatus({ type: 'error', text })}
            />
            <div className="grid gap-4 sm:grid-cols-2">
              <Field
                label="Tên người dùng"
                autoComplete="username"
                error={profileErrors.username?.message}
                {...profileField('username', required('Tên không được để trống'))}
              />
              <Field label="Email" type="email" autoComplete="email" error={profileErrors.email?.message} {...profileField('email', emailRules)} />
            </div>
            {profileDirty && (
              <CaptchaField {...captchaProps} error={profileErrors.captcha?.message} {...profileField('captcha', captchaRules)} />
            )}
            <Alert status={status} />
            <SubmitRow busy={profileForm.formState.isSubmitting} disabled={!profileDirty} label="Lưu thay đổi" onReset={profileDirty ? resetProfile : null} />
          </Panel>
        ) : (
          <Panel title="Đổi mật khẩu" desc="Nhập mật khẩu hiện tại để xác nhận đây là bạn." onSubmit={passwordForm.handleSubmit(handlePasswordSubmit)}>
            <Field
              label="Mật khẩu hiện tại"
              type="password"
              autoComplete="current-password"
              error={passwordErrors.oldPassword?.message}
              {...passwordField('oldPassword', required('Vui lòng nhập mật khẩu hiện tại'))}
            />
            <div className="grid gap-4 sm:grid-cols-2">
              <Field
                label="Mật khẩu mới"
                type="password"
                autoComplete="new-password"
                error={passwordErrors.newPassword?.message}
                {...passwordField('newPassword', {
                  validate: (v, values) =>
                    !v.trim() ? 'Vui lòng nhập mật khẩu mới'
                    : v === values.oldPassword ? 'Mật khẩu mới phải khác mật khẩu hiện tại'
                    : true,
                })}
              />
              <Field
                label="Nhập lại mật khẩu mới"
                type="password"
                autoComplete="new-password"
                error={passwordErrors.confirmPassword?.message}
                {...passwordField('confirmPassword', matches('newPassword', 'Mật khẩu xác nhận không khớp'))}
              />
            </div>
            <p className="text-xs text-fg-3">
              Quên mật khẩu hiện tại?{' '}
              <Link to="/login/forgot" className="font-medium text-red-600 hover:underline dark-mode:text-red-300">
                Đặt lại qua email
              </Link>
            </p>
            <CaptchaField {...captchaProps} error={passwordErrors.captcha?.message} {...passwordField('captcha', captchaRules)} />
            <Alert status={status} />
            <SubmitRow busy={passwordForm.formState.isSubmitting} label="Đổi mật khẩu" />
          </Panel>
        )}
        </motion.div>
        </AnimatePresence>
      </div>
    </div>
  );
}
