# chat-service (cổng 8113, DB `chat_db`)

Chat 1-1 người mua ↔ người bán — port từ `backend/src/chat` (bản v1: phần chat của `support-service`).

## Bảng (chỉ của service này)
| Bảng | Ghi chú |
|---|---|
| `conversations` | Unique (`buyerId`,`sellerId`). `buyerId`/`sellerId` (→ auth), `shopId` (→ shop), `productId` (→ product) chỉ là UUID, không khóa ngoại. |
| `chat_messages` | FK `conversationId` → `conversations` (cùng DB, ON DELETE CASCADE). Index (`conversationId`,`createdAt`). |

`outbox_event`, `processed_event` do common-messaging tạo (service này không phát/nghe sự kiện miền).

## API public (qua gateway `/api/chat/**`)
| Route | Ghi chú |
|---|---|
| `POST /api/chat/conversations` | 201; `{sellerId?, shopId?, productId?}` — tìm người bán theo sản phẩm → shop → admin đầu tiên (sản phẩm của Sàn). Tự nhắn cho mình → 400; người bán không tồn tại → 404. |
| `GET /api/chat/conversations` | kèm `unreadCount`, `buyer`, `seller`, `shop`, `product` |
| `GET /api/chat/unread-count` | `{unreadCount}` |
| `GET /api/chat/conversations/:id/messages` | `?limit` (mặc định 60, 1..200); đánh dấu đã đọc tin của đối phương |
| `POST /api/chat/conversations/:id/messages` | 201; `{content, productId?}` |

## API nội bộ gọi đi (mỗi loại tối đa 1 lời gọi lô / response)
- auth-service: `POST /internal/users/batch`, `GET /internal/users/first-admin`
- product-service: `POST /internal/products/lookup` (`ProductSnapshot` có `shopId`, `shopOwnerId`)
- shop-service: `POST /internal/shops/batch` (danh sách hội thoại), `GET /internal/shops/{id}` (tìm chủ shop khi bắt đầu chat theo `shopId`)

Đọc dữ liệu lồng lỗi → `buyer`/`seller`/`shop`/`product`/`sender` để `null`, response vẫn trả về.
Khi bắt đầu hội thoại (cần dữ liệu để quyết định người bán) thì lỗi 503 lan ra.

## API nội bộ cung cấp / sự kiện miền / cache
Không có. Không cache shop/product (dữ liệu hiển thị cần mới; mỗi response chỉ 1 lời gọi lô mỗi loại).

## Realtime (Redis Pub/Sub → notification-service)
- `chat:message` → `user:{buyerId}` + `user:{sellerId}` (tin nhắn kèm `sender`)
