/**
 * Đăng nhập Google qua Firebase Authentication.
 *
 * Luồng: signInWithPopup() -> lấy Firebase ID token -> POST /api/auth/firebase
 * -> server (googleAuthController.js) xác minh token bằng firebase-admin rồi ghi cookie đăng nhập.
 * Phiên Firebase ở trình duyệt chỉ dùng để lấy token, đăng xuất ngay sau đó; phiên thật là cookie của server.
 *
 * Cần bật: Firebase Console > Authentication > Sign-in method > Google.
 * Truy cập bằng domain khác localhost (IP LAN, domain thật) thì thêm vào Authentication > Settings > Authorized domains.
 */
import { getAuth, GoogleAuthProvider, signInWithPopup, signOut } from "firebase/auth";
import { firebaseConfigured, getFirebaseApp } from "./firebase";

const API_URL = process.env.REACT_APP_API_URL || "";

// Mã lỗi của Firebase mà người dùng tự gây ra -> không cần báo lỗi đỏ
const CANCELLED_CODES = ["auth/popup-closed-by-user", "auth/cancelled-popup-request", "auth/user-cancelled"];

/**
 * @returns {Promise<{ cancelled: true } | { user: object }>}
 * @throws {Error} message tiếng Việt để hiện cho người dùng
 */
export async function loginWithGoogle() {
  if (!firebaseConfigured) throw new Error("Chưa cấu hình Firebase để đăng nhập Google");

  const auth = getAuth(getFirebaseApp());
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: "select_account" });

  let idToken;
  try {
    const result = await signInWithPopup(auth, provider);
    idToken = await result.user.getIdToken();
  } catch (err) {
    if (CANCELLED_CODES.includes(err.code)) return { cancelled: true };
    if (err.code === "auth/popup-blocked") throw new Error("Trình duyệt đã chặn cửa sổ đăng nhập Google, hãy cho phép popup");
    if (err.code === "auth/unauthorized-domain") throw new Error("Domain này chưa được cho phép trong Firebase Authentication");
    console.error("Firebase sign-in error:", err);
    throw new Error("Đăng nhập Google thất bại, vui lòng thử lại");
  } finally {
    signOut(auth).catch(() => {});
  }

  const res = await fetch(`${API_URL}/api/auth/firebase`, {
    method: "POST",
    credentials: "include",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ idToken }),
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data.message || "Đăng nhập Google thất bại, vui lòng thử lại");
  return { user: data.user };
}
