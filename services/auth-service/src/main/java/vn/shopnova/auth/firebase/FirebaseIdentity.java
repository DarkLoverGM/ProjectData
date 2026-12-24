package vn.shopnova.auth.firebase;

/** Thông tin cần dùng từ Firebase ID token đã xác thực. */
public record FirebaseIdentity(
    String uid, String email, boolean emailVerified, String name, String picture, String signInProvider) {}
