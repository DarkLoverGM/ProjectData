# coupon-service (cổng 8110, DB `coupon_db`)

Mã giảm giá, kho voucher của người dùng và **lượt dùng mã** trong saga đặt hàng.
Tách từ package `coupon` của order-service v1 (`../../../backend-java/services/order-service`), gốc NestJS
`backend/src/coupons` — route, status code, thông báo lỗi và JSON giữ nguyên.

## Bảng (chỉ service này đọc/ghi)

| Bảng | Ghi chú |
|---|---|
| `coupon` | mã giảm giá, xóa mềm `deletedAt`, `usedCount` / `usageLimit`; `shopId` ≠ null = voucher của shop (UUID bên shop-service, không FK) |
| `user_coupon` | kho voucher (unique `userId + couponId`) |
| `coupon_redemption` | 1 dòng / 1 lần đặt hàng có dùng mã: `id`, `couponId`, `userId`, `reservationId` (unique — mã saga của order-service), `status` `reserved` \| `confirmed` \| `released`, `discountAmount`, `orderId`, `orderCode`, `orderCreatedAt`, `createdAt`, `updatedAt` |
| `outbox_event`, `processed_event` | do `common-messaging` tạo |

"Đã dùng mã" (`isUsedByMe`, kho voucher `used` + `usedOrder`, chặn dùng lại) = có `coupon_redemption`
status `reserved`/`confirmed` của user. NestJS tính từ các đơn chưa hủy trong bảng `orders` — ở đây không
được đọc DB của order-service nên giữ bản sao cần thiết, cập nhật qua sự kiện `order.placed` / `order.cancelled`.

Vòng đời một redemption:
```
redeem ──► reserved ──(order.placed)──► confirmed ──(order.cancelled của đơn giữ mã)──► released
              │                                                            usedCount−−
              └──(release: bù trừ saga / job dọn sau 15 phút)──► released
```

## API public (`/api/coupons`, qua gateway)

| Method & path | Quyền | Ghi chú |
|---|---|---|
| `GET /available` | public (token tùy chọn) | mã đang dùng được + cờ `isUsedByMe`, `isSavedByMe` |
| `GET /wallet` | đăng nhập | mã đã lưu + mã đã dùng (kể cả đã xóa mềm), `status` `usable\|upcoming\|used\|expired\|exhausted\|disabled`, `usedOrder {id, orderCode, createdAt}`, `coupon.shop` |
| `POST /wallet` `{code}` | đăng nhập | 201, lưu mã vào kho |
| `DELETE /wallet/{couponId}` | đăng nhập | `{success: true}` |
| `POST /validate` `{code, orderAmount}` | public (token tùy chọn) | **200** `{coupon, discountAmount}` |
| `GET /`, `GET /trash` | admin, staff | |
| `POST /`, `PATCH /{id}` | admin, staff | 201 / 200, mã viết hoa, trùng → 409 |
| `DELETE /{id}`, `PATCH /{id}/restore` | admin, staff | xóa mềm / khôi phục |
| `DELETE /{id}/permanent` | admin | xóa vĩnh viễn (kèm `user_coupon`, `coupon_redemption`) |

## API nội bộ cung cấp (header `X-Internal-Token`)

| Endpoint | Trả về |
|---|---|
| `POST /internal/coupons/redeem` `{reservationId, code, orderAmount, userId}` | 200 `{couponId, code, discountAmount}`. Kiểm tra y như `validate` (cùng thông báo 400), `usedCount++` có điều kiện "còn lượt" trong câu UPDATE, ghi redemption `reserved` — 1 transaction. Gọi lại cùng `reservationId` → trả kết quả cũ; reservation đã bị release → 409 |
| `POST /internal/coupons/release` `{reservationId}` | 200 `{reservationId, status}`. `reserved → released`, `usedCount−−` (không xuống dưới 0). Idempotent; lượt `confirmed` giữ nguyên; chưa có redemption → ghi bản ghi "bia mộ" `released` để redeem tới muộn bị từ chối |
| `POST /internal/coupons/batch` `{ids}` | `Coupon[]` kể cả đã xóa mềm (cho `order.coupon`) |
| `GET /internal/assistant/coupons?userId=&orderAmount=` | assistant `list_active_coupons`: `{items: [{code, description, discount, minOrderAmount, endDate, remainingUses, alreadyUsedByYou}], rule}` — tối đa 20 mã đang hiệu lực (bật, trong hạn, còn lượt), giảm nhiều trước; `alreadyUsedByYou` từ `coupon_redemption` reserved/confirmed |
| `POST /internal/assistant/coupons/evaluate` `{codes, orderAmount, userId?}` | `[{code, valid, discountAmount, reason?}]` — thử từng mã bằng đúng `validateCoupon` (cùng thông báo lỗi); `codes` rỗng = mọi mã đang hiệu lực (assistant `estimate_checkout`, `propose_action` apply_coupon) |

## API nội bộ gọi đi

- shop-service `POST /internal/shops/batch` — `coupon.shop` của voucher shop (1 lời gọi / response, lỗi → `shop: null`).

## Sự kiện

Phát: không có.

Nghe (`shopnova:events`):
- `order.placed` — nếu `couponId` ≠ null: redemption của `reservationId` → `confirmed`, ghi `orderId/orderCode/orderCreatedAt`
  của đơn tách có `orders[].couponId` ≠ null. Nếu lượt đã bị trả trước đó (bù trừ mơ hồ / job dọn chạy khi sự kiện tới trễ)
  mà chưa gắn đơn → ghi nhận lại lượt (`usedCount++`) vì đơn đã tồn tại thật.
- `order.cancelled` — nếu `couponId` ≠ null và đơn bị hủy chính là đơn giữ redemption của `reservationId` → `released`, `usedCount−−`.
- `shop.changed` — xóa cache shop `{shopId}`.

Realtime: không có.

## Cache (Redis)

`shopnova:cache:couponShop::<shopId>` — JSON ShopDto (TTL 10 phút), xóa khi nhận `shop.changed`.
Tên cache riêng (không dùng `shopSummary`) vì product-service lưu kiểu dữ liệu khác dưới tên đó.

## Job

`RedemptionCleanupJob` mỗi phút: redemption `reserved` quá `shopnova.coupon.reservation-ttl` (15m) → `released`, `usedCount−−`
(order-service chết giữa saga và không bù trừ được) — giống job dọn đặt chỗ tồn kho của product-service.

## Cấu hình (`config-repo/coupon-service.yml`)

`COUPON_RESERVATION_TTL` (15m).

## Test
`AssistantCouponServiceTest` (mô tả mã, thử nhiều mã cho trợ lý). 
`CouponRulesTest` (từ v1), `RedemptionServiceTest` (redeem/release/idempotent/sự kiện/job), `CouponEventHandlerTest` (đọc payload).
