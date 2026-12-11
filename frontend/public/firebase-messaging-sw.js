/* eslint-disable no-restricted-globals, no-undef */
// Service worker nhận push từ Firebase Cloud Messaging (đăng ký trong src/utils/push.js).
// Phải nằm ở gốc site (public/) để phạm vi là "/". Không đọc được process.env nên
// cấu hình Firebase được truyền qua query string lúc đăng ký: /firebase-messaging-sw.js?apiKey=...
// Phiên bản phải khớp gói "firebase" trong package.json.
importScripts('https://www.gstatic.com/firebasejs/13.0.0/firebase-app-compat.js');
importScripts('https://www.gstatic.com/firebasejs/13.0.0/firebase-messaging-compat.js');

const config = Object.fromEntries(new URL(self.location.href).searchParams);
firebase.initializeApp(config);
const messaging = firebase.messaging();

// Server gửi data-only { title, body, link } (server/utils/push.js).
// Tab đang mở và được focus thì SDK chuyển cho onMessage ở trang, không vào đây.
messaging.onBackgroundMessage(({ data = {} }) => {
  self.registration.showNotification(data.title || 'Thông báo mới', {
    body: data.body || '',
    icon: '/logo192.png',
    badge: '/logo192.png',
    data: { link: data.link || '/' },
  });
});

// Bấm thông báo: có tab của site đang mở thì focus và nhờ trang tự chuyển route
// (Header.js nghe 'push:navigate'), không thì mở tab mới
self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  const url = new URL(event.notification.data?.link || '/', self.location.origin);
  const link = url.origin === self.location.origin ? url.pathname + url.search + url.hash : '/';
  event.waitUntil(
    self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then((tabs) => {
      const tab = tabs.find((t) => new URL(t.url).origin === self.location.origin);
      if (!tab) return self.clients.openWindow(link);
      tab.postMessage({ type: 'push:navigate', link });
      return tab.focus();
    })
  );
});
