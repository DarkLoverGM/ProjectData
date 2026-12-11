# VORTEX Stream — Lab 03: Hoàn thiện Microservices + ReactJS

- **Sinh viên:** Hồ Ngọc Quyên — MSSV 2124110090
- **Môn:** Lập trình Web 3 — Spring Boot & Microservices
- **Đề tài:** VORTEX Stream — nền tảng chia sẻ video theo kiến trúc Microservices

## Nội dung Lab 03

| Thành phần | Port | Ghi chú |
|---|---:|---|
| `auth-user-service` / `video-service` / `payment-service` / `admin-service` | 8081–8084 | Spring Boot, mỗi service một DB |
| `api-gateway` (Nginx) | **3001** | Cổng vào duy nhất, định tuyến `/api/**` tới từng service |
| `frontend` (ReactJS) | qua 3001 | Giao diện Client và Admin (`/admin`) |

- **DTO / record + Validation** (`@Valid`, `@NotBlank`, `@Email`, ...) cho mọi request.
- **GlobalExceptionHandler** (`common-lib`): trả lỗi JSON thống nhất (`ErrorResponse`), lỗi validation → 400.
- **CORS tập trung**: `common-lib/.../config/CorsConfig` (biến `CORS_ORIGINS`) + API Gateway.
- **Workflow liên service bằng RestClient**:
  - Mua gói hội viên: payment → auth-user (thông tin người mua, chủ kênh) → tạo đơn → xác nhận → gửi thông báo.
  - Super Thanks: payment → video (kiểm tra video) → thanh toán → video-service tạo bình luận Super Thanks.
- **Frontend ReactJS** (`frontend/`): trang Client (xem video, kênh, hội viên, thanh toán) và **Admin CRUD**
  (người dùng, video, báo cáo vi phạm, đơn hàng, thống kê).

## Chạy

```bash
docker compose up -d --build
# Mở http://localhost:3001  (Admin: http://localhost:3001/admin)
```
