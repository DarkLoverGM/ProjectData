# VORTEX Stream — Nền tảng chia sẻ Video theo kiến trúc Microservices

- **Sinh viên:** Hồ Ngọc Quyên — MSSV 2124110090
- **Môn:** Lập trình Web 3 — Spring Boot & Microservices (Lab 01 → Lab 05)
- **Đề tài:** Nền tảng chia sẻ video: đăng / xem video, bình luận, livestream, hội viên kênh (Membership), Super Thanks, trang quản trị.

## 1. Microservices, Port và Database

| Service | Port | Database | Chức năng chính |
|---|---:|---|---|
| `auth-user-service` | 8081 | PostgreSQL `auth_db` | Đăng ký / đăng nhập (JWT), hồ sơ, theo dõi, chặn, thông báo. Consumer `stream:notifications` |
| `video-service` | 8082 | MongoDB `video_db` | Video, bình luận, phụ đề, tìm kiếm, studio. Consumer `stream:payment:super_thanks`; Producer `stream:media:transcode` |
| `payment-service` | 8083 | PostgreSQL `payment_db` | Gói hội viên, thanh toán MoMo / VNPay, Super Thanks, doanh thu. Demo `@Async` + Redis (Lab 04), `@Scheduled` (Lab 05) |
| `admin-service` | 8084 | PostgreSQL `admin_db` | Quản trị người dùng, video, báo cáo vi phạm, thống kê, giám sát hàng đợi |
| `live-service` | 8085 | MongoDB `live_db` | Livestream, chat trực tiếp |
| `media-service` (Node.js) | 8086 | — | Nén / chuyển mã video (Consumer `stream:media:transcode`) |
| `api-gateway` (Nginx) | **3001** | — | Cổng vào duy nhất, định tuyến `/api/**` tới từng service |
| `frontend` (ReactJS) | qua 3001 | — | Giao diện Client và Admin (`/admin`) |
| `redis` | 6379 | — | Message Broker (Redis Streams + Pub/Sub, AOF) |

Hai hệ quản trị CSDL: **PostgreSQL** (auth, payment, admin — mỗi service một database và tài khoản riêng) và **MongoDB** (video, live). Không service nào truy cập trực tiếp database của service khác.

## 2. Công nghệ

- Backend: Java 21, Spring Boot 3.2 (Web, Validation, Data MongoDB, JDBC, Security + JWT, WebSocket), Spring **RestClient**, Jedis (Redis Streams), SLF4J/Logback.
- Message Broker: **Redis Streams** (dùng thay RabbitMQ theo yêu cầu đề tài).
- Frontend: ReactJS 19, React Router 7, TailwindCSS.
- Hạ tầng: Docker Compose, Nginx API Gateway, PostgreSQL 16, MongoDB 7, Redis 7.

Cấu trúc package mỗi service: `controller`, `service`, `repository`, `entity`, `dto`, `config`, `worker` (Consumer), `client` dùng chung trong module `contracts` (`InternalEventClient`). Module `common-lib` chứa cấu hình chung: `GlobalExceptionHandler`, `CorsConfig`, `RedisBroker`, bảo mật JWT.

## 3. Giao tiếp giữa các Microservices

### 3.1 Đồng bộ — RestClient
`contracts/.../internal/InternalEventClient` dùng Spring `RestClient`, địa chỉ service khai báo trong `application.properties` (`app.services.*-url`), xác thực nội bộ bằng header `X-Internal-Secret`. Lỗi từ service phụ thuộc được chuyển thành `ApiException` (giữ HTTP status / thông báo), không kết nối được → `502`.

| Service gọi | Service được gọi | Mục đích |
|---|---|---|
| payment | auth-user | Lấy thông tin người mua / chủ kênh khi checkout và khi xác nhận thanh toán |
| payment | video | Kiểm tra video khi gửi Super Thanks |
| video, live, admin | auth-user | Thông tin người dùng, danh sách chặn / cấm |
| video, auth-user | payment | Kiểm tra hội viên, tên gói hội viên |
| admin | tất cả | Health check cụm, thống kê |

### 3.2 Bất đồng bộ — Redis Streams (thay RabbitMQ)

| RabbitMQ | Redis Streams trong dự án |
|---|---|
| Queue | Stream + Consumer Group (`cg-*`) |
| Routing Key / loại Message | Tên Stream + trường `type` |
| ACK / Unacked | `XACK` / Pending Entries List |
| Dead Letter Queue | Stream `*:dlq` |
| Message Converter JSON | Trường `payload` chứa JSON (Jackson) |
| `auto-startup=false` | `REDIS_CONSUMERS_ENABLED=false` |

