# VORTEX Stream — API & Realtime Reference

Tài liệu tổng hợp toàn bộ **REST API**, **WebSocket**, **Internal Service-to-Service API**, và **Redis Streams / Pub/Sub** đang hoạt động trong hệ thống Microservices.

- **Entry Point (API Gateway)**: `http://localhost:3001` (`yt-api-gateway`)
- **Frontend Container**: `yt-frontend` (React SPA + Static Admin Panel `/admin/`)
- **Xác thực**: JWT lưu trong HttpOnly Cookie (`token` 15 phút, `refreshToken` 7 ngày) hoặc header `Authorization: Bearer <token>`.
- **Bảo mật nội bộ**: Mọi route `/internal/**` đều yêu cầu header `X-Internal-Secret` và bị API Gateway chặn từ bên ngoài (`403 Forbidden`).

---

## 1. Auth & User Service (`auth-user-service:8081` — PostgreSQL `auth_db`)

### 1.1 Xác thực & Tài khoản (`/api/user`, `/api/auth`)
| Method | Endpoint | Auth | Mô tả |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/user/login` | Public | Đăng nhập email/password, cấp JWT cookie |
| `POST` | `/api/user/register/send-code` | Public | Gửi mã xác minh email 6 số khi đăng ký |
| `POST` | `/api/user/register` | Public | Đăng ký tài khoản mới + tạo thư viện mặc định |
| `POST` | `/api/user/token-refresh` | Cookie | Làm mới access token từ `refreshToken` |
| `GET` | `/api/user/token-status` | Public | Kiểm tra trạng thái & thời hạn token hiện tại |
| `POST` | `/api/user/logout` | Public | Đăng xuất, xoá JWT cookie |
| `GET` | `/api/auth/google` | Public | Bắt đầu luồng OAuth2 Google |
| `GET` | `/api/auth/google/callback` | Public | Callback Google OAuth2 |
| `POST` | `/api/auth/firebase` | Public | Đăng nhập bằng Firebase ID Token |

### 1.2 Hồ sơ, Mật khẩu & Captcha (`/api/user`)
| Method | Endpoint | Auth | Mô tả |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/user/userinfo` | User | Lấy thông tin tài khoản đang đăng nhập |
| `GET` | `/api/user/userdata/{id}` | Public | Lấy thông tin kênh công khai & số follower |
| `POST` | `/api/user/update` | User | Cập nhật username, email, avatar, banner (multipart) |
| `POST` | `/api/user/change-password` | User | Đổi mật khẩu (cần mật khẩu cũ) |
| `POST` | `/api/user/find-user` / `/forgot-password/request` | Public | Yêu cầu OTP quên mật khẩu qua email |
| `POST` | `/api/user/forgot-password/resend-otp` | Public | Gửi lại OTP quên mật khẩu |
| `POST` | `/api/user/forgot-password/verify` | Public | Xác minh OTP quên mật khẩu |
| `POST` | `/api/user/forgot-password/reset` | Public | Đặt lại mật khẩu mới sau khi xác minh OTP |
| `GET` | `/api/user/create-captcha` | Public | Tạo ảnh SVG Captcha |
| `POST` | `/api/user/verify-captcha` | Public | Kiểm tra mã Captcha |
| `POST` | `/api/user/captcha/solve` | Public | Xác nhận giải Captcha |
| `POST` | `/api/device` | Public | Ghi nhận thông tin thiết bị client |

