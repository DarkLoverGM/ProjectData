# VORTEX Stream — Lab 04: Xử lý bất đồng bộ (@Async + Message Broker)

- **Sinh viên:** Hồ Ngọc Quyên — MSSV 2124110090
- **Môn:** Lập trình Web 3 — Spring Boot & Microservices
- **Đề tài:** VORTEX Stream — nền tảng chia sẻ video theo kiến trúc Microservices

> Đề yêu cầu RabbitMQ; dự án dùng **Redis Streams** (Redis 7 có sẵn trong hệ thống) làm Message Broker.

| Khái niệm RabbitMQ | Redis tương ứng |
|---|---|
| Exchange / Routing key | Tên Stream (`stream:notifications`, `stream:payment:super_thanks`, `stream:demo:email`) |
| Queue + Consumer | Consumer Group (`XREADGROUP`) |
| ACK | `XACK` |
| Dead Letter Queue | Stream `*:dlq` |
| Fanout | Pub/Sub `channel:ban-sync` |

## Nội dung Lab 04 (`payment-service`, `/api/payments/demo`)

| Endpoint | Ý nghĩa |
|---|---|
| `POST /order-sync` | Gửi email đồng bộ → request mất ~6s |
| `POST /order-async` | Gửi email bằng `@Async` (`@EnableAsync`) → ~1s, email chạy trên thread `task-N` |
| `POST /order` | Producer gửi **Message String** vào `stream:demo:email` |
| `POST /email` | Producer gửi **Message JSON** (`EmailMessage` record, có `@Valid`) |
| `GET /queues` | Số message, pending, DLQ của từng Stream |

- **Consumer** `EmailConsumer` (Consumer Group `cg-payment-email`) xử lý tuần tự trên thread `redis-stream-payment-email-worker`.
- **Tạm dừng Consumer**: `REDIS_CONSUMERS_ENABLED=false docker compose up -d` → message nằm chờ trong Stream;
  bật lại → Consumer xử lý tiếp các message tồn đọng.
- **Message không hợp lệ** (thiếu trường, email sai, số tiền ≤ 0, loại không xác định) → ghi vào DLQ, không làm dừng Consumer.
- **Liên service qua Broker**: payment → `stream:notifications` → auth-user (thông báo);
  payment → `stream:payment:super_thanks` → video (bình luận Super Thanks). Redis lỗi → tự chuyển sang gọi HTTP.

## Chạy

```bash
docker compose up -d --build
curl -X POST http://localhost:3001/api/payments/demo/order-async
docker logs -f yt-payment-service
```
