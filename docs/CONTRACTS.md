# Hợp đồng giữa các microservice — ShopNova v2

Nguồn chuẩn duy nhất cho: service nào sở hữu bảng nào, API nội bộ (đồng bộ), sự kiện miền (bất đồng bộ),
sự kiện realtime, cache. Nghiệp vụ gốc: backend NestJS ở `../backend/src` (API: `../backend/API.md`,
schema: `../docs/DATABASE_SCHEMA.md`). Bản Java v1 (ít service hơn, đã chạy đúng, có test):
`../backend-java/services/*` — dùng làm **mã nguồn để tách ra**, không viết lại từ đầu.

Nguyên tắc:
1. **Database-per-service**: mỗi service có database riêng; **không** service nào đọc/ghi DB của service khác.
   Cột tham chiếu sang service khác chỉ là UUID, không có khóa ngoại.
2. **API public giữ nguyên** đường dẫn, method, status code, JSON của NestJS (frontend không phải sửa).
3. Cần dữ liệu ngay → **REST nội bộ** `/internal/**` (qua Eureka, header `X-Internal-Token`).
   Thay đổi dữ liệu ở service khác → **sự kiện miền** (outbox → Redis Stream `shopnova:events`).
   Đẩy tới trình duyệt → **Redis Pub/Sub** `shopnova:realtime` → notification-service.
4. Dữ liệu đọc nhiều của service khác → **cache Redis** (`@Cacheable`), xóa cache khi nhận sự kiện `*.changed`.

## 1. Bản đồ service

| Service | Cổng | Database | Bảng | Route public (qua gateway :3000) |
|---|---|---|---|---|
| config-server | 8888 | — | thư mục `config-repo/` | — |
| discovery-server | 8761 | — | Eureka | — |
| api-gateway | 3000 | — | — | định tuyến (xem `config-repo/api-gateway.yml`), `/api/health`, Swagger `/docs` |
| auth-service | 8101 | `auth_db` | `users`, `refresh_tokens` | `/api/auth/**`, `/api/users/**` |
| customer-service | 8102 | `customer_db` | `customer` | `/api/customers/**` (trừ giỏ hàng) |
| cart-service | 8103 | `cart_db` | `cart_item` | `/api/customers/me/cart/**` |
| category-service | 8104 | `category_db` | `category` | `/api/categories/**` |
| brand-service | 8105 | `brand_db` | `brand` | `/api/brands/**` |
| product-service | 8106 | `product_db` | `products`, `stock_reservation`, `stock_reservation_item` | `/api/products/**` (trừ comments) |
| shop-service | 8107 | `shop_db` | `shop` | `/api/shops/**` |
| campaign-service | 8108 | `campaign_db` | `campaign`, `campaign_product` | `/api/campaigns/**` |
| review-service | 8109 | `review_db` | `comment` | `/api/products/{productId}/comments`, `/api/comments/**` |
| coupon-service | 8110 | `coupon_db` | `coupon`, `user_coupon`, `coupon_redemption` | `/api/coupons/**` |
| order-service | 8111 | `order_db` | `orders`, `order_detail` | `/api/orders/**` |
| complaint-service | 8112 | `complaint_db` | `complaint` | `/api/complaints/**` |
| chat-service | 8113 | `chat_db` | `conversations`, `chat_messages` | `/api/chat/**` |
| media-service | 8114 | volume | file ảnh | `/api/uploads/**`, `/uploads/**` |
| notification-service | 8115 (+ Socket.IO 9092) | — | phòng Socket.IO | `/socket.io/**` |
| assistant-service | 8116 | — | — | `/api/assistant/**` |

Mọi service JPA còn có `outbox_event`, `processed_event` (do `common-messaging` tạo).

## 2. Quy ước chung

- Code dùng chung (KHÔNG sửa; cần đổi thì báo lại): `shared/common-web` (`@Public`, `@Roles`, `@CurrentUser AuthUser`,
  `ApiException`, `PageQuery`/`Paginated`, `@RateLimit`, `InternalClient` có timeout 3s/15s, lỗi JSON kiểu NestJS —
  message tự viết qua `@NotBlank(message = "...")` được giữ nguyên, message mặc định được ghép tên field),
  `shared/common-messaging` (`OutboxEventPublisher.publish(type, payload)` gọi TRONG `@Transactional`,
  `DomainEventHandler`, `RealtimePublisher`, cache Redis: `@Cacheable` / `@CacheEvict`, TTL 10 phút, key prefix
  `shopnova:cache:`; giá trị cache phải là kiểu serialize được bằng Jackson — record/DTO, KHÔNG cache entity JPA).
