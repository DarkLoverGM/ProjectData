/**
 * Push notification qua Firebase Cloud Messaging.
 *
 * Luồng: xin quyền Notification -> đăng ký public/firebase-messaging-sw.js -> getToken() lấy FCM token
 * -> POST /api/user/push-token để server (server/utils/push.js) biết gửi tới trình duyệt này.
 * Tab đang mở: tin tới qua onForegroundPush(); tab đóng/chạy nền: service worker tự hiện thông báo.
 *
 * Cấu hình Firebase: xem firebase.js. Thêm VAPID key (Project settings > Cloud Messaging > Web Push certificates):
 *   REACT_APP_FIREBASE_VAPID_KEY
 * Thiếu cấu hình -> mọi hàm ở đây không làm gì.
 */
import { firebaseConfig as config, firebaseConfigured, getFirebaseApp } from "./firebase";
import { getMessaging, getToken, deleteToken, onMessage, isSupported } from "firebase/messaging";

const API_URL = process.env.REACT_APP_API_URL || "";
const VAPID_KEY = process.env.REACT_APP_FIREBASE_VAPID_KEY;
const TOKEN_KEY = "fcmToken"; // token đã gửi lên server, để biết cần xoá gì khi đăng xuất

const configured = Boolean(VAPID_KEY && firebaseConfigured);

let messagingPromise = null;
/** @returns {Promise<import('firebase/messaging').Messaging|null>} */
function getMessagingClient() {
  if (!messagingPromise) {
    messagingPromise = (configured ? isSupported() : Promise.resolve(false))
      .then((ok) => (ok ? getMessaging(getFirebaseApp()) : null))
      .catch(() => null);
  }
  return messagingPromise;
}

const readSavedToken = () => {
  try {
    return localStorage.getItem(TOKEN_KEY);
  } catch {
    return null;
  }
};
const writeSavedToken = (token) => {
  try {
    if (token) localStorage.setItem(TOKEN_KEY, token);
    else localStorage.removeItem(TOKEN_KEY);
  } catch {
    // trình duyệt chặn localStorage: lần sau đăng ký lại, server upsert nên không trùng
  }
};

/** Trình duyệt hỗ trợ và đã cấu hình Firebase -> nên hiện nút "Bật thông báo" */
export async function isPushAvailable() {
  return (await getMessagingClient()) !== null;
}

/** 'granted' | 'denied' | 'default' | 'unsupported' */
export function pushPermission() {
  return typeof Notification === "undefined" ? "unsupported" : Notification.permission;
}

async function registerToken(messaging) {
  const registration = await navigator.serviceWorker.register(
    `/firebase-messaging-sw.js?${new URLSearchParams(config)}`
  );
  const token = await getToken(messaging, { vapidKey: VAPID_KEY, serviceWorkerRegistration: registration });
  if (!token) return false;
  const res = await fetch(`${API_URL}/api/user/push-token`, {
    method: "POST",
    credentials: "include",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ token }),
  });
  if (!res.ok) return false;
  writeSavedToken(token);
  return true;
}

/**
 * Xin quyền và đăng ký nhận push. Gọi từ thao tác của người dùng (bấm nút):
 * Firefox/Safari từ chối requestPermission() nếu không có cú click.
 * @returns {Promise<boolean>} true nếu đã bật
 */
export async function enablePush() {
  const messaging = await getMessagingClient();
  if (!messaging) return false;
  try {
    if ((await Notification.requestPermission()) !== "granted") return false;
    return await registerToken(messaging);
  } catch (err) {
    console.error("Enable push error:", err);
    return false;
  }
}

/** Sau khi đăng nhập: đã cho phép từ trước thì đăng ký lại token (token có thể đổi) mà không hỏi gì */
export async function syncPush() {
  if (pushPermission() !== "granted") return false;
  const messaging = await getMessagingClient();
  if (!messaging) return false;
  try {
    return await registerToken(messaging);
  } catch (err) {
    console.error("Sync push error:", err);
    return false;
  }
}

/** Gọi khi đăng xuất: trình duyệt này thôi nhận push của tài khoản vừa thoát */
export async function disablePush() {
  const token = readSavedToken();
  if (!token) return;
  writeSavedToken(null);
  try {
    await fetch(`${API_URL}/api/user/push-token`, {
      method: "DELETE",
      credentials: "include",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ token }),
    });
    const messaging = await getMessagingClient();
    if (messaging) await deleteToken(messaging);
  } catch (err) {
    console.error("Disable push error:", err);
  }
}

/**
 * Nghe push khi tab đang mở (lúc này trình duyệt không tự hiện thông báo).
 * @param {(data: { title: string, body: string, link: string }) => void} callback
 * @returns {() => void} huỷ đăng ký
 */
export function onForegroundPush(callback) {
  let unsubscribe = () => {};
  let cancelled = false;
  getMessagingClient().then((messaging) => {
    if (messaging && !cancelled) unsubscribe = onMessage(messaging, (payload) => callback(payload.data || {}));
  });
  return () => {
    cancelled = true;
    unsubscribe();
  };
}
