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

## Redis Streams – thông báo đơn hàng (Lab 04, thay RabbitMQ, docs/CONTRACTS.md §8.2)
`OrderEventHandler` (một `DomainEventHandler` của common-messaging) nghe `order.placed` / `order.status-changed` /
`order.cancelled` trên stream `shopnova:events`, consumer group `notification-service` (tạo lần đầu từ `$`: không tạo
thông báo cho đơn cũ). Dữ liệu sai → `InvalidEventException` (NonRetryable) → `shopnova:events:dead` ngay; order-service
tạm lỗi → sự kiện nằm pending, thử lại mỗi 15s (tối đa 10 lần). Mỗi sự kiện: kiểm tra dữ liệu → chống trùng theo `eventId` (Redis) → gọi đồng bộ
`GET /internal/orders/{id}` của order-service bằng RestClient (`OrderClient`) để xác minh đơn + chủ đơn → lưu thông báo vào
Redis `shopnova:notifications:{userId}` → emit Socket.IO `notification:new` tới `user:{userId}`.

API (cần JWT): `GET /api/notifications` → `{unread, items[]}`; `PATCH /api/notifications/read-all`.
Trực tiếp: `http://localhost:8115/api/notifications` (gateway cần thêm route `/api/notifications/**` → `lb://notification-service`).

## Bảng / API nội bộ / sự kiện miền / cache
Không có bảng (phòng Socket.IO nằm trong bộ nhớ; thông báo nằm trên Redis). Gọi API nội bộ `GET /internal/orders/{id}`
của order-service; nghe sự kiện miền `order.placed` / `order.status-changed` / `order.cancelled` (không phát), không dùng cache.
Không có JDBC nên không tạo outbox; chống trùng bằng khóa Redis `shopnova:notifications:processed:{eventId}` thay cho bảng `processed_event`.

## Cấu hình (`config-repo/notification-service.yml`)
`SOCKET_PORT` (9092), `SOCKET_HOST` (0.0.0.0), `CORS_ORIGIN`, `REALTIME_CHANNEL`, `NOTIFICATION_CONSUMER_ENABLED` (true; false = tạm ngừng nghe sự kiện đơn hàng); Redis/JWT lấy từ `application.yml` chung.
Chạy 1 instance (muốn nhiều instance cần sticky session — mỗi instance đều nhận đủ Pub/Sub nên emit vẫn đúng).