### 1.3 Theo dõi, Chặn, Báo cáo & Thông báo
| Method | Endpoint | Auth | Mô tả |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/follow/{id}` | User | Kiểm tra đã follow kênh `{id}` chưa |
| `POST` | `/api/follow/{id}` | User | Follow kênh `{id}` (gửi thông báo tới chủ kênh) |
| `DELETE` | `/api/follow/{id}` | User | Unfollow kênh `{id}` |
| `POST` | `/api/user/block/{id}` (hoặc `/api/blockUser/{id}`) | User | Chặn user (ẩn video khỏi feed/search) |
| `DELETE` | `/api/user/block/{id}` (hoặc `/api/blockUser/{id}`) | User | Bỏ chặn user |
| `POST` | `/api/user/report/{id}` (hoặc `/api/report/user/{id}`) | User | Báo cáo tài khoản vi phạm |
| `GET` | `/api/user/notification` | User | Danh sách thông báo của user |
| `GET` | `/api/user/notification/{id}` | User | Chi tiết 1 thông báo |
| `GET` | `/api/user/notification/unread/count` | User | Số lượng thông báo chưa đọc |
| `POST` | `/api/user/notification/read/{id}` | User | Đánh dấu đã đọc 1 thông báo |
| `POST` | `/api/user/notification/read-all` | User | Đánh dấu đã đọc toàn bộ thông báo |
| `DELETE` | `/api/user/notification/{id}` | User | Xoá 1 thông báo |
| `POST` | `/api/user/push-token` | User | Lưu FCM push token của trình duyệt |
| `DELETE` | `/api/user/push-token` | Public | Gỡ FCM push token |

---

## 2. Video Service (`video-service:8082` — MongoDB `video_db`)

### 2.1 Video, Xem, Tương tác & Thư viện (`/api/videos`, `/api/video`)
| Method | Endpoint | Auth | Mô tả |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/videos/upload` | User | Upload video + thumbnail + tags + phụ đề, đẩy queue nén & HLS ABR |
| `GET` | `/api/videos/all` (hoặc `/more`) | Optional | Danh sách video `main` & `short` công khai (lọc user đã chặn) |
| `GET` | `/api/videos/watch/{slug}/{id}` | Optional | Lấy thông tin phát video (kiểm tra quyền hội viên nếu `membersOnly`) |
| `GET` | `/api/videos/user/{id}` | Public | Danh sách video công khai của 1 kênh |
| `GET` | `/api/videos/next/{videoId}` | Public | Video tiếp theo (`?exclude=id1,id2`) |
| `GET` | `/api/videos/prev/{videoId}` | Public | Video trước đó (`?exclude=id1,id2`) |
| `POST` | `/api/videos/viewlike/{slug}/{id}/{action}` | Optional | Ghi nhận `view`, `like`, `dislike` |
| `GET` | `/api/videos/viewlike/{slug}/{id}/stat` | Optional | Thống kê view/like/dislike & trạng thái reaction của user |
| `GET` | `/api/videos/library` | User | Danh sách video đã lưu trong thư viện |
| `GET` | `/api/videos/library/{videoId}` | User | Kiểm tra video đã lưu chưa |
| `POST` | `/api/videos/library` | User | Lưu video vào thư viện |
| `DELETE` | `/api/videos/library/{videoId}` | User | Xoá video khỏi thư viện |

### 2.2 Bình luận & Phụ đề
| Method | Endpoint | Auth | Mô tả |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/videos/comments/{videoId}` | Optional | Danh sách bình luận 2 tầng + huy hiệu hội viên + Super Thanks |
| `POST` | `/api/videos/comments/{videoId}` | User | Đăng bình luận hoặc trả lời bình luận |
| `POST` | `/api/videos/comments/{commentId}/reaction/{action}` | User | Like / dislike bình luận |
| `POST` | `/api/blockComment/{commentId}/{videoId}` | User | Báo cáo bình luận vi phạm |
| `GET` | `/api/videos/subtitles/{videoId}` | Public | Lấy danh sách phụ đề của video |
| `PUT` | `/api/videos/subtitles/{videoId}/{lang}` | User | Tạo/cập nhật phụ đề (`.vtt`/`.srt` cues) |
| `DELETE` | `/api/videos/subtitles/{videoId}/{lang}` | User | Xoá phụ đề theo ngôn ngữ |

### 2.3 Tìm kiếm Fuzzy & Tag (`/api/search`, `/api/tag`)
| Method | Endpoint | Auth | Mô tả |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/search?q=...` | Optional | Fuzzy Search không dấu + Damerau-Levenshtein (title, kênh, tag, mô tả) |
| `GET` | `/api/search/suggest?q=...&limit=6` | Public | Gợi ý tìm kiếm realtime khi đang gõ |
| `GET` | `/api/tag` | Public | Danh sách tag phổ biến |
| `GET` | `/api/tag/suggest?q=...` | Public | Gợi ý tag khi upload video |
| `GET` | `/api/tag/{slug}` | Public | Lọc video theo tag |