- **Cấu hình**: không viết cấu hình vào `src/main/resources/application.yml` của service (chỉ có tên + cổng + import
  Config Server). Cấu hình riêng → `config-repo/<tên-service>.yml`; cấu hình chung đã có ở `config-repo/application.yml`
  (datasource theo `shopnova.db-name`, Redis, Eureka, JWT, đặt tên cột camelCase có quote, forward headers...).
- Mọi route mặc định cần đăng nhập; `@Public` = không bắt buộc. POST trả **201** trừ khi NestJS có `@HttpCode(200)`
  (vd `auth/login`, `auth/refresh`, `coupons/validate`, `orders/payment-webhook`).
- **Tránh N+1**: dữ liệu lồng (vd `product.category`, `order.customer`, `comment.user`) lấy bằng **1 lời gọi batch
  mỗi response**. Service bị gọi lỗi khi chỉ ĐỌC → bỏ trống field lồng (null), trang vẫn trả về; khi GHI cần dữ liệu
  đó để kiểm tra → trả lỗi (503) như `InternalClient` ném ra.
- Gọi API ngoài (Gemini, Firebase): dùng `RestClient.builder()` / `java.net.http.HttpClient`, KHÔNG inject bean
  `RestClient.Builder` (đó là bản load-balanced có gắn secret nội bộ).
- Handler sự kiện phải idempotent về nghiệp vụ (consumer đã chống trùng theo event id).
- Mỗi service có `README.md`: chức năng, bảng, API public, API nội bộ cung cấp / gọi đi, sự kiện phát / nghe, cache.

## 3. API nội bộ (đồng bộ)

`UserDto` = `{ id, email, username, displayName, role, provider, firebaseUid, avatarUrl, isActive, createdAt, updatedAt }`.
Các DTO khác = JSON public của entity tương ứng (như NestJS trả ra), trừ khi ghi khác.

### auth-service
| Endpoint | Trả về | Người gọi |
|---|---|---|
| `GET /internal/users/{id}` | `UserDto` / 404 | customer, chat |
| `POST /internal/users/batch` `{ids}` | `UserDto[]` | customer, shop, review, complaint, chat |
| `GET /internal/users/first-admin` | `UserDto` admin tạo sớm nhất / 404 | chat |

### customer-service
| Endpoint | Trả về | Người gọi |
|---|---|---|
| `GET /internal/customers/by-user/{userId}` | `CustomerDto`, **tự tạo** nếu chưa có (lấy displayName/email từ auth) | order, auth (`user.customer` khi refresh) |
| `POST /internal/customers/batch` `{ids}` | `CustomerDto[]` | order |
| `POST /internal/customers/by-users` `{userIds}` | `CustomerDto[]` | auth (`GET /api/users` kèm `customer`) |
| `GET /internal/customers/count` | `{count}` | order (stats) |

### category-service / brand-service
| Endpoint | Trả về | Người gọi |
|---|---|---|
| `GET /internal/categories/{id}` | `{id, name, slug, parentId, isActive, specFields, deletedAt}` (kể cả đã xóa mềm) / 404 | product |
| `POST /internal/categories/batch` `{ids}` | danh sách như trên (kể cả đã xóa mềm) | product |
| `GET /internal/brands/{id}`, `POST /internal/brands/batch` `{ids}` | `{id, name, slug, logoUrl, isActive, deletedAt}` | product |

