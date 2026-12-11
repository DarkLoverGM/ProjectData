import React, { useState } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { clearError, showError, showLogin, clearLogin } from '../../store/notificationSlice';
import { useDispatch, useSelector } from 'react-redux';
import Modal from '../../components/ui/Modal';
import { showSuccessAndWait } from '../../store/notificationActions';
import Tooltip from '../../components/ui/TooltipUpdate';
import AuthInput from '../../components/auth/AuthInput';
import { emailRules, required } from '../../utils/validation';
import { loginWithGoogle } from '../../utils/firebaseAuth';
const API_URL = process.env.REACT_APP_API_URL || "";

const Login = ({ onLoggedIn }) => {
  const navigate = useNavigate();
  const dispatch = useDispatch();
  const { login, error } = useSelector((state) => state.notifications);
  const { register, handleSubmit, formState: { errors, isSubmitting: loading } } = useForm();

  const [googleLoading, setGoogleLoading] = useState(false);

  // Popup Google của Firebase (utils/firebaseAuth.js), server ghi cookie giống đăng nhập bằng mật khẩu
  const onGoogleLogin = async () => {
    dispatch(clearError());
    setGoogleLoading(true);
    try {
      const result = await loginWithGoogle();
      if (result.cancelled) return;
      await showSuccessAndWait("Đăng nhập thành công!", showLogin);
      onLoggedIn?.();
      navigate('/main', { replace: true });
    } catch (err) {
      dispatch(showError(err.message));
    } finally {
      setGoogleLoading(false);
    }
  };

  // Lỗi từ server hiện qua Modal (redux), lỗi nhập liệu hiện dưới từng ô
  const onSubmit = async (values) => {
    dispatch(clearError());
    try {
      const response = await fetch(`${API_URL}/api/user/login`, {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(values),
      });

      const data = await response.json();
      if (!response.ok) throw new Error(data.error || data.message || 'Lỗi đăng nhập');
      await showSuccessAndWait("Đăng nhập thành công!",showLogin);
      // Router sẽ gọi lại /api/user/userinfo để lấy user ở đúng shape.
      onLoggedIn?.();
      navigate('/main', { replace: true });
    } catch (err) {
      dispatch(showError(err.message));
    }
  };

  return (
    <>
                <div className="mb-5 text-center">
                  <p className="text-xs font-semibold uppercase tracking-[0.18em] text-red-600 dark-mode:text-red-300">Welcome back</p>
                  <h2 className="mt-1 text-2xl font-bold text-fg">Đăng nhập</h2>
                </div>
                <form onSubmit={handleSubmit(onSubmit)} noValidate>
                  <AuthInput
                    type="email"
                    placeholder="Email..."
                    autoComplete="off"
                    disabled={loading}
                    error={errors.email?.message}
                    {...register('email', emailRules)}
                  />
                  <AuthInput
                    type="password"
                    placeholder="Password..."
                    autoComplete="off"
                    disabled={loading}
                    error={errors.password?.message}
                    {...register('password', required('Vui lòng nhập mật khẩu'))}
                  />

                  <div className="mt-4 flex justify-between text-sm">
                    <Link to="/login/forgot" className="text-red-600 dark-mode:text-red-300 transition hover:text-fg dark-mode:hover:text-fg">Quên mật khẩu</Link>
                  </div>

                  <button
                    type="submit"
                    disabled={loading}
                    className="group relative my-5 w-full rounded-full bg-red-500 p-3 text-center font-semibold text-white shadow-lg shadow-red-500/20 transition-all duration-300 ease-in-out hover:bg-red-600 disabled:opacity-60"
                  >
                    <span className="inline-flex items-center justify-center transition-all duration-300 group-hover:translate-x-1">
                      {loading ? 'Đang đăng nhập...' : 'Đăng nhập'}
                      {!loading && (
                        <i className="ml-2 fa fa-chevron-right opacity-0 group-hover:opacity-100 transition-opacity duration-300"></i>
                      )}
                    </span>
                  </button>
                </form>
                <p className="mt-1 text-center text-sm text-fg-2">
                  Chưa có tài khoản?{' '}
                  <Link to="/register" className="font-semibold text-red-600 dark-mode:text-red-300 transition hover:text-fg dark-mode:hover:text-fg">Đăng ký tại đây</Link>
                </p>
                <fieldset className='mt-5 border-t border-fg/10 pt-4 text-center'>
                  <legend className='px-3 text-sm text-fg-3'>Hoặc đăng nhập với</legend>
                <div className='mt-3 flex justify-center gap-2'>
                  <Tooltip text="Google" icon={<i className="fa-brands fa-google"></i>}>
                    <button type="button" onClick={onGoogleLogin} disabled={googleLoading} aria-label="Đăng nhập với Google" className='flex h-10 w-10 items-center justify-center rounded-full border border-fg/10 bg-fg/[0.08] text-fg transition hover:bg-red-500 hover:text-white disabled:opacity-50'><i className={googleLoading ? "fa-solid fa-spinner fa-spin" : "fa-brands fa-google"}></i></button>
                  </Tooltip>
                  <Tooltip text="Facebook" icon={<i className="fa-brands fa-facebook"></i>}>
                    <Link to="/login/fb" className='flex h-10 w-10 items-center justify-center rounded-full border border-fg/10 bg-fg/[0.08] text-fg transition hover:bg-blue-500 hover:text-white'><i className="fa-brands fa-facebook"></i></Link>
                  </Tooltip>
                </div>
                </fieldset>
                {login && (
                  <Modal
                    modal={true}
                    header="Login Successful!"
                    body={<p className='text-center text-lg font-semibold text-fg-2'>Welcome to the MyWeb.com</p>}
                    onClose={() => {
                      dispatch(clearLogin());
                      navigate('/main', { replace: true });
                    }}
                    overlayAction={() => {
                      dispatch(clearLogin());
                      navigate('/main', { replace: true });
                    }}
                  />
                )}
                {error && (
                  <Modal modal={true} header={error} onClose={()=>dispatch(clearError())}/>
                )}
    </>
  );
};

export default Login;
