# ShopNova – Microservices v2 (database-per-service)

> **Sinh viên:** _(Họ tên – MSSV – Lớp)_ · **Đề tài:** Sàn thương mại điện tử C2C ShopNova (Lập trình Web 3 – Spring Boot & Microservices)

Backend thương mại điện tử C2C ShopNova viết bằng **Spring Boot 4.2 + Spring Cloud 2026.0** (Java 21),
chia thành **16 microservice nghiệp vụ**, **mỗi service một database riêng** và chỉ sở hữu bảng của mình.
API public giữ nguyên như bản backend NestJS gốc (dự án bên ngoài, không nằm trong repo này) nên frontend
Next.js (cũng là dự án riêng) dùng được ngay qua gateway
(`NEXT_PUBLIC_API_URL=http://localhost:3000/api`, `NEXT_PUBLIC_SOCKET_URL=http://localhost:3000`).

> Các đường dẫn `../backend`, `../backend-java`, `../docs` nhắc tới trong `docs/CONTRACTS.md` là các dự án
> tham chiếu bên ngoài (bản NestJS gốc và bản Java v1 gom 7 service), không đi kèm repo này.

**Công nghệ:** Java 21 · Spring Boot 4.2 (Web MVC, Data JPA, Validation, Actuator) · Spring Cloud 2026.0
(Netflix Eureka, LoadBalancer, Gateway WebFlux, Config Server) · RestClient · PostgreSQL 17 · Redis 7 (Streams,
Pub/Sub, cache) · RabbitMQ 4 (Spring AMQP, Lab 04) · Socket.IO · springdoc-openapi · JUnit 5 + Mockito · Docker Compose.

## Kiến trúc

```mermaid
flowchart TB
    FE["Frontend Next.js :3001"] --> GW["API Gateway :3000<br/>Spring Cloud Gateway"]
    CFG["Config Server :8888<br/>config-repo/"] -. cấu hình .-> GW
    EU["Eureka :8761"] -. đăng ký / tìm service .-> GW

    GW --> AUTH[auth] & CUS[customer] & CART[cart] & CAT[category] & BR[brand] & PRO[product]
    GW --> SHOP[shop] & CAM[campaign] & REV[review] & COU[coupon] & ORD[order]
    GW --> COM[complaint] & CHAT[chat] & MED[media] & AS[assistant]
    GW -->|/socket.io| NOTI[notification]

    AUTH --- d1[(auth_db)]
    CUS --- d2[(customer_db)]
    CART --- d3[(cart_db)]
    CAT --- d4[(category_db)]
    BR --- d5[(brand_db)]
    PRO --- d6[(product_db)]
    SHOP --- d7[(shop_db)]
    CAM --- d8[(campaign_db)]
    REV --- d9[(review_db)]
    COU --- d10[(coupon_db)]
    ORD --- d11[(order_db)]
    COM --- d12[(complaint_db)]
    CHAT --- d13[(chat_db)]

    R[("Redis<br/>Streams: sự kiện · Pub/Sub: realtime · Cache")]
    AUTH & CUS & CART & CAT & BR & PRO & SHOP & CAM & REV & COU & ORD & COM & CHAT -. outbox .-> R
    R --> NOTI
```

| Service | Cổng | Database | Bảng sở hữu |
|---|---|---|---|
| config-server | 8888 | — | `config-repo/*.yml` |
| discovery-server | 8761 | — | Eureka registry |
| api-gateway | 3000 | — | — |
| auth-service | 8101 | `auth_db` | `users`, `refresh_tokens` |
| customer-service | 8102 | `customer_db` | `customer` |
| cart-service | 8103 | `cart_db` | `cart_item` |
| category-service | 8104 | `category_db` | `category` |
| brand-service | 8105 | `brand_db` | `brand` |
| product-service | 8106 | `product_db` | `products`, `stock_reservation`, `stock_reservation_item` |
| shop-service | 8107 | `shop_db` | `shop` |
| campaign-service | 8108 | `campaign_db` | `campaign`, `campaign_product` |
| review-service | 8109 | `review_db` | `comment` |
| coupon-service | 8110 | `coupon_db` | `coupon`, `user_coupon`, `coupon_redemption` |
| order-service | 8111 | `order_db` | `orders`, `order_detail` |
| complaint-service | 8112 | `complaint_db` | `complaint` |
| chat-service | 8113 | `chat_db` | `conversations`, `chat_messages` |
| media-service | 8114 | volume ảnh | — |
| notification-service | 8115 (+9092 Socket.IO) | — | — |
| assistant-service | 8116 | — | — (ghép dữ liệu của 10 service qua `/internal/assistant/**`) |

