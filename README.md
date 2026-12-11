# VORTEX Stream — Lab 02: Database per Service

- **Sinh viên:** Hồ Ngọc Quyên — MSSV 2124110090
- **Môn:** Lập trình Web 3 — Spring Boot & Microservices
- **Đề tài:** VORTEX Stream — nền tảng chia sẻ video theo kiến trúc Microservices

## Nội dung Lab 02

| Service | Port | Database | Chức năng |
|---|---:|---|---|
| `auth-user-service` | 8081 | PostgreSQL `auth_db` | Người dùng, đăng nhập JWT, thông báo |
| `video-service` | 8082 | MongoDB `video_db` | Video, bình luận, tìm kiếm |
| `payment-service` | 8083 | PostgreSQL `payment_db` | Gói hội viên, đơn hàng, thanh toán |
| `admin-service` | 8084 | PostgreSQL `admin_db` | Quản trị, nhật ký, thống kê |

- Hai hệ quản trị CSDL: **PostgreSQL** và **MongoDB**.
- Mỗi service một database và tài khoản riêng (`docker/postgres-roles.sql`, `docker/mongo-roles.js`):
  tài khoản `*_app` chỉ có quyền CRUD, tài khoản `*_owner` dùng cho DDL lúc khởi động.
  Không service nào truy cập database của service khác — cần dữ liệu thì gọi API qua RestClient.
- CRUD đầy đủ: gói hội viên (`/api/studio/membership/tiers`), đơn hàng (`/api/payments/...`),
  video / bình luận (`/api/videos/...`), người dùng (`/api/admin/users/...`).
- Dữ liệu mẫu: `server-java/seed` (nạp khi `APP_SEED_ENABLED=true`).

## Chạy

```bash
docker compose up -d --build
for p in 8081 8082 8083 8084; do curl -s localhost:$p/health; echo; done
```