### product-service
| Endpoint | Trả về | Người gọi |
|---|---|---|
| `POST /internal/products/lookup` `{ids}` | `ProductSnapshot[]` sản phẩm **chưa xóa mềm** (kể cả `isActive=false`) | order, cart, campaign, chat, review |
| `GET /internal/products/{id}` | `ProductSnapshot` (chưa xóa mềm) / 404 | review, campaign |
| `GET /internal/products/count?categoryId=&brandId=` | `{count}` sản phẩm chưa xóa mềm (lọc tùy chọn) | category, brand (chặn xóa 409), order (stats) |
| `POST /internal/stock/reserve` `{reservationId, items[{productId, quantity}]}` | 200 `{reservationId, status}` / 400 hết hàng | order |
| `POST /internal/stock/release` `{reservationId}` | 200 `{reservationId, status}` | order (bù trừ) |

`ProductSnapshot` = `{ id, name, slug, sku, price, salePrice, stock, soldCount, thumbnailUrl, images, isActive,
approvalStatus, categoryId, brandId, shopId, shopOwnerId, shopName, shopSlug, shopStatus }` (`shop*` lấy từ cache
shop; null nếu sản phẩm của Sàn). Ngữ nghĩa reserve/release và job dọn 15 phút: giữ nguyên như v1
(`../backend-java/services/catalog-service/README.md`).

### shop-service
| Endpoint | Trả về | Người gọi |
|---|---|---|
| `GET /internal/shops/{id}` | `ShopDto` (không kèm owner) / 404 | chat, coupon |
| `GET /internal/shops/by-owner/{ownerId}` | `ShopDto` / 404 | product (seller), campaign, order (đơn của seller) |
| `POST /internal/shops/batch` `{ids}` | `ShopDto[]` | product, campaign, coupon |

### coupon-service
| Endpoint | Trả về | Người gọi |
|---|---|---|
| `POST /internal/coupons/redeem` `{reservationId, code, orderAmount, userId}` | `{couponId, code, discountAmount}` — kiểm tra như `validateCoupon` rồi `usedCount++` + ghi `coupon_redemption(status=reserved)` trong 1 transaction; gọi lại cùng `reservationId` → trả kết quả cũ | order (saga) |
| `POST /internal/coupons/release` `{reservationId}` | `{status}` — redemption `reserved` → `released`, `usedCount--` (idempotent) | order (bù trừ) |
| `POST /internal/coupons/batch` `{ids}` | `CouponDto[]` kể cả đã xóa mềm | order (`order.coupon`) |

### order-service
| Endpoint | Trả về | Người gọi |
|---|---|---|
| `GET /internal/orders/{id}` | `OrderDto` kèm `orderDetails` / 404 | complaint |
| `GET /internal/orders/purchased?userId=&productId=` | `{purchased}` — có đơn `delivered` chứa sản phẩm | review |
| `GET /internal/orders/by-customer/{customerId}` | `OrderDto[]` mới nhất trước | customer |

### Cho assistant-service (`/internal/assistant/**`)
Ở v1 assistant gọi 4 service "to" (catalog JOIN sẵn sản phẩm + danh mục + thương hiệu + shop + đánh giá + sự kiện).
Ở v2 mỗi endpoint nằm ở **service sở hữu dữ liệu** và chỉ trả dữ liệu bảng của mình; assistant-service tự ghép
(API Composition, xem `services/assistant-service/README.md`). Không endpoint nào gọi tiếp sang service khác, trừ
`cart` (hydrate giỏ y như route public). Tất cả bảo vệ bằng `InternalApiInterceptor` (`/internal/**`).

