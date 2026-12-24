# order-service (cổng 8111, DB `order_db`)

Đặt hàng (Rate limit → Proof-of-Work → hàng đợi FIFO → saga), tách đơn C2C theo shop, thanh toán (webhook),
giao hàng (shipper), giữ tiền trung gian (escrow). Tách từ order-service v1 (phần mã giảm giá đã chuyển sang
coupon-service). Gốc NestJS `backend/src/orders` — route, status code, JSON giữ nguyên.

## Bảng (chỉ service này đọc/ghi)

| Bảng | Ghi chú |
|---|---|
| `orders` | đơn hàng ("order" là từ khóa SQL). `customerId`, `userId`, `shipperId`, `shopId`, `couponId` là UUID của service khác (không FK). `reservationId` = mã saga (không có trong JSON public) |
| `order_detail` | dòng đơn, snapshot `productName` / `productImage` / `unitPrice` |
| `outbox_event`, `processed_event` | do `common-messaging` tạo |

## API public (`/api/orders`, qua gateway)

| Method & path | Quyền |
|---|---|
| `GET /pow-challenge` | đăng nhập (15/phút) |
| `POST /` (+ header `Idempotency-Key`) | đăng nhập (5/phút), 201 — PoW → hàng đợi → saga |
| `GET /me`, `GET /{id}`, `PATCH /{id}/cancel` | chủ đơn (admin/staff xem/hủy được mọi đơn) |
| `GET /seller/mine` | seller, admin |
| `GET /`, `GET /stats`, `GET /queue-metrics`, `PATCH /{id}/status` | admin, staff |
| `GET /shipper/list`, `PATCH /{id}/pickup`, `PATCH /{id}/confirm-delivery` | shipper, admin |
| `POST /payment-webhook` | public (header `x-webhook-secret` nếu cấu hình), **200** |

Quan hệ lồng: `customer` (customer-service batch), `coupon` (coupon-service batch, kể cả mã đã xóa mềm), `orderDetails` (DB).
Service kia lỗi khi đọc → field lồng `null`, đơn vẫn trả về.

## Saga đặt hàng (docs/CONTRACTS.md §6)

```
POST /api/orders ─► @RateLimit(5/phút) ─► PoW (Redis GETDEL, 1 lần) ─► SET checkout:user:{id} NX EX 300
  ─► RPUSH checkout:queue ─► request BLPOP checkout:result:{jobId} (≤ 120s)
worker (1 instance giữ khóa checkout:worker, gia hạn 10s/lần):
 1. Idempotency-Key đã có đơn → trả đơn cũ + idempotentReplay: true
 2. customer GET  /internal/customers/by-user/{userId}
 3. product  POST /internal/products/lookup  → tồn tại & isActive, không tự mua hàng mình, đủ kho → tách đơn theo shop
    reservationId = UUID mới (mã saga, dùng chung cho bước 4 và 5)
 4. coupon   POST /internal/coupons/redeem (nếu có mã) → discount, giữ 1 lượt dùng
      4xx → trả nguyên cho client; 5xx/mất kết nối → coupon release (có thể đã giữ) rồi báo lỗi
 5. product  POST /internal/stock/reserve
      lỗi → (5xx: stock release) + coupon release
 6. transaction: orders + order_detail + outbox order.placed
      lỗi → stock release + coupon release
 7. realtime order:new (admins) cho từng đơn tách
```
Bù trừ thất bại (service kia cũng đang lỗi) → product-service / coupon-service tự trả reservation treo sau 15 phút.

Quy tắc tiền: phí ship 30.000đ cho đơn tách < 500.000đ; phí sàn 5% (làm tròn) cho đơn của shop; mã giảm giá áp vào
đơn tách đầu tiên; 1 điểm thưởng / 10.000đ thực trả (customer-service cộng khi nhận `order.placed`).

Khóa Redis: `checkout:queue`, `checkout:job:{id}`, `checkout:result:{id}`, `checkout:user:{id}`,
`checkout:active`, `checkout:processed`, `checkout:worker`, `checkout:pow:{challengeId}`.

## API nội bộ cung cấp (header `X-Internal-Token`)

| Endpoint | Trả về |
|---|---|
| `GET /internal/orders/{id}` | đơn kèm `orderDetails` + `coupon` / 404 (complaint) |
| `GET /internal/orders/purchased?userId=&productId=` | `{purchased}` — có đơn `delivered` chứa sản phẩm (review) |
| `GET /internal/orders/by-customer/{customerId}` | đơn của khách, mới nhất trước, không kèm quan hệ (customer) |
| `GET /internal/assistant/orders?userId=&status=&limit=` | assistant `get_my_orders`: `{totalOrders, items}` tóm tắt đơn (kèm `nextSteps`, `shopId` — assistant đổi thành tên shop), limit 1–10, trạng thái sai → rỗng |
| `GET /internal/assistant/orders/by-code?userId=&code=` | tóm tắt đơn (kèm `id`) của chính user / 404 (assistant `get_order_by_code`, hủy đơn, khiếu nại) |
| `POST /internal/assistant/orders/codes` `{ids}` (≤ 100) | `[{id, orderCode}]` (assistant: mã đơn của khiếu nại) |

