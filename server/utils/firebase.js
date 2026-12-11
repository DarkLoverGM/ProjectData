const path = require('path');
require('dotenv').config({ path: path.join(__dirname, '../.env') });

// Firebase Admin dùng chung cho Storage (fileStorage.js) và Cloud Messaging (push.js).

/**
 * Service account lấy ở Firebase Console > Project settings > Service accounts > Generate new private key.
 * Chạy local: trỏ FIREBASE_SERVICE_ACCOUNT_PATH tới file JSON đó.
 * Host không có file (Render, Railway...): đặt 3 biến FIREBASE_PROJECT_ID / FIREBASE_CLIENT_EMAIL / FIREBASE_PRIVATE_KEY.
 */
function loadCredential() {
    const { cert } = require('firebase-admin/app');
    const file = process.env.FIREBASE_SERVICE_ACCOUNT_PATH;
    if (file) return cert(path.resolve(path.join(__dirname, '..'), file));
    const { FIREBASE_PROJECT_ID, FIREBASE_CLIENT_EMAIL, FIREBASE_PRIVATE_KEY } = process.env;
    if (FIREBASE_PROJECT_ID && FIREBASE_CLIENT_EMAIL && FIREBASE_PRIVATE_KEY) {
        return cert({
            projectId: FIREBASE_PROJECT_ID,
            clientEmail: FIREBASE_CLIENT_EMAIL,
            // Biến môi trường thường giữ "\n" dạng chữ, phải đổi lại thành xuống dòng thật
            privateKey: FIREBASE_PRIVATE_KEY.replace(/\\n/g, '\n'),
        });
    }
    return null;
}

let app; // undefined = chưa thử, null = không có service account

/** @returns {import('firebase-admin/app').App|null} null nếu chưa cấu hình service account */
function getFirebaseApp() {
    if (app !== undefined) return app;
    const credential = loadCredential();
    if (!credential) return (app = null);
    const { initializeApp, getApps } = require('firebase-admin/app');
    app = getApps()[0] || initializeApp({ credential });
    return app;
}

module.exports = { getFirebaseApp };