| Service | Endpoint | Trả về | Công cụ |
|---|---|---|---|
| product | `POST /internal/assistant/products/search` `{terms[{pattern, accented, categoryIds, brandIds, shopIds, required, feature}], minScore?, categoryIds?, brandId?, shopId?, minPrice?, maxPrice?, inStockOnly?, sort?, limit?}` | `{total, items: AssistantProductRow[]}` sản phẩm đang bán (chưa xóa mềm + `isActive` + `approved`) xếp theo điểm liên quan (khớp tên = 2, khớp mô tả / thuộc danh mục-thương hiệu-shop có tên khớp = 1) rồi `sort`; `categoryIds: []` = không kết quả | search, tra cứu sẵn, shop info |
| product | `POST /internal/assistant/products/resolve` `{keys}` (id hoặc slug, ≤ 500) | `AssistantProductRow[]` chưa xóa mềm, kể cả đang ẩn | chi tiết, đánh giá, sự kiện, tính tiền, đề xuất thao tác, chủ đề câu hỏi tiếp nối |
| category | `GET /internal/assistant/categories` | `[{id, name, parentId}]` chưa xóa mềm, theo tên | danh mục, lọc danh mục con, dò tên khớp từ khóa |
| brand | `GET /internal/assistant/brands` | `[{id, name}]` chưa xóa mềm, theo tên | như trên |
| shop | `GET /internal/assistant/shops` | `[{id, name, status, ratingAvg, ownerId}]` mọi shop, điểm cao trước | tên / chủ shop của sản phẩm và đơn, danh sách shop, dò tên |
| shop | `GET /internal/assistant/shops/info?name=` | `{id, name, description, status, ratingAvg, penaltyPoints, createdAt}` (tên chứa `name`, điểm cao nhất) / 404 | `get_shop_info` |
| shop | `GET /internal/assistant/shops/contact?name=` | `{id, name, ownerId}` shop `approved` đầu tiên (ILIKE) / 404 | contact_seller |
| campaign | `GET /internal/assistant/campaigns` | `{active: [{name, description, startDate, endDate, minDiscountPercent, products: [{productId, campaignPrice}]}], upcoming (≤ 5)}` | `list_active_campaigns` |
| campaign | `GET /internal/assistant/campaigns/by-product/{productId}` | `[{name, endDate, campaignPrice}]` sự kiện đang diễn ra, đăng ký `approved` | `get_product_detail` |
| review | `GET /internal/assistant/reviews/{productId}` | `{ratedCount, commentCount, distribution, recent, negative}` (200 bình luận gốc mới nhất) | `get_product_reviews` |
| review | `POST /internal/assistant/reviews/highlights` `{productIds}` (≤ 50) | `{"<productId>": {praise?, complaint?}}` | tóm tắt đánh giá trong kết quả tìm kiếm |
| coupon | `GET /internal/assistant/coupons?userId=&orderAmount=` | `{items: [{code, description, discount, minOrderAmount, endDate, remainingUses, alreadyUsedByYou}], rule}` | `list_active_coupons` |
| coupon | `POST /internal/assistant/coupons/evaluate` `{codes, orderAmount, userId?}` | `[{code, valid, discountAmount, reason?}]` — dùng đúng `validateCoupon`; `codes` rỗng = mọi mã đang hiệu lực | `estimate_checkout`, apply_coupon |
| order | `GET /internal/assistant/orders?userId=&status=&limit=` | `{totalOrders, items}` tóm tắt đơn (kèm `shopId`, assistant đổi thành tên shop) | `get_my_orders` |
| order | `GET /internal/assistant/orders/by-code?userId=&code=` | tóm tắt đơn kèm `id` của chính user / 404 | `get_order_by_code`, cancel_order, create_complaint |
| order | `POST /internal/assistant/orders/codes` `{ids}` (≤ 100) | `[{id, orderCode}]` | `get_my_complaints` |
| cart | `GET /internal/assistant/cart/{userId}` | giỏ đã hydrate như `GET /api/customers/me/cart` | `get_my_cart`, `estimate_checkout`, apply_coupon |
| complaint | `GET /internal/assistant/complaints?userId=` | `{items: [{subject, orderId, status, createdAt, staffReply, repliedAt}]}` 10 mới nhất | `get_my_complaints` |

`AssistantProductRow` = `{ id, slug, sku, name, description, price, salePrice, stock, soldCount, ratingAvg, reviewCount,
thumbnailUrl, firstImage, isActive, approvalStatus, categoryId, brandId, shopId }`.

## 4. Sự kiện miền (Redis Stream `shopnova:events`, phát qua outbox)

