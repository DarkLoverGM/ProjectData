# review-service (cổng 8109, DB `review_db`)

Đánh giá sao và bình luận / hỏi đáp nhiều cấp cho sản phẩm. Port từ `backend/src/comments`
(bản v1: phần comment của `catalog-service`).

## Bảng (chỉ của service này)
| Bảng | Ghi chú |
|---|---|
| `comment` | xóa mềm; `parentId` → `comment` (**khóa ngoại nội bộ**, ON DELETE CASCADE, tạo bởi `SchemaInitializer`); `productId` (→ product-service), `userId` (→ auth-service) chỉ là UUID, không khóa ngoại. `rating` 1–5 hoặc null, `isVerifiedPurchase`, `images text[]`. Index (`productId`,`createdAt`), (`parentId`) |

`outbox_event`, `processed_event` do common-messaging tạo.

## API public (qua gateway)
| Route | Ghi chú |
|---|---|
| `GET /api/products/:productId/comments` | public; `?page&limit`, `{items,page,limit,total,hasMore}`, mới nhất trước, kèm `user` (không email) |
| `POST /api/products/:productId/comments` | 201, rate limit 10/60s; `{content ≤3000, rating? 1–5, parentId?, images? ≤5 URL}`. Thứ tự kiểm tra như NestJS: sản phẩm tồn tại (404) → từ cấm (400) → bình luận cha (404) → verified purchase; chấm sao (chỉ bình luận gốc): chủ shop không tự chấm (403), chưa mua & nhận hàng không được chấm (403) |
| `PATCH /api/comments/:id` | chủ bình luận hoặc admin; `{content?, rating?}` (`rating: null` = bỏ sao) |
| `DELETE /api/comments/:id` | chủ bình luận hoặc admin/staff; xóa mềm cả cây trả lời cùng một mốc `deletedAt` |

Từ cấm: regex giống NestJS nhưng ranh giới từ hiểu Unicode (bắt được "đéo", "đụ"... đứng sau khoảng trắng).

## API nội bộ cung cấp (`X-Internal-Token`)
Chỉ tính bình luận gốc (không phải trả lời) chưa xóa mềm.

| Endpoint | Trả về | Người gọi |
|---|---|---|
| `GET /internal/assistant/reviews/{productId}` | `{ratedCount, commentCount, distribution{5..1}, recent (8), negative (≤ 3 sao, 5)}` trên 200 bình luận mới nhất | assistant (`get_product_reviews`) |
| `POST /internal/assistant/reviews/highlights` `{productIds}` (≤ 50) | `{"<productId>": {praise?, complaint?}}` — lời khen (≥ 4 sao) / chê (≤ 3 sao) gần nhất trong `8 × số sản phẩm` bình luận mới nhất | assistant (kết quả tìm kiếm) |

## API nội bộ gọi đi
| Service | Endpoint | Dùng cho |
|---|---|---|
| product-service | `GET /internal/products/{id}` | sản phẩm tồn tại + `shopOwnerId` (lỗi → 503) |
| order-service | `GET /internal/orders/purchased?userId=&productId=` | `isVerifiedPurchase` (lỗi → 503) |
| auth-service | `POST /internal/users/batch` | `user` lồng (1 lời gọi / response; lỗi → `user: null`) |

## Sự kiện miền
| Hướng | Sự kiện | Ghi chú |
|---|---|---|
| phát | `review.stats-changed` `{productId, ratingAvg, reviewCount}` | sau mỗi lần tạo / sửa / xóa bình luận: tính `COUNT(rating)`, `AVG(rating)` (làm tròn 1 chữ số) trên bình luận chưa xóa NGAY trong review_db, phát cùng transaction → product-service cập nhật sản phẩm |
| nghe | `product.deleted` `{productId, deletedAt}` | xóa mềm bình luận đang hiện của sản phẩm với CÙNG mốc `deletedAt` |
| nghe | `product.restored` `{productId, deletedAt}` | chỉ khôi phục bình luận có đúng mốc đó (bình luận bị xóa riêng trước đó vẫn ẩn) |
| nghe | `product.purged` `{productId}` | xóa hẳn bình luận |

## Realtime (Redis Pub/Sub → notification-service, phòng `product:{productId}`)
`comment:new`, `comment:updated` (bình luận kèm `user`), `comment:deleted` `{productId, commentId}`.

## Cache
Không có.

## Test
`InternalAssistantReviewControllerTest` (thống kê đánh giá cho trợ lý) cùng các test sẵn có (`CommentTreeTest`, xử lý sự kiện).
