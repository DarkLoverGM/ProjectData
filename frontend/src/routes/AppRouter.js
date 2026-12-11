import React, { Suspense, lazy, useCallback, useEffect } from 'react';
import { Route, Routes, Navigate, useLocation } from 'react-router-dom';
import { useQueryClient } from '@tanstack/react-query';
import App from '../pages/dev/Tester';
import Header from '../components/layout/Header';
import Sidebar from '../components/layout/Sidebar';
import ScrollToTop from './ScrollToTop';
import { LinkS, TitleS } from '../components/layout/navLinks';
import AuthLayout from '../components/layout/AuthLayout';
import CaptchaGate from '../components/auth/CaptchaGate';
import ToastContainer from '../components/ui/ToastContainer';
import { motion } from 'motion/react';
import { pageIn } from '../utils/motion';
import { useUserInfoQuery, queryKeys } from '../hooks/queries/usePlatformQueries';
import { useAuthStore } from '../store/useAuthStore';

import Register from '../pages/auth/Register';
import Login from '../pages/auth/Login';
import ForgotPasswordForm from '../pages/auth/ForgotPassword';
import ResetPasswordForm from '../pages/auth/ResetPassword';

const Main = lazy(() => import('../pages/Main'));
const LiveHub = lazy(() => import('../pages/LiveHub'));
const LiveWatch = lazy(() => import('../pages/LiveWatch'));
const LiveStudio = lazy(() => import('../pages/LiveStudio'));
const ChangeInfo = lazy(() => import('../pages/ChangeInfo'));
const SearchPage = lazy(() => import('../pages/SearchResult'));
const Video = lazy(() => import('../pages/Watch'));
const Shorts = lazy(() => import('../pages/Shorts'));
const AddVideo = lazy(() => import('../pages/AddVideo'));
const SubtitleEditor = lazy(() => import('../pages/SubtitleEditor'));
const Tag = lazy(() => import('../pages/TagPage'));
const Library = lazy(() => import('../pages/Library'));
const UserProfile = lazy(() => import('../pages/UserProfile'));
const Studio = lazy(() => import('../pages/Studio'));
const VideoReview = lazy(() => import('../pages/admin/VideoReview'));
const Monetization = lazy(() => import('../pages/Monetization'));
const PaymentResult = lazy(() => import('../pages/PaymentResult'));
const Purchases = lazy(() => import('../pages/Purchases'));

const AUTH_SECTIONS = ['login', 'register'];

const sectionOf = (pathname) => {
  const first = pathname.split('/')[1] || '';
  return AUTH_SECTIONS.includes(first) ? 'auth' : first;
};

function AppRouter() {
  const { pathname } = useLocation();
  const queryClient = useQueryClient();
  const { data: queriedUser, isFetched } = useUserInfoQuery();
  const { user, isAuth, setAuth, clearAuth } = useAuthStore();

  useEffect(() => {
    if (!isFetched) return;
    setAuth(queriedUser || null);
  }, [queriedUser, isFetched, setAuth]);

  const refreshAuth = useCallback(() => {
    queryClient.invalidateQueries({ queryKey: queryKeys.userInfo });
  }, [queryClient]);

  useEffect(() => {
    const onExpired = () => {
      clearAuth();
      queryClient.setQueryData(queryKeys.userInfo, null);
    };
    window.addEventListener("auth:expired", onExpired);
    return () => window.removeEventListener("auth:expired", onExpired);
  }, [clearAuth, queryClient]);

  if (pathname.startsWith('/review/')) {
    return (
      <Suspense fallback={null}>
        <motion.div {...pageIn}>
          <Routes>
            <Route path="/review/:videoId" element={<VideoReview />} />
          </Routes>
        </motion.div>
      </Suspense>
    );
  }

  // Profile page renders full-bleed parallax banner without extra horizontal padding at top
  const isFullBleedProfile = pathname.startsWith('/user/');

  return (
    <>
      <ScrollToTop />
      <CaptchaGate />
      <ToastContainer />
      <div className="relative min-h-screen overflow-x-clip bg-surface text-on-surface">
        {/* Ambient Vortex atmospheric blurs */}
        <div className="pointer-events-none fixed inset-0 z-0 overflow-hidden">
          <div className="absolute -left-24 -top-24 h-[460px] w-[460px] rounded-full bg-primary-container/15 blur-[130px]" />
          <div className="absolute -right-24 top-1/3 h-[380px] w-[380px] rounded-full bg-secondary-container/10 blur-[130px]" />
          <div className="absolute -bottom-32 left-1/3 h-[340px] w-[340px] rounded-full bg-tertiary-container/10 blur-[130px]" />
        </div>

        <Header LinkS={LinkS} title={TitleS} auth={isAuth} user={user} />
        <Sidebar user={user} />

        <main className="relative z-10 min-h-screen pt-16 lg:pl-64">
          <div
            className={
              isFullBleedProfile
                ? "mx-auto w-full max-w-[1640px] pb-16"
                : "mx-auto w-full max-w-[1600px] px-4 py-6 sm:px-6 lg:px-8"
            }
          >
            <Suspense
              fallback={
                <div className="flex min-h-[380px] items-center justify-center">
                  <div className="h-10 w-10 animate-spin rounded-full border-4 border-outline-variant/30 border-t-primary-container" />
                </div>
              }
            >
              <motion.div key={sectionOf(pathname)} {...pageIn}>
                <Routes>
                  <Route element={<AuthLayout />}>
                    <Route path="/login" element={<Login onLoggedIn={refreshAuth} />} />
                    <Route path="/register" element={<Register />} />
                    <Route path="/login/forgot" element={<ForgotPasswordForm />} />
                    <Route path="/login/reset" element={<ResetPasswordForm />} />
                  </Route>
                  <Route path="/" element={<Navigate to="/main" replace />} />
                  <Route path="/main" element={<Main />} />
                  <Route path="/live" element={<LiveHub />} />
                  <Route path="/live/studio" element={<LiveStudio />} />
                  <Route path="/live/:id" element={<LiveWatch />} />
                  <Route path="/change" element={<ChangeInfo onUpdated={refreshAuth} />} />
                  <Route path="/search" element={<SearchPage />} />
                  <Route path="/watch/:slug/:id" element={<Video user={user} />} />
                  <Route path="/shorts/:id?" element={<Shorts />} />
                  <Route path="/upload" element={<AddVideo />} />
                  <Route path="/studio" element={<Studio />} />
                  <Route path="/studio/monetization" element={<Monetization />} />
                  <Route path="/payment/result" element={<PaymentResult />} />
                  <Route path="/purchases" element={<Purchases />} />
                  <Route path="/subtitles/:id" element={<SubtitleEditor user={user} />} />
                  <Route path="/tag/:slug" element={<Tag />} />
                  <Route path="/library" element={<Library />} />
                  <Route path="/user/:id" element={<UserProfile />} />
                  <Route path="/Tester" element={<App />} />
                </Routes>
              </motion.div>
            </Suspense>
          </div>
        </main>
      </div>
    </>
  );
}

export default AppRouter;