Hợp đồng đầy đủ (API nội bộ, sự kiện, saga, cache): [docs/CONTRACTS.md](docs/CONTRACTS.md).
Mỗi service có `README.md` riêng.

## Các mẫu (pattern) microservices được dùng

| Pattern | Ở đâu |
|---|---|
| **Database per service** | 13 database, không service nào truy cập DB của service khác (không có khóa ngoại chéo) |
| **API Gateway** | `infrastructure/api-gateway` – một cổng vào, CORS, gom Swagger tại `/docs`, chặn `/internal/**` |
| **Service Discovery** | Eureka – service gọi nhau bằng tên (`lb://product-service`), không hard-code IP |
| **Externalized / Centralized Configuration** | Config Server đọc `config-repo/`: cấu hình chung + từng service |
| **Synchronous communication** | REST nội bộ `/internal/**` có client-side load balancing, timeout, header bí mật nội bộ |
| **Asynchronous messaging (Event-driven)** | Sự kiện miền qua Redis Streams, consumer group cho từng service, at-least-once + chống trùng |
| **Transactional Outbox** | Sự kiện ghi vào bảng `outbox_event` cùng transaction với dữ liệu, relay đẩy lên Redis |
| **Idempotent Consumer** | Bảng `processed_event` – một sự kiện chỉ được xử lý một lần cho mỗi handler |
| **Saga (orchestration) + Compensating transaction** | Đặt hàng: order-service điều phối customer → product → coupon → tồn kho; lỗi thì bù trừ (trả mã, trả kho) |
| **Saga (choreography)** | Hủy đơn / giao hàng / xóa sản phẩm: service phát sự kiện, các service khác tự phản ứng |
| **CQRS-lite / Cache-aside** | Dữ liệu đọc nhiều của service khác (category, brand, shop, coupon) cache trên Redis, xóa khi nhận `*.changed` |
| **API Composition** | Response lồng dữ liệu nhiều service (vd sản phẩm kèm danh mục, thương hiệu, shop) ghép bằng 1 lời gọi batch / service; trợ lý AI ghép kết quả công cụ từ `/internal/assistant/**` của product, category, brand, shop, campaign, review, coupon, order, cart, complaint |

## Chạy bằng Docker Compose

```bash
cd backend-microservices
# (tuỳ chọn) tạo file .env để ghi đè biến môi trường — KHÔNG commit file .env:
#   DB_PASSWORD, JWT_ACCESS_SECRET, JWT_REFRESH_SECRET, INTERNAL_API_SECRET, GEMINI_API_KEY, CORS_ORIGIN, GATEWAY_PORT...
docker compose up -d --build      # lần đầu build lâu (16 image)
```

Giá trị mặc định trong `docker-compose.yml` / `config-repo/` chỉ là placeholder cho môi trường dev
(`change-me-...`); khóa thật (Gemini, Firebase, webhook) chỉ truyền qua biến môi trường.

- API: http://localhost:3000/api — Swagger gộp: http://localhost:3000/docs
- Eureka: http://localhost:8761 — Config Server: http://localhost:8888/product-service/default
- PostgreSQL `localhost:5433` (13 database), Redis `localhost:6380`.
- Mỗi service giới hạn heap 192MB để 16 service + hạ tầng chạy vừa máy ~8GB RAM trống.
- Gateway dùng cổng 3000 giống backend NestJS: tắt backend NestJS trước hoặc đặt `GATEWAY_PORT`.

## Chạy khi phát triển (không Docker cho service)

```bash
docker compose up -d postgres redis
mvn -q install -DskipTests
java -jar infrastructure/config-server/target/config-server-2.0.0-SNAPSHOT.jar &   # chạy tại thư mục này (đọc ./config-repo)
java -jar infrastructure/discovery-server/target/discovery-server-2.0.0-SNAPSHOT.jar &
java -jar infrastructure/api-gateway/target/api-gateway-2.0.0-SNAPSHOT.jar &
java -Xmx256m -jar services/auth-service/target/auth-service-2.0.0-SNAPSHOT.jar &
# ... các service còn lại
```