### 2.4 Creator Studio (`/api/studio`)
| Method | Endpoint | Auth | Mô tả |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/studio/videos` | User | Danh sách video của creator (gồm cả private/blocked) |
| `GET` | `/api/studio/videos/{id}` | User | Chi tiết video & lịch sử kiểm duyệt trong Studio |
| `PATCH` | `/api/studio/videos/{id}` | User | Sửa thông tin, visibility, `membersOnly`, tags |
| `POST` | `/api/studio/videos/{id}/media` | User | Thay file video / thumbnail mới |
| `POST` | `/api/studio/videos/{id}/compress` | User | Kích hoạt nén lại / tạo HLS ABR (`compact`, `balanced`, `high`) |
| `POST` | `/api/studio/videos/{id}/messages` | User | Gửi tin nhắn khiếu nại / phản hồi tới Admin |

---

## 3. Payment & Membership Service (`payment-service:8083` — PostgreSQL `payment_db`)

| Method | Endpoint | Auth | Mô tả |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/payments/config` | Public | Cấu hình gói tháng, Super Thanks presets, phí nền tảng, MoMo/VNPay |
| `POST` | `/api/payments/checkout` | User | Tạo đơn hàng (`membership` / `super_thanks`) & lấy URL thanh toán |
| `GET` | `/api/payments/orders` | User | Lịch sử đơn hàng của user |
| `GET` | `/api/payments/orders/{id}` | User | Chi tiết 1 đơn hàng |
| `GET` | `/api/payments/momo/return` | Public | Redirect URL sau khi thanh toán MoMo |
| `POST` | `/api/payments/momo/ipn` | Public | Webhook IPN từ MoMo (xác thực chữ ký HMAC) |
| `GET` | `/api/payments/vnpay/return` | Public | Redirect URL sau khi thanh toán VNPay |
| `GET` | `/api/payments/vnpay/ipn` | Public | Webhook IPN từ VNPay (xác thực chữ ký HMAC) |
| `GET` | `/api/channels/{id}/membership` | Optional | Danh sách gói hội viên của kênh + trạng thái hội viên của user |
| `GET` | `/api/studio/membership/tiers` | User | Danh sách gói hội viên do creator tạo |
| `POST` | `/api/studio/membership/tiers` | User | Tạo gói hội viên mới |
| `PATCH` | `/api/studio/membership/tiers/{tierId}` | User | Sửa gói hội viên |
| `DELETE` | `/api/studio/membership/tiers/{tierId}` | User | Xoá / ẩn gói hội viên |
| `GET` | `/api/studio/membership/members` | User | Danh sách hội viên đang hoạt động của kênh |
| `GET` | `/api/studio/revenue` | User | Thống kê doanh thu hội viên & Super Thanks |
| `GET` | `/api/admin/payments` | Admin | Quản lý toàn bộ giao dịch & doanh thu hệ thống |

---

## 4. Admin Service (`admin-service:8084` — PostgreSQL `admin_db`)

> Tất cả endpoint `/api/admin/**` đều yêu cầu role `ADMIN` (chặn 2 lớp: `SecurityConfig` + `@PreAuthorize("hasRole('ADMIN')")`).