## API nội bộ gọi đi

- customer-service: `customers/by-user/{userId}`, `customers/batch`, `customers/count`
- product-service: `products/lookup`, `products/count`, `stock/reserve`, `stock/release`
- shop-service: `shops/by-owner/{ownerId}` (đơn của seller)
- coupon-service: `coupons/redeem`, `coupons/release`, `coupons/batch`

## Sự kiện

Phát (outbox → `shopnova:events`):
- `order.placed` `{userId, customerId, reservationId, couponId, orderIds[], orders[{id, orderCode, createdAt, couponId}], totalAmount, earnedPoints, shippingPhone, shippingAddress}`
- `order.cancelled` `{orderId, userId, couponId, reservationId, items[{productId, quantity}]}` — hủy đơn pending
- `order.delivered` `{orderId, userId, shopId, sellerPayout, productIds[]}` — lần đầu escrow chuyển `released`
  (sellerPayout = subtotal − platformFee; 0 và shopId null với hàng của Sàn)

Nghe: không có.

Realtime: `order:new` (admins), `order:updated` (admins + chủ đơn), `queue:status` (user), `queue:metrics` (admins).

## Cache (Redis)

`shopnova:cache:couponSummary::<couponId>` — JSON coupon cho `order.coupon` (TTL 10 phút, không cần xóa chủ động).

## Lab 04 – @Async + Redis Streams (thay RabbitMQ, docs/CONTRACTS.md §8)

`@EnableAsync` ở `OrderServiceApplication`. Endpoint demo (qua gateway `http://localhost:3000` hoặc trực tiếp `:8111`):

| Method + URL | Ý nghĩa | Thời gian phản hồi |
|---|---|---|
| `POST /api/orders/demo/sync` | xử lý đơn 1s + gửi Email 5s cùng Request Thread | ~6s |
| `POST /api/orders/demo/async` | Email chạy `@Async` trên luồng khác | ~1s |
| `POST /api/orders/demo/redis` | XADD message String vào stream `shopnova:demo:email`, `EmailConsumer` gửi Email | ~1s |
| `POST /api/orders/demo/redis-json` body `{orderCode, customerName, email, totalAmount}` | JSON record vào stream `shopnova:demo:email-json` (sai dữ liệu → `…:dead`) | ~1s |
| `GET /api/orders/demo/consumer` (Admin/Staff) | Consumer có chạy không; mỗi stream: `length`, `waiting` (chưa giao), `pending` (đã giao chưa ACK), `dead` | — |
| `POST /api/orders/demo/consumer/stop` · `/start` (Admin/Staff) | tạm dừng / chạy lại Consumer: message gửi lúc dừng nằm chờ trong stream, chạy lại thì được xử lý | — |
| `POST /api/orders/demo/order-event` (Admin/Staff) body `OrderEventMessage` | ghi thẳng 1 sự kiện `order.status-changed` vào outbox → `shopnova:events` để thử consumer của notification-service với dữ liệu hợp lệ/sai | — |

Consumer group của demo: `order-service-email` (consumer `email-consumer`). Nghiệp vụ thật: tạo đơn / hủy đơn đã ghi outbox
`order.placed` / `order.cancelled`; sau mỗi lần đổi trạng thái (`updateStatus`, shipper nhận/giao, webhook thanh toán,
auto-confirm) ghi thêm outbox `order.status-changed`. notification-service nghe 3 sự kiện này trên `shopnova:events`.
Code: `messaging/*` (`DemoStreams`, `EmailProducer`, `EmailConsumer`), `messaging/dto/*`, `demo/*`, `OrderService.publishStatusChanged`.

## Cấu hình (`config-repo/order-service.yml`)

`POW_DIFFICULTY` (4), `POW_MIN_DELAY_MS` (800), `AUTO_CONFIRM_IDLE_MINUTES` (120, job chạy mỗi phút),
`PAYMENT_WEBHOOK_SECRET` (rỗng = không kiểm tra `x-webhook-secret`), `REDIS_DEMO_CONSUMER_ENABLED` (true; false = Consumer
Email demo không tự chạy khi khởi động).

## Test
`AssistantOrderServiceTest` (tóm tắt đơn cho trợ lý). 
`OrderPricingTest`, `PowChallengeTest` (từ v1), `OrderSagaTest` (thứ tự bước saga, bù trừ coupon/stock, payload sự kiện v2).
`RedisMessagingTest` (Lab 04: Producer XADD đúng stream/field, record ↔ JSON, Consumer ACK / giữ pending khi bị ngắt /
chuyển `…:dead` khi sai dữ liệu hoặc lỗi 3 lần). `OrderSagaTest` cũng kiểm tra outbox `order.status-changed` và lỗi ghi outbox
không làm hỏng thao tác đổi trạng thái.