| Sự kiện | Phát bởi | Payload | Ai nghe → làm gì |
|---|---|---|---|
| `user.registered` | auth | `{userId, email, displayName}` | **customer**: tạo customer nếu chưa có (thay cho việc NestJS tạo cùng transaction) |
| `shop.approved` | shop | `{shopId, ownerId}` | **auth**: role `customer` → `seller` |
| `shop.changed` | shop | `{shopId}` (mọi thay đổi shop) | **product**, **campaign**, **coupon**: xóa cache shop |
| `category.changed` | category | `{categoryId}` | **product**: xóa cache category |
| `brand.changed` | brand | `{brandId}` | **product**: xóa cache brand |
| `product.deleted` | product | `{productId, deletedAt}` (xóa mềm) | **review**: xóa mềm comment của sản phẩm với CÙNG `deletedAt`. **campaign**: đăng ký `pending/approved` → `rejected` |
| `product.restored` | product | `{productId, deletedAt}` (mốc đã xóa) | **review**: khôi phục comment có đúng mốc `deletedAt` đó |
| `product.purged` | product | `{productId}` (xóa vĩnh viễn) | **review**: xóa hẳn comment. **campaign**: xóa đăng ký |
| `review.stats-changed` | review | `{productId, ratingAvg, reviewCount}` | **product**: cập nhật `ratingAvg`, `reviewCount` |
| `campaign.registration-approved` | campaign | `{registrationId, productId, campaignPrice}` | **product**: `salePrice = campaignPrice`, `isFeatured = true` (như NestJS) |
| `order.placed` | order | `{userId, customerId, reservationId, couponId, orderIds[], orders[{id, orderCode, createdAt, couponId}], totalAmount, earnedPoints, shippingPhone, shippingAddress}` | **customer**: phone/address nếu null, `loyaltyPoints += earnedPoints`. **cart**: xóa giỏ, realtime `cart:updated []`. **product**: reservation → confirmed. **coupon**: redemption → `confirmed`, ghi `orderId/orderCode/orderCreatedAt` (cho `usedOrder` trong kho voucher) |
| `order.cancelled` | order | `{orderId, userId, couponId, reservationId, items[{productId, quantity}]}` | **product**: `stock += q`, `soldCount -= q`. **coupon**: nếu redemption của `reservationId` gắn với `orderId` này → `released`, `usedCount--` |
| `order.delivered` | order | `{orderId, userId, shopId, sellerPayout, productIds[]}` | **shop**: `availableBalance += sellerPayout` nếu `shopId` ≠ null |
| `order.status-changed` | order | `OrderEventMessage {eventId, eventType, orderId, orderCode, userId, shopId, status, paymentStatus, totalAmount, occurredAt}` (ghi outbox ngay sau khi đổi trạng thái đã commit) | **notification**: thông báo cho khách (§8.2). **notification** cũng nghe `order.placed`, `order.cancelled` |

Consumer (`StreamEventConsumer`): consumer group = tên service, ACK khi mọi handler xong; lỗi → pending, thử lại mỗi 15s,
quá 10 lần → `shopnova:events:dead`. Handler ném `NonRetryableEventException` (dữ liệu sai) → sang `:dead` ngay. Bản ghi dead
giữ field gốc + `failedGroup`, `originalId`, `error`.

"Đã dùng mã" (`isUsedByMe`, kho voucher `used`, chặn dùng lại) ở coupon-service tính từ `coupon_redemption`
có status `reserved`/`confirmed` của user (NestJS tính từ đơn chưa hủy — cùng ý nghĩa).

## 5. Realtime (Redis Pub/Sub → notification-service → Socket.IO)

Giữ nguyên như v1: `order:new`, `order:updated`, `queue:status`, `queue:metrics` (order); `cart:updated` (cart);
`comment:new|updated|deleted` (review → phòng `product:{id}`); `complaint:new|replied` (complaint);
`chat:message` (chat). Phòng `user:{id}`, `admin:noc`, `product:{id}`; client gửi `product:subscribe|unsubscribe`.

## 6. Saga đặt hàng (order-service điều phối)

```
POST /api/orders → RateLimit → PoW (Redis) → hàng đợi FIFO (Redis, 1 worker toàn cụm) → worker:
 1. Idempotency-Key đã có đơn → trả đơn cũ
 2. customer  GET  /internal/customers/by-user/{userId}
 3. product   POST /internal/products/lookup           → tồn tại, isActive, không tự mua hàng shop mình, đủ kho
 4. coupon    POST /internal/coupons/redeem (nếu có mã) → discount, giữ lượt dùng
 5. product   POST /internal/stock/reserve              → trừ kho nguyên tử
 6. transaction cục bộ: orders + order_detail + outbox `order.placed`
 bù trừ khi lỗi ở bước sau: (5 lỗi) → coupon release; (6 lỗi) → stock release + coupon release
```
Hủy đơn → `order.cancelled`. Giao thành công → `order.delivered`.

