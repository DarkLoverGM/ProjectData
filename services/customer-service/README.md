# customer-service (cổng 8102, DB `customer_db`)

Hồ sơ khách hàng (thông tin giao hàng, điểm thưởng). Tách từ module NestJS `customers/` (phần hồ sơ);
giỏ hàng nằm ở cart-service.

## Bảng (chỉ của service này)

| Bảng | Ghi chú |
|---|---|
| `customer` | `userId` unique (UUID của auth-service, **không** khóa ngoại; null = khách lẻ do admin tạo), `fullName`, `phone`, `email`, `address`, `city`, `district`, `ward`, `dateOfBirth`, `gender`, `loyaltyPoints`. **Không** có cột giỏ hàng |
| `outbox_event`, `processed_event` | của common-messaging |

## API public (qua gateway, `/api/customers/**` trừ `/api/customers/me/cart/**`)

| Route | Ghi chú |
|---|---|
| `GET /api/customers/me` | tự tạo hồ sơ nếu chưa có |
| `PATCH /api/customers/me` | |
| `GET /api/customers` (admin/staff, phân trang) | kèm `user` — 1 lời gọi `POST /internal/users/batch` cho cả trang |
| `GET /api/customers/:id` (admin/staff) | kèm `user` (auth-service) và `orders` (order-service) |
| `POST /api/customers` (admin/staff) | 201 |
| `PATCH /api/customers/:id` (admin/staff) | trả như `GET /:id` |

## API nội bộ cung cấp (header `X-Internal-Token`)

| Endpoint | Trả về | Người gọi |
|---|---|---|
| `GET /internal/customers/by-user/{userId}` | `CustomerDto`; **tự tạo** nếu chưa có (lấy displayName/email từ auth-service); 404 nếu user không tồn tại | order, auth |
| `POST /internal/customers/batch` `{ids}` | `CustomerDto[]` | order |
| `POST /internal/customers/by-users` `{userIds}` | `CustomerDto[]` (không tự tạo) | auth |
| `GET /internal/customers/count` | `{count}` | order (stats) |

`CustomerDto` = JSON public của customer (như trên, không có `cartItems`).

## API nội bộ gọi đi

| Service | Endpoint | Dùng cho | Lỗi |
|---|---|---|---|
| auth-service | `GET /internal/users/{id}` | tạo hồ sơ khi chưa có (ghi) / `user` của `GET /:id` (đọc) | ghi: 404/503 trả lên; đọc: `user: null` |
| auth-service | `POST /internal/users/batch` | `user` trong danh sách | `user: null` |
| order-service | `GET /internal/orders/by-customer/{id}` | `orders` của `GET /:id` | `orders: null` |

## Sự kiện

- **Nghe** `user.registered` `{userId, email, displayName}` → tạo customer nếu chưa có
  (`INSERT ... ON CONFLICT ("userId") DO NOTHING`, an toàn khi chạy song song với `by-user`).
- **Nghe** `order.placed` → điền `phone`/`address` nếu đang null, `loyaltyPoints += earnedPoints`
  (khóa dòng; consumer chống trùng theo event id nên không cộng hai lần).
- Không phát sự kiện miền / realtime. Không dùng cache.

## Khác NestJS

- JSON customer không còn `cartItems` (giỏ hàng: `GET /api/customers/me/cart` ở cart-service). Frontend không dùng field này.
- Khi auth-service / order-service lỗi lúc đọc, `user` / `orders` là `null` thay vì cả request lỗi.
