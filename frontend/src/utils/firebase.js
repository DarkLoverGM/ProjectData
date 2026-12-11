/**
 * Firebase app dùng chung cho push.js (Cloud Messaging) và firebaseAuth.js (đăng nhập Google).
 *
 * Cấu hình trong .env (Firebase Console > Project settings > General > Your apps > Web app):
 *   REACT_APP_FIREBASE_API_KEY, REACT_APP_FIREBASE_PROJECT_ID, REACT_APP_FIREBASE_MESSAGING_SENDER_ID,
 *   REACT_APP_FIREBASE_APP_ID
 * REACT_APP_FIREBASE_AUTH_DOMAIN không bắt buộc, mặc định <project-id>.firebaseapp.com
 */
import { initializeApp, getApps } from "firebase/app";

const projectId = process.env.REACT_APP_FIREBASE_PROJECT_ID;

export const firebaseConfig = {
  apiKey: process.env.REACT_APP_FIREBASE_API_KEY,
  authDomain: process.env.REACT_APP_FIREBASE_AUTH_DOMAIN || (projectId && `${projectId}.firebaseapp.com`),
  projectId,
  messagingSenderId: process.env.REACT_APP_FIREBASE_MESSAGING_SENDER_ID,
  appId: process.env.REACT_APP_FIREBASE_APP_ID,
};

export const firebaseConfigured = Object.values(firebaseConfig).every(Boolean);

export const getFirebaseApp = () => getApps()[0] || initializeApp(firebaseConfig);