| Method | Endpoint | Auth | Mô tả |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/admin/stats` | Admin | Tổng quan hệ thống (users, videos, views, comments, reports) |
| `GET` | `/api/admin/analytics?days=7\|30\|90` | Admin | Chuỗi thống kê theo ngày & top video/creator/tag |
| `GET` | `/api/admin/cluster` | Admin | Health check trực tiếp toàn bộ 6 microservices |
| `GET` | `/api/admin/queues` | Admin | Trạng thái Redis Streams (`length`, `pending`, `dlqLength`) & Pub/Sub |
| `GET` | `/api/admin/system` | Admin | Thông tin JVM, RAM, uptime, cấu hình DB |
| `GET` | `/api/admin/users` | Admin | Danh sách user (lọc `search`, `state=banned\|admin`) |
| `GET` | `/api/admin/users/{id}` | Admin | Chi tiết user, thống kê hoạt động & audit log |
| `PATCH` | `/api/admin/users/{id}/role` | Admin | Đổi role `user` / `admin` |
| `POST` | `/api/admin/users/{id}/ban` | Admin | Khoá tài khoản (tạm thời hoặc vĩnh viễn) + đồng bộ Pub/Sub |
| `DELETE` | `/api/admin/users/{id}/ban` | Admin | Mở khoá tài khoản |
| `DELETE` | `/api/admin/users/{id}` | Admin | Xoá tài khoản & toàn bộ dữ liệu liên quan đa service |
| `DELETE` | `/api/admin/users/{id}/comments` | Admin | Xoá toàn bộ bình luận spam của user |
| `PATCH` | `/api/admin/users/{id}/videos/status` | Admin | Ẩn / hiện hàng loạt video của user |
| `GET` | `/api/admin/videos` | Admin | Danh sách video (lọc `status`, `moderation`) |
| `GET` | `/api/admin/video-rules` | Admin | Danh sách bộ quy tắc cộng đồng |
| `GET` | `/api/admin/videos/{id}` | Admin | Chi tiết video phục vụ kiểm duyệt |
| `POST` | `/api/admin/videos/{id}/moderate` | Admin | Duyệt (`approve`) hoặc chặn (`block`) video kèm lý do/mốc thời gian |
| `POST` | `/api/admin/videos/{id}/messages` | Admin | Phản hồi khiếu nại của creator |
| `PATCH` | `/api/admin/videos/status` | Admin | Ẩn / hiện hàng loạt video |
| `PATCH` | `/api/admin/videos/{id}/status` | Admin | Ẩn / hiện 1 video |
| `GET` | `/api/admin/reports/comments` | Admin | Danh sách báo cáo bình luận |
| `PATCH` | `/api/admin/reports/comments/{id}/status` | Admin | Cập nhật trạng thái báo cáo bình luận |
| `DELETE` | `/api/admin/comments/{id}` | Admin | Xoá bình luận & cây reply + broadcast realtime |
| `GET` | `/api/admin/reports/users` | Admin | Danh sách báo cáo người dùng |
| `PATCH` | `/api/admin/reports/users/{id}/status` | Admin | Cập nhật trạng thái báo cáo người dùng |
| `POST` | `/api/admin/notifications/broadcast` | Admin | Gửi thông báo hàng loạt (`all` \| `admins` \| `user`) |
| `GET` | `/api/admin/audit` | Admin | Nhật ký thao tác Admin (`admin_audit` + `detail JSONB`) |
| `GET` | `/api/admin/logs` / `DELETE /api/admin/logs` | Admin | Đọc / xoá log truy cập |
| `POST` | `/api/track` | Public | Ghi nhận lượt truy cập trang |
| `GET` | `/api/log` | Admin | Đọc raw access log |

---

## 5. Live Service (`live-service:8085` — MongoDB `live_db`)

| Method | Endpoint | Auth | Mô tả |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/live/categories` | Public | Danh sách danh mục livestream |
| `GET` | `/api/live` | Public | Danh sách các phòng livestream đang phát / đã lên lịch |
| `GET` | `/api/live/my` | User | Danh sách livestream của chính user |
| `GET` | `/api/live/{id}` | Public | Chi tiết phòng livestream |
| `POST` | `/api/live` | User | Tạo & bắt đầu phiên livestream mới |
| `PATCH` | `/api/live/{id}` | User | Cập nhật tiêu đề, mô tả, danh mục phòng live |
| `POST` | `/api/live/{id}/end` | User | Kết thúc phiên livestream |
| `POST` | `/api/live/{id}/like` | Optional | Thả tim / like phòng livestream |
| `POST` | `/api/live/{id}/thumbnail` | User | Upload thumbnail cho livestream |
| `GET` | `/api/live/{id}/chat` | Public | Lịch sử chat trong phòng live |
| `POST` | `/api/live/{id}/chat` | User | Gửi tin nhắn chat livestream |
| `POST` | `/api/live/{id}/chat/{msgId}/pin` | User | Ghim tin nhắn trong phòng live |
| `DELETE` | `/api/live/{id}/chat/{msgId}` | User | Xoá tin nhắn trong phòng live |

---

## 6. WebSocket Endpoints

| Endpoint | Service | Auth | Mục đích |
| :--- | :--- | :--- | :--- |
| `/ws/video` (và `/` khi upgrade WS) | `video-service` | Optional | Đếm người xem realtime, cập nhật like/view, bình luận mới/xoá |
| `/ws/user` | `video-service` | User (Cookie) | Cập nhật tiến trình nén video, HLS ready, phản hồi Studio |
| `/ws/admin` | `admin-service` | Admin (Cookie) | Đẩy sự kiện video mới, báo cáo mới, thao tác admin realtime |
| `/ws/live` | `live-service` | Optional | Chat livestream realtime, số người xem, ghim/xoá tin nhắn, kết thúc live |

---

## 7. Internal Service-to-Service APIs (`/internal/**` — Chỉ nội bộ Docker)