## 7. Cache Redis (đề xuất tối thiểu)
- product-service: `categorySummary`, `brandSummary`, `shopSummary` (dùng khi lồng vào response và dựng snapshot),
  xóa theo `category.changed` / `brand.changed` / `shop.changed`.
- category-service, brand-service: danh sách public (`GET /api/categories`, `GET /api/brands`), xóa khi ghi.
- order-service: `couponSummary` cho `order.coupon` (xóa theo TTL).
- assistant-service: danh sách danh mục / thương hiệu / shop (`/internal/assistant/{categories,brands,shops}`) giữ trong
  bộ nhớ 60 s (không có DB nên không nghe sự kiện; lỗi → dùng bản cũ hoặc bỏ trống tên).

### Ghi chú bổ sung sau khi triển khai
- Giá trị cache phải là record/DTO hoặc `ArrayList`; list bất biến ở cấp ngoài cùng (`List.of`, `toList()`) không đọc lại
  được. Lỗi cache (Redis chết, dữ liệu hỏng) được `CacheErrorHandler` chung coi là cache miss, không gây 500.
- `CustomerDto` không còn `cartItems` (giỏ hàng thuộc cart-service).
- Thay cho khóa ngoại `ON DELETE SET NULL` giữa hai service: khi nhận `category.changed` / `brand.changed` mà service sở hữu
  trả 404 (đã xóa vĩnh viễn), product-service đặt `categoryId` / `brandId` của sản phẩm về null.

## 8. Redis Streams cho Lab 04 (giao tiếp bất đồng bộ, thay RabbitMQ)

Lab 04 dùng **Redis Streams** làm Message Broker (không còn RabbitMQ). Mọi stream nằm trên Redis của hệ thống
(`redis` trong `docker-compose.yml`, `localhost:6380` từ máy host). Producer = `XADD`, Consumer = `XREADGROUP` theo
**consumer group**, xử lý xong mới `XACK`. Nhờ consumer group, message gửi lúc Consumer đang tắt vẫn nằm chờ trong
stream (lag), bật lại thì nhận tiếp; message đã nhận mà chưa ACK nằm trong pending list và được xử lý lại.
Message lỗi chuyển sang stream `<tên stream>:dead`, đóng vai trò DLQ.

| RabbitMQ (cũ) | Redis Streams (hiện tại) |
|---|---|
| Queue | Stream (`XADD` / `XLEN`) |
| Consumer / `@RabbitListener` | Consumer group + `XREADGROUP` trên luồng riêng |
| ACK / requeue | `XACK` / pending list (`XPENDING`) |
| DLX / DLQ | stream `…:dead` (kèm `error`, `originalId`, `failedGroup`) |
| `RABBITMQ_LISTENER_AUTO_STARTUP=false` | `REDIS_DEMO_CONSUMER_ENABLED=false` hoặc `POST /api/orders/demo/consumer/stop` |

### 8.1 Demo trong order-service (`/api/orders/demo/**`)

| Phần | Endpoint | Stream | Field | Message |
|---|---|---|---|---|
| A – `@Async` | `POST /sync` (~6s), `POST /async` (~1s) | — | — | — |
| B – String | `POST /redis` (~1s) | `shopnova:demo:email` | `message` | `String` |
| C – JSON | `POST /redis-json` (~1s, body được `@Valid`) | `shopnova:demo:email-json` | `type=OrderEmailMessage`, `payload` | `OrderEmailMessage {orderCode, customerName, email, totalAmount}` (JSON bằng Jackson của Spring) |

- Producer `EmailProducer` (XADD, giữ ~1000 message mỗi stream). Consumer `EmailConsumer` (cùng order-service,
  consumer group `order-service-email`, consumer `email-consumer`) gọi `EmailService` mô phỏng gửi Email 5 giây.
- JSON sai dữ liệu / không đọc được → `shopnova:demo:email-json:dead`, ACK, không xử lý lại. Lỗi khác thử lại tối đa 3 lần
  rồi sang `…:dead`.
