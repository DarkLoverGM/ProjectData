# cart-service (cổng 8103, DB `cart_db`)

Giỏ hàng đồng bộ trên server. Tách từ phần giỏ hàng của module NestJS `customers/` (cột jsonb
`customer.cartItems`) thành bảng riêng. Route, status code, validation, JSON giữ nguyên.

## Bảng (chỉ của service này)

| Bảng | Ghi chú |
|---|---|
| `cart_item` | `id`, `userId`, `productId` (UUID tham chiếu auth-service / product-service, **không** khóa ngoại), `quantity`, `createdAt`, `updatedAt`; unique (`userId`, `productId`); index (`userId`, `createdAt`) |
| `outbox_event`, `processed_event` | của common-messaging |

Thứ tự dòng trong giỏ = thứ tự `createdAt` (service tự gán, cách nhau 1 µs), tương đương thứ tự phần tử
trong mảng jsonb của NestJS: thêm mới → cuối giỏ; sửa số lượng → giữ vị trí; gộp giỏ → dòng mới nối cuối;
`PUT` ghi đè → đúng thứ tự gửi lên (trùng sản phẩm: giữ vị trí lần đầu, số lượng lần cuối).

## API public (qua gateway, `/api/customers/me/cart/**`)

| Route | Ghi chú |
|---|---|
| `GET /api/customers/me/cart` | giỏ đã hydrate `[{productId, name, slug, price, image, stock, quantity}]` |
| `PUT /api/customers/me/cart` `{items}` | ghi đè (bỏ dòng quantity ≤ 0, gộp trùng, kẹp 999) |
| `DELETE /api/customers/me/cart` | xóa hết |
| `POST /api/customers/me/cart/items` `{productId, quantity?}` | 201; cộng dồn, kẹp theo tồn kho / 999; tối đa 100 sản phẩm khác nhau |
| `PATCH /api/customers/me/cart/items/:productId` `{quantity}` | 0 = xóa; kẹp theo tồn kho; 404 nếu chưa có trong giỏ |
| `DELETE /api/customers/me/cart/items/:productId` | |
| `POST /api/customers/me/cart/sync` `{items}` | 201; gộp giỏ trình duyệt (lấy số lượng lớn hơn), tối đa 100 dòng |

Hydrate: bỏ sản phẩm không còn / `isActive=false` / hết hàng; giá = `salePrice ?? price`; ảnh =
`thumbnailUrl ?? images[0]`; số lượng hạ về tồn kho. Thêm/sửa chỉ cho sản phẩm `isActive` còn hàng.

Đồng thời: mỗi thao tác sửa giỏ chạy trong 1 transaction có `pg_advisory_xact_lock` theo user (thay cho
`SELECT ... FOR UPDATE` dòng customer của bản cũ), nên request song song không ghi đè nhau.

## API nội bộ cung cấp (`X-Internal-Token`)
| Endpoint | Trả về | Người gọi |
|---|---|---|
| `GET /internal/assistant/cart/{userId}` | giỏ đã hydrate như `GET /api/customers/me/cart` | assistant (`get_my_cart`, `estimate_checkout`, apply_coupon) |

## API nội bộ gọi đi

| Service | Endpoint | Dùng cho |
|---|---|---|
| product-service | `POST /internal/products/lookup` `{ids}` | hydrate giỏ, kiểm tra sản phẩm khi thêm/sửa — 1 lời gọi mỗi response |

product-service không chạy → 503 (giỏ rỗng không cần gọi). Không cache (giá / tồn kho phải mới nhất).
Không cung cấp API nội bộ.

## Sự kiện

- **Nghe** `order.placed` `{userId, ...}` → xóa giỏ của user, realtime `cart:updated []`.
- **Realtime** `cart:updated` (phòng `user:{id}`) sau mỗi thao tác sửa giỏ, dữ liệu = giỏ đã hydrate.
- Không phát sự kiện miền.

## Khác NestJS

- Không kiểm tra user có tồn tại trong DB (bản NestJS đi qua `customer`); JWT hợp lệ là đủ.