| Stream | Producer | Consumer | Kết quả |
|---|---|---|---|
| `stream:notifications` | video, live, admin, payment | auth-user-service | Lưu thông báo, đẩy realtime |
| `stream:payment:super_thanks` | payment | video-service | Tạo bình luận Super Thanks |
| `stream:media:transcode` | video | media-service | Nén video |
| `stream:demo:email` | payment (demo) | payment (demo) | Mô phỏng gửi Email |

Độ tin cậy:
- Consumer Group tạo từ offset `0`, Redis bật AOF → Message gửi lúc Consumer dừng vẫn được lưu và xử lý khi chạy lại; khi khởi động Consumer xử lý lại các Message còn pending.
- Xử lý lỗi hoặc Message không hợp lệ → chuyển vào DLQ kèm thông tin lỗi.
- **Chống xử lý trùng:** mỗi Message có `eventId`; Consumer giữ khóa `processed:{group}:{eventId}` (TTL 7 ngày). Super Thanks dùng `eventId = super_thanks:{orderId}` và còn được kiểm tra theo `orderId` trong MongoDB.

## 4. Quy trình nghiệp vụ (kết hợp RestClient + Redis)

1. **Đăng ký hội viên kênh:** checkout (RestClient lấy thông tin kênh) → thanh toán MoMo / VNPay → callback xác nhận → gia hạn hội viên → Redis `stream:notifications` gửi thông báo cho người mua và chủ kênh.
2. **Gửi Super Thanks:** checkout (RestClient kiểm tra video, chủ kênh) → thanh toán → Redis `stream:payment:super_thanks` → video-service tạo bình luận Super Thanks (realtime) + thông báo qua `stream:notifications`.
3. **Đăng video:** video-service lưu video → Redis `stream:media:transcode` → media-service nén video; `stream:notifications` báo người theo dõi.
4. **Nhắc gia hạn hội viên (`@Scheduled`, 08:00 hằng ngày):** payment-service tìm hội viên hết hạn trong 3 ngày → RestClient lấy tên kênh → Redis gửi thông báo (eventId cố định nên không gửi trùng).

Chức năng quản lý (CRUD, tìm kiếm, lọc, phân trang): người dùng, video, bình luận, phụ đề, tag, gói hội viên, đơn thanh toán, báo cáo vi phạm, thông báo. Chi tiết API: [API.md](API.md).

## 5. Chạy dự án

```bash
cp .env.example .env          # tùy chọn, có giá trị mặc định cho môi trường dev
docker compose up -d --build  # toàn bộ hệ thống
```

- Ứng dụng: http://localhost:3001 — trang quản trị: http://localhost:3001/admin
- Tạm dừng Consumer để kiểm thử Message nằm chờ: `REDIS_CONSUMERS_ENABLED=false docker compose up -d`
- Xem hàng đợi: `GET http://localhost:3001/api/payments/demo/queues`, hoặc `docker exec -it yt-redis redis-cli XINFO GROUPS stream:notifications`
- Postman Collection: [postman/VORTEX-Lab-Microservices.postman_collection.json](postman/VORTEX-Lab-Microservices.postman_collection.json)
- Dữ liệu mẫu: `server-java/seed/*.jsonl` (tự nạp khi `APP_SEED_ENABLED=true`); script tạo database / phân quyền: `docker/`.
- Hướng dẫn backend chi tiết: [server-java/README.md](server-java/README.md)

## 6. Đối chiếu yêu cầu Lab

| Lab | Yêu cầu | Thực hiện |
|---|---|---|
| 01 | Nhiều Spring Boot service, REST API JSON, gọi API giữa service, frontend gọi API, Git | 6 service + gateway, `InternalEventClient`, frontend React |
| 02 | Database riêng mỗi service, 2 hệ CSDL, Entity / Repository / Service / Controller, CRUD, `.env` không đưa lên Git | PostgreSQL + MongoDB, database-per-service có tài khoản riêng, `.env` trong `.gitignore` |
| 03 | DTO (record), Validation, Exception Handling, RestClient, quy trình liên service, CORS tập trung, React kết nối API, Admin CRUD | `dto/*` (record + `@Valid`), `GlobalExceptionHandler`, `CorsConfig`, RestClient, trang Admin |
| 04 | `@Async`, Message Broker, Producer / Consumer String + JSON, Consumer ngừng / chạy lại, Message không hợp lệ | `/api/payments/demo/*`, Redis Streams, `REDIS_CONSUMERS_ENABLED`, DLQ |
| 05 | 4–6 service, RestClient + Broker trong ≥ 2 quy trình, chống trùng Message, `@Scheduled`, Logging, README, Postman | Mục 1–5 ở trên, `MembershipExpiryScheduler`, `processed:*` keys, SLF4J |