Thứ tự khởi động (Lab 06): PostgreSQL/Redis (+ RabbitMQ nếu dùng) → config-server → discovery-server →
các service nghiệp vụ → api-gateway. Config Server phải chạy tại thư mục gốc repo (đọc `./config-repo/`),
hoặc đặt `CONFIG_REPO=file:/đường/dẫn/config-repo/`.

## Đối chiếu yêu cầu Lab 01–06

| Lab | Yêu cầu chính | Đáp ứng trong dự án |
|---|---|---|
| 01 | Các Spring Boot service độc lập, REST API JSON, gọi nhau bằng RestClient | 16 service trong `services/`, mỗi service một module Maven; RestClient dùng chung ở `shared/common-web/.../CommonWebAutoConfiguration.java` + `internal/InternalClient.java` |
| 02 | Database + Entity + Repository/Service/Controller CRUD | 13 database PostgreSQL (`docker/init-databases.sql`), JPA entity/repository trong từng service; CRUD vd. `services/product-service/.../ProductController.java` |
| 03 | DTO, Validation, Exception Handling, quy trình nghiệp vụ liên service, CORS | DTO/record + `jakarta.validation`; lỗi tập trung `shared/common-web/.../error/GlobalExceptionHandler.java`; đặt hàng gọi customer/product/coupon/shop qua `services/order-service/.../client/*Client.java`; CORS tập trung ở gateway (`config-repo/api-gateway.yml`) |
| 04 | Giao tiếp bất đồng bộ (RabbitMQ / @Async) | Xem mục [Lab 04 – RabbitMQ](#lab-04--rabbitmq) bên dưới; ngoài ra sự kiện miền qua Redis Streams + Outbox (`shared/common-messaging`) |
| 05 | Hoàn thiện giai đoạn 1: kiến trúc, DB riêng, REST API, sync + async, kiểm thử, tài liệu, GitHub | Bảng service/cổng/database ở trên; tài liệu hợp đồng `docs/CONTRACTS.md`; unit test `services/*/src/test/**` (`mvn test`); tác vụ định kỳ `@Scheduled` (vd. `product-service/.../stock/StockReservationCleanup.java`) |
| 06 | Eureka, Load Balancing, API Gateway, Config Server | Mục [Demo Lab 06](#demo-lab-06) bên dưới |

### Lab 04 – RabbitMQ

Chi tiết Exchange / Queue / Routing Key, Producer – Consumer, DTO JSON và cách kiểm thử qua RabbitMQ Management
được mô tả trong [docs/CONTRACTS.md](docs/CONTRACTS.md).

### Demo Lab 06

| Thành phần | Ở đâu |
|---|---|
| Eureka Server | `infrastructure/discovery-server` – `@EnableEurekaServer`, `register-with-eureka=false`, `fetch-registry=false` |
| Eureka Client | mọi service (qua `shared/common-web` → `spring-cloud-starter-netflix-eureka-client`); `defaultZone`, `prefer-ip-address` khai báo tập trung ở `config-repo/application.yml` |
| Load Balancing | `@LoadBalanced RestClient.Builder` trong `CommonWebAutoConfiguration`; gọi nhau bằng `http://<tên-service>` (`InternalClient`); gateway dùng `lb://<tên-service>` |
| API Gateway | `infrastructure/api-gateway` + route `lb://...` cho 15 service, CORS tập trung, chặn `/internal/**`: `config-repo/api-gateway.yml` |
| Config Server | `infrastructure/config-server` – `@EnableConfigServer`, profile `native`, đọc `config-repo/`; service nạp bằng `spring.config.import=configserver:...` |

**1. Eureka** — mở http://localhost:8761: thấy `API-GATEWAY`, `PRODUCT-SERVICE`, `ORDER-SERVICE`, ... ở trạng thái UP.

**2. Load Balancing với 2 instance product-service** — endpoint minh họa
`GET /api/products/instance` (`services/product-service/.../instance/InstanceController.java`) trả về cổng + host của
instance đã xử lý request.

```bash
# Chạy cục bộ: instance 1 (cổng mặc định 8106) và instance 2 (cổng 8126), cùng mã nguồn, cùng tên service
java -jar services/product-service/target/product-service-2.0.0-SNAPSHOT.jar &
java -jar services/product-service/target/product-service-2.0.0-SNAPSHOT.jar --server.port=8126 &
#  (hoặc: mvn -pl services/product-service spring-boot:run "-Dspring-boot.run.arguments=--server.port=8126")

# Docker Compose: thêm 1 container product-service thứ hai (cùng cổng 8106 nhưng khác IP/host)
docker compose run -d --name shopnova-ms-product-2 product-service

# Gọi nhiều lần qua gateway -> kết quả luân phiên giữa 2 instance
for i in 1 2 3 4; do curl -s http://localhost:3000/api/products/instance; echo; done
```

Tắt một instance (Ctrl+C / `docker stop shopnova-ms-product-2`): sau khi Eureka và cache của LoadBalancer cập nhật
(~30–60 giây) mọi request chuyển sang instance còn lại; thêm instance mới (vd. `--server.port=8127`) không cần sửa mã.

**3. API Gateway** — Frontend chỉ biết `http://localhost:3000`:
`GET http://localhost:3000/api/products`, `GET http://localhost:3000/api/categories`,
`GET http://localhost:3000/api/health`, Swagger gộp `http://localhost:3000/docs`.

**4. Config Server** — `GET http://localhost:8888/product-service/default` trả về nội dung `config-repo/application.yml`
+ `config-repo/product-service.yml`. Thuộc tính `app.message` khai báo tập trung trong `config-repo/product-service.yml`:

```bash
curl http://localhost:3000/api/products/message     # Welcome to Product Service (từ Config Server)
# sửa app.message trong config-repo/product-service.yml, rồi làm mới không cần restart (@RefreshScope):
curl -X POST http://localhost:8106/actuator/refresh  # chạy cục bộ; với Docker dùng: docker compose restart product-service
curl http://localhost:3000/api/products/message     # nội dung mới
```

(Hoặc khởi động lại product-service như hướng dẫn Lab 06.)

## Câu hỏi thường gặp khi bảo vệ

**"Microservices mà dùng chung một PostgreSQL?"** — Một *server* PostgreSQL chứa 13 *database* độc lập
(database-per-service ở mức logic). Mỗi service chỉ có connection string tới database của mình, không có
khóa ngoại hay JOIN chéo. Muốn tách vật lý chỉ cần đổi `DB_HOST` của service đó trong Config Server — code không đổi.
Đây là cách phổ biến ở môi trường dev/đồ án để tiết kiệm tài nguyên.

**"Không có transaction chung thì đặt hàng sao đảm bảo không bán âm kho?"** — Saga: product-service trừ kho
nguyên tử (`UPDATE ... WHERE stock >= q`) và ghi *reservation*; nếu bước sau lỗi, order-service gọi bù trừ trả kho
và trả lượt dùng mã. Reservation bỏ dở quá 15 phút tự được trả.

**"Sự kiện bị mất nếu Redis chết thì sao?"** — Transactional Outbox: sự kiện nằm trong DB của service cho tới khi
đẩy được lên Redis; consumer chỉ ACK sau khi xử lý xong, lỗi thì xử lý lại (quá 10 lần chuyển sang stream `:dead`).

**"Sao dữ liệu không cập nhật ngay?"** — Nhất quán sau cùng (eventual consistency) là đặc trưng của microservices:
vd hủy đơn thì kho được cộng lại sau vài trăm mili giây qua sự kiện `order.cancelled`.

**"Service A cần dữ liệu của B thì làm sao khi không được đọc DB của B?"** — Gọi API nội bộ của B (đồng bộ),
hoặc giữ bản cache/bản sao cập nhật bằng sự kiện của B.

**"Sao dùng Redis mà không dùng Kafka/RabbitMQ?"** — Redis Streams có consumer group, ACK, pending list — đủ
ngữ nghĩa at-least-once cho quy mô đồ án, đồng thời dùng luôn làm cache và Pub/Sub realtime, nhẹ hơn chạy thêm
một broker. Đổi sang Kafka chỉ phải thay `common-messaging`, code nghiệp vụ không đổi.
Từ Lab 04, dự án dùng **thêm** RabbitMQ cho luồng order-service → notification-service (thông báo đơn hàng,
email demo) và demo `@Async`; sự kiện miền giữa các service vẫn đi qua Redis Streams + Outbox. Chi tiết: `docs/CONTRACTS.md` §8.
