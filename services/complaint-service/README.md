# complaint-service (cổng 8112, DB `complaint_db`)

Khiếu nại của khách hàng — port từ `backend/src/complaints` (bản v1: phần complaint của `support-service`).

## Bảng (chỉ của service này)
| Bảng | Ghi chú |
|---|---|
| `complaint` | `userId`, `handledById` (→ auth-service), `orderId` (→ order-service) chỉ là cột UUID, **không có khóa ngoại**. `status`: `open \| in_progress \| resolved \| rejected` (varchar). Index (`userId`,`createdAt`), (`orderId`). |

`outbox_event`, `processed_event` do common-messaging tạo (service này không phát/nghe sự kiện miền).

## API public (qua gateway `/api/complaints/**`)
| Route | Ghi chú |
|---|---|
| `POST /api/complaints` | 201, rate limit 5 lần/60s. `orderId` (nếu có) được kiểm tra qua order-service → 404 `Không tìm thấy đơn hàng`; order-service lỗi → 503. |
| `GET /api/complaints/me` | `?page&limit&status`, phân trang `{items,page,limit,total,hasMore}` |
| `GET /api/complaints` | admin/staff |
| `PATCH /api/complaints/:id/reply` | admin/staff; `{staffReply, status?}`, `status` mặc định `resolved` |

Khiếu nại trả về: mọi cột + `user` (kèm email), `handledBy` (không email), `order` (chỉ cột của đơn, bỏ quan hệ).
Thông báo lỗi validate giống class-validator (`subject must be longer than or equal to 3 characters`, ...).

## API nội bộ gọi đi
- auth-service `POST /internal/users/batch` — 1 lần/response cho `user` + `handledBy`.
- order-service `GET /internal/orders/{id}` — order-service không có API lô nên gọi song song theo id đơn khác
  nhau trong trang (tối đa = `limit`).

Đọc dữ liệu lồng lỗi (auth/order sập) → field lồng để `null`, response vẫn trả về. Chỉ bước kiểm tra `orderId`
khi tạo khiếu nại mới để lỗi 503 lan ra.

## API nội bộ cung cấp (`X-Internal-Token`)
| Endpoint | Trả về | Người gọi |
|---|---|---|
| `GET /internal/assistant/complaints?userId=` | `{items: [{subject, orderId, status, createdAt, staffReply, repliedAt}]}` 10 khiếu nại mới nhất (assistant đổi `orderId` → mã đơn qua order-service) | assistant (`get_my_complaints`) |

## Sự kiện miền / cache
Không có.

## Realtime (Redis Pub/Sub → notification-service)
- `complaint:new` → phòng `admin:noc`
- `complaint:replied` → `admin:noc` + `user:{userId}` (khiếu nại đầy đủ)