- Tạm dừng / chạy lại Consumer (Admin/Staff): `POST /api/orders/demo/consumer/stop`, `POST /api/orders/demo/consumer/start`,
  xem trạng thái `GET /api/orders/demo/consumer` → `{running, group, <stream>: {length, waiting, pending, dead}}`.
  Tắt ngay từ lúc khởi động: `REDIS_DEMO_CONSUMER_ENABLED=false` (`shopnova.demo.email-consumer-enabled`).
  Lệnh stop/start chỉ tác động instance nhận request.
- Redis lỗi khi gửi → `503 "Redis tạm thời không khả dụng, vui lòng thử lại sau."`.

### 8.2 Sự kiện đơn hàng order-service → notification-service

Dùng lại hạ tầng sự kiện miền ở §4 (transactional outbox + stream `shopnova:events`), không cần producer riêng.

| Thành phần | Giá trị |
|---|---|
| Nghiệp vụ | Thông báo đơn hàng cho khách: đặt hàng thành công, đổi trạng thái (xác nhận / đang giao / đã giao / thanh toán), hủy đơn |
| Producer | order-service ghi outbox: `order.placed`, `order.cancelled` (cùng transaction, đã có ở §4) và `order.status-changed` (ghi ngay sau khi `updateStatus`, shipper nhận/giao, webhook thanh toán, auto-confirm đã commit). `OutboxRelay` đẩy lên `shopnova:events` |
| Stream / consumer group | `shopnova:events` / `notification-service` (`StreamEventConsumer` của common-messaging). Group tạo lần đầu bắt đầu từ `$` (`shopnova.messaging.new-group-offset`) để không tạo thông báo cho đơn cũ |
| Consumer | `OrderEventHandler` → `OrderNotificationService` |
| Payload `order.status-changed` | `OrderEventMessage {eventId: UUID, eventType, orderId, orderCode, userId, shopId, status, paymentStatus, totalAmount, occurredAt}` |
| Chuẩn hóa | `order.placed` → mỗi đơn con trong `orders[]` một message (`eventId` = UUID v3 từ id sự kiện + `orderId`, `status=pending`); `order.cancelled` → `{orderId, userId, status=cancelled}` |
| Dead letter | `shopnova:events:dead` (field gốc + `failedGroup=notification-service`, `originalId`, `error`) |
| Kết quả | Thông báo lưu vào Redis `shopnova:notifications:{userId}` (list, 50 mới nhất) + `:unread`; đẩy Socket.IO `notification:new` vào phòng `user:{userId}`; đọc bằng `GET /api/notifications`, `PATCH /api/notifications/read-all` (notification-service) |
| Kiểm thử thủ công | `POST /api/orders/demo/order-event` (Admin/Staff): ghi một `OrderEventMessage` bất kỳ vào outbox với loại `order.status-changed` (chỉ notification-service nghe, nên dữ liệu thử không lọt vào handler `order.placed` / `order.cancelled` của service khác) |

Xử lý ở consumer:
1. Kiểm tra dữ liệu (`eventId`, `eventType` hợp lệ, `orderId`, `userId`, `status` ∈ enum, `totalAmount ≥ 0`); sai → `InvalidEventException`
   (là `NonRetryableEventException`) → chuyển ngay sang `shopnova:events:dead`, ACK.
2. Chống trùng: `SET shopnova:notifications:processed:{eventId} NX EX 7d`; trùng → bỏ qua (vẫn ACK).
3. **RestClient (đồng bộ)** `GET /internal/orders/{orderId}` của order-service: 404 hoặc `userId` không khớp chủ đơn → dead;
   503 → ném lỗi, sự kiện nằm pending, `StreamEventConsumer` thử lại mỗi 15s, quá 10 lần thì sang dead.
   Trạng thái trong thông báo lấy từ order-service (nguồn sự thật).
4. Lưu thông báo + emit realtime.

Xem stream bằng `redis-cli` (trong container `shopnova-ms-redis`):

```bash
docker exec shopnova-ms-redis redis-cli XINFO GROUPS shopnova:demo:email        # lag / pending của group
docker exec shopnova-ms-redis redis-cli XRANGE shopnova:demo:email-json:dead - +
docker exec shopnova-ms-redis redis-cli XREVRANGE shopnova:events:dead + - COUNT 5
```
