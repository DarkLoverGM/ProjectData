# notification-service (web 8115 cho actuator/Eureka, Socket.IO 9092; không DB)

Socket.IO server (netty-socketio 2.0.x, **Engine.IO v4 / Socket.IO v4** — tương thích `socket.io-client` 4.x
của frontend, cả `websocket` lẫn `polling` và nâng cấp polling → websocket) — port từ
`backend/src/realtime/realtime.gateway.ts` (bản v1: `realtime-service`). Gateway proxy `/socket.io/**` tới `SOCKET_PORT`.

## Kết nối
- Token đọc theo thứ tự: `auth.token` (gói CONNECT v4) → header `Authorization: Bearer` → query `?token=`;
  kiểm tra bằng `JwtTokenService`. Hợp lệ → phòng `user:{id}`; role admin/staff → thêm `admin:noc`.
  Không có/sai token → vẫn kết nối dạng khách.
- CORS: `CORS_ORIGIN` (phân tách dấu phẩy). Rỗng = mọi origin. Origin không nằm trong danh sách → handshake bị từ chối.

## Sự kiện client → server
| Sự kiện | Body | Ack |
|---|---|---|
| `product:subscribe` | `{ productId }` | `{ data: true }`, thiếu productId → `{ error: 'Thiếu productId' }` |
| `product:unsubscribe` | `{ productId }` | `{ data: true }` |

## Server → client
Nghe Redis Pub/Sub kênh `shopnova:realtime` (thông điệp `{"target":"user|admins|product","id":...,"event":...,"data":...}`
do `RealtimePublisher` của các service phát) và emit `event` + `data` vào phòng `user:{id}` / `admin:noc` / `product:{id}`.
Payload giữ nguyên field `null` như `JSON.stringify` của NestJS (`NullKeepingJsonSupport`; mặc định netty-socketio bỏ null).
Danh sách sự kiện: `docs/CONTRACTS.md` §5.

## RabbitMQ – thông báo đơn hàng (Lab 04, docs/CONTRACTS.md §8.2)
`OrderEventConsumer` nghe `notification.order.queue` (binding `order.#` trên `shopnova.order.exchange`, DLQ
`notification.order.dlq`). Mỗi sự kiện: kiểm tra dữ liệu → chống trùng theo `eventId` (Redis) → gọi đồng bộ
`GET /internal/orders/{id}` của order-service bằng RestClient (`OrderClient`) để xác minh đơn + chủ đơn → lưu thông báo vào
Redis `shopnova:notifications:{userId}` → emit Socket.IO `notification:new` tới `user:{userId}`.

API (cần JWT): `GET /api/notifications` → `{unread, items[]}`; `PATCH /api/notifications/read-all`.
Trực tiếp: `http://localhost:8115/api/notifications` (gateway cần thêm route `/api/notifications/**` → `lb://notification-service`).

## Bảng / API nội bộ / sự kiện miền / cache
Không có bảng (phòng Socket.IO nằm trong bộ nhớ; thông báo nằm trên Redis). Gọi API nội bộ `GET /internal/orders/{id}`
của order-service; không nghe/phát sự kiện miền (Redis Stream), không dùng cache. `MessagingAutoConfiguration` của common-messaging vẫn bật (chỉ dùng `MessagingProperties`;
không có handler nên consumer không chạy; không có JDBC nên không tạo outbox).

## Cấu hình (`config-repo/notification-service.yml`)
`SOCKET_PORT` (9092), `SOCKET_HOST` (0.0.0.0), `CORS_ORIGIN`, `REALTIME_CHANNEL`, `RABBITMQ_*` (như order-service); Redis/JWT lấy từ `application.yml` chung.
Chạy 1 instance (muốn nhiều instance cần sticky session — mỗi instance đều nhận đủ Pub/Sub nên emit vẫn đúng).
