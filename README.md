# VORTEX Stream — Lab 01: Hai Microservices giao tiếp bằng RestClient

- **Sinh viên:** Hồ Ngọc Quyên — MSSV 2124110090
- **Môn:** Lập trình Web 3 — Spring Boot & Microservices
- **Đề tài:** VORTEX Stream — nền tảng chia sẻ video theo kiến trúc Microservices

## Nội dung Lab 01

| Service | Port | Chức năng |
|---|---:|---|
| `auth-user-service` | 8081 | Đăng ký / đăng nhập (JWT), hồ sơ người dùng, theo dõi, thông báo |
| `video-service` | 8082 | Video, bình luận, tìm kiếm, studio |

- Hai service là hai ứng dụng Spring Boot độc lập (module Maven riêng, `main` riêng, port riêng).
- `video-service` gọi `auth-user-service` bằng **Spring RestClient** (`contracts/.../internal/InternalEventClient`):
  lấy tên / avatar người đăng video (`GET /internal/users/...`), danh sách người dùng bị chặn,
  tạo thư viện cho người dùng mới, gửi thông báo khi có video mới.
- Địa chỉ service khai báo trong `application.properties` (`app.services.*-url`), gọi nội bộ kèm header `X-Internal-Secret`.
- Module dùng chung: `common-lib` (JWT, CORS, xử lý lỗi), `contracts` (DTO trao đổi + RestClient).

## Chạy

```bash
docker compose up -d --build
curl http://localhost:8081/health
curl http://localhost:8082/health
curl http://localhost:8082/api/videos/all     # video-service gọi auth-user-service qua RestClient
```

Hoặc chạy từng service: `cd server-java && ./mvnw -pl auth-user-service -am spring-boot:run`.
