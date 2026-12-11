import React from 'react';
import ReactDOM from 'react-dom/client';
import './index.css';
import AppRouter from './routes/AppRouter';
import { Provider } from "react-redux";
import store from './store/store';
import reportWebVitals from './reportWebVitals';
import { installAuthFetch } from './utils/authFetch';
import { installDeviceId } from './utils/deviceId';
import { installCaptchaGate } from './utils/captchaGate';

import { BrowserRouter } from 'react-router-dom';
import { MotionConfig } from 'motion/react';
import { QueryClientProvider } from '@tanstack/react-query';
import { queryClient } from './api/queryClient';

// Phải chạy trước khi render: gắn device id, captcha gate và tự refresh token
installDeviceId();
installCaptchaGate();
installAuthFetch();

const root = ReactDOM.createRoot(document.getElementById('root'));
root.render(
  <QueryClientProvider client={queryClient}>
    <Provider store={store}>
      <BrowserRouter>
        <React.StrictMode>
          <MotionConfig reducedMotion="user">
            <AppRouter />
          </MotionConfig>
        </React.StrictMode>
      </BrowserRouter>
    </Provider>
  </QueryClientProvider>
);

reportWebVitals();