> Gateway chặn toàn bộ `/internal/*` với mã **403**. Các service gọi nhau kèm header `X-Internal-Secret`.

- **All Java Services**: `GET /health`, `POST /internal/ban-sync`
- **`auth-user-service`**:
  - `POST /internal/users/batch`, `GET /internal/users/by-email`, `GET /internal/users/search`, `GET /internal/users/banned`, `GET /internal/users/{userId}/blocked-ids`
  - `POST /internal/notifications/{send,bulk,video,live}`
  - `GET/POST/PATCH/DELETE /internal/admin/auth/*` (phục vụ Admin BFF)
- **`video-service`**:
  - `POST /internal/realtime/{broadcast,user,close-user}`
  - `POST /internal/comments/super-thanks`
  - `POST /internal/videos/{videoId}/compression`, `POST /internal/videos/batch-meta`, `POST /internal/videos/libraries/ensure`
  - `GET/POST/PATCH/DELETE /internal/admin/video/*` (phục vụ Admin BFF)
- **`payment-service`**:
  - `GET /internal/membership/is-member`, `GET /internal/membership/has-active-tier`, `POST /internal/membership/active-tier-names`, `DELETE /internal/membership/user/{userId}`
- **`admin-service`**:
  - `POST /internal/admin/event`
- **`media-service:8086`**:
  - `GET /health`, `POST /internal/compress` (fallback khi tắt Redis)

---

## 8. Redis Streams & Pub/Sub (`yt-redis:6379`)

| Tên kênh / Stream | Kiểu | Producer | Consumer Group | DLQ |
| :--- | :--- | :--- | :--- | :--- |
| `stream:media:transcode` | Redis Stream | `video-service` | `cg-media` (`media-service`) | `stream:media:dlq` |
| `stream:notifications` | Redis Stream | `video`, `live`, `admin`, `payment` | `cg-auth-notify` (`auth-user-service`) | `stream:notifications:dlq` |
| `stream:payment:super_thanks` | Redis Stream | `payment-service` | `cg-video-superthanks` (`video-service`) | `stream:payment:super_thanks:dlq` |
| `stream:demo:email` | Redis Stream | `payment-service` (`/api/payments/demo/*`) | `cg-payment-email` (`payment-service`) | `stream:demo:email:dlq` |
| `channel:ban-sync` | Redis Pub/Sub | `auth-user-service` / `admin-service` | Tất cả 5 Java services | — |

Mỗi Message gồm `type`, `eventId`, `payload` (JSON). Consumer giữ khóa `processed:{group}:{eventId}` (TTL 7 ngày) để không xử lý trùng; Message lỗi / không hợp lệ được chuyển vào DLQ. Đặt `REDIS_CONSUMERS_ENABLED=false` để tạm dừng toàn bộ Consumer (Message nằm chờ trong Stream).

### Demo Lab 04 (payment-service, qua Gateway `:3001`)

| Method | Endpoint | Mô tả |
| :--- | :--- | :--- |
| POST | `/api/payments/demo/order-sync` | Xử lý đơn 1s + gửi Email 5s đồng bộ (~6s, cùng Thread) |
| POST | `/api/payments/demo/order-async` | Gửi Email bằng `@Async` (~1s, Thread `task-N`) |
| POST | `/api/payments/demo/order` | Gửi Message String vào `stream:demo:email` (~1s), Consumer xử lý dưới nền |
| POST | `/api/payments/demo/email` | Gửi Message JSON `{to, subject, content, orderId}` (có Validation) |
| GET | `/api/payments/demo/queues` | Thống kê Stream: length / pending / DLQ |

---

## 9. Media, HLS & Static Assets (qua Gateway `:3001`)

| Prefix | Nguồn phục vụ | Ghi chú |
| :--- | :--- | :--- |
| `/hls/*.m3u8`, `/hls/*.ts` | Nginx Gateway (`/app/uploads/hls`) | HLS Adaptive Bitrate (`360p`, `720p`, `1080p`), cache 7 ngày cho `.ts` |
| `/video/*`, `/thumb/*`, `/avatar/*`, `/banner/*` | Nginx Gateway (`/app/uploads`) → fallback `yt-frontend` | Ảnh/video upload và asset mặc định |
| `/admin/*` | `yt-frontend` | Trang quản trị tĩnh |
| `/*` | `yt-frontend` | React SPA (`index.html` fallback) |
