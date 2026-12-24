# auth-service (cổng 8101, DB `auth_db`)

Tài khoản, đăng nhập / JWT, refresh token, phân quyền. Tách từ module NestJS `auth/`, `users/`, `firebase/`
(v1: một phần của `identity-service`). Giữ nguyên route, status code, validation, JSON.

## Bảng (chỉ của service này)

| Bảng | Ghi chú |
|---|---|
| `users` | email / username unique, `passwordHash` BCrypt (`$2b$`, cost 10, tương thích bcryptjs), `firebaseUid` unique |
| `refresh_tokens` | id = `jti`, chỉ lưu SHA-256 của token; FK `userId` → `users` ON DELETE CASCADE (cùng DB) |
| `outbox_event`, `processed_event` | của common-messaging |

Hồ sơ khách hàng (`customer`) KHÔNG còn ở đây — thuộc customer-service.

## API public (qua gateway)

| Route | Ghi chú |
|---|---|
| `POST /api/auth/register` | 201; user đầu tiên là admin; rate limit 10/phút; phát `user.registered` |
| `POST /api/auth/login` | 200; email hoặc username; rate limit 10/phút |
| `POST /api/auth/firebase` | 200; chưa cấu hình Firebase → 503 `Firebase chưa được cấu hình`; user mới → `user.registered` |
| `POST /api/auth/refresh` | 200; xoay vòng; dùng lại token cũ → thu hồi mọi phiên; `user.customer` lấy từ customer-service |
| `POST /api/auth/logout`, `POST /api/auth/logout-all`, `PATCH /api/auth/password` | |
| `GET/PATCH /api/users/me` | kèm `customer` |
| `GET /api/users` (admin/staff, phân trang) | kèm `customer` — 1 lời gọi batch cho cả trang |
| `PATCH /api/users/:id` (admin) | |

Access token HS256 `{sub, username, role}` (`JWT_ACCESS_SECRET`, `JWT_ACCESS_TTL` — cấu hình chung).
Refresh token HS256 `{sub, jti}` (`JWT_REFRESH_SECRET`, `JWT_REFRESH_TTL_DAYS`, mặc định 30).
Firebase: `FIREBASE_SERVICE_ACCOUNT_PATH` hoặc `FIREBASE_PROJECT_ID` + `FIREBASE_CLIENT_EMAIL` + `FIREBASE_PRIVATE_KEY`.
Cấu hình: `config-repo/auth-service.yml`.

## API nội bộ cung cấp (header `X-Internal-Token`)

| Endpoint | Trả về | Người gọi |
|---|---|---|
| `GET /internal/users/{id}` | `UserDto` / 404 | customer, chat |
| `POST /internal/users/batch` `{ids}` | `UserDto[]` (bỏ qua id không có / sai định dạng) | customer, shop, review, complaint, chat |
| `GET /internal/users/first-admin` | `UserDto` admin tạo sớm nhất / 404 | chat |

`UserDto` = `{id, createdAt, updatedAt, email, username, displayName, role, provider, firebaseUid, avatarUrl, isActive}`.

## API nội bộ gọi đi

| Service | Endpoint | Dùng cho | Lỗi |
|---|---|---|---|
| customer-service | `GET /internal/customers/by-user/{userId}` | `user.customer` ở refresh, `GET/PATCH /api/users/me`, `PATCH /api/users/:id` | `customer: null` |
| customer-service | `POST /internal/customers/by-users` `{userIds}` | `customer` trong `GET /api/users` | `customer: null` |

## Sự kiện

- **Phát** `user.registered` `{userId, email, displayName}` (outbox, cùng transaction tạo user) khi đăng ký và
  khi đăng nhập Firebase lần đầu tạo user mới → customer-service tạo hồ sơ khách hàng.
- **Nghe** `shop.approved` `{shopId, ownerId}` → chủ shop đang `customer` thành `seller` (idempotent).
- Không phát realtime. Không dùng cache.

## Khác NestJS

- NestJS tạo `customer` cùng transaction với `user`; ở đây customer được tạo bất đồng bộ qua `user.registered`
  (và `by-user` tự tạo nếu sự kiện chưa tới), nên `user.customer` luôn có khi refresh / `GET /api/users/me`.
- Object `customer` lồng vào không còn `cartItems` (giỏ hàng thuộc cart-service).
