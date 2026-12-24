# campaign-service (cổng 8108, DB `campaign_db`)

Sự kiện khuyến mãi của Sàn và đăng ký sản phẩm của Shop vào sự kiện. Port từ `backend/src/campaigns`
(bản v1: phần campaign của `catalog-service`).

## Bảng (chỉ của service này)
| Bảng | Ghi chú |
|---|---|
| `campaign` | xóa mềm (`deletedAt`); unique `slug`; `minDiscountPercent`, `maxSlots`, `isActive`, `startDate`, `endDate` |
| `campaign_product` | đăng ký: `campaignId` → `campaign` (**khóa ngoại nội bộ**, ON DELETE CASCADE, tạo bởi `SchemaInitializer`); `productId` (→ product-service), `shopId` (→ shop-service) chỉ là UUID, không khóa ngoại. Unique (`campaignId`,`productId`). `status`: `pending \| approved \| rejected` |

`outbox_event`, `processed_event` do common-messaging tạo.

## API public (qua gateway `/api/campaigns/**`)
| Route | Ghi chú |
|---|---|
| `GET /api/campaigns/active` | public; sự kiện đang diễn ra, chỉ đăng ký `approved`; `product` kèm `brand`, `category`, `shop` |
| `GET /api/campaigns` | admin/staff/seller; kèm `campaignProducts[] {product, shop}` |
| `POST /api/campaigns` | admin/staff; 201 |
| `DELETE /api/campaigns/:id` | admin/staff; xóa mềm |
| `GET /api/campaigns/trash` · `PATCH /:id/restore` | admin/staff |
| `DELETE /api/campaigns/:id/permanent` | admin; chỉ bản ghi trong thùng rác (đăng ký bị CASCADE) |
| `POST /api/campaigns/:id/register` | seller/admin; `{productId, campaignPrice}`. Kiểm tra như NestJS: sự kiện còn & active (404), shop của người gọi `approved` (403), sản phẩm thuộc shop đó (403), giảm tối thiểu `minDiscountPercent`% (400), còn slot (400), chưa đăng ký (409) |
| `PATCH /api/campaigns/registrations/:id/review` | admin/staff; `{status}`; trả đăng ký kèm `product`, `shop`, `campaign` |

## API nội bộ cung cấp (`X-Internal-Token`)
| Endpoint | Trả về | Người gọi |
|---|---|---|
| `GET /internal/assistant/campaigns` | `{active: [{name, description, startDate, endDate, minDiscountPercent, products: [{productId, campaignPrice}]}], upcoming: [{name, startDate, endDate}] (≤ 5)}` — đang diễn ra = chưa xóa mềm + `isActive` + trong thời gian; chỉ đăng ký `approved` | assistant (`list_active_campaigns`; tên / giá sản phẩm lấy ở product-service) |
| `GET /internal/assistant/campaigns/by-product/{productId}` | `[{name, endDate, campaignPrice}]` sự kiện đang diễn ra có đăng ký đã duyệt của sản phẩm | assistant (`get_product_detail`) |

## API nội bộ gọi đi
| Service | Endpoint | Dùng cho |
|---|---|---|
| shop-service | `GET /internal/shops/by-owner/{ownerId}` | kiểm tra shop khi đăng ký (lỗi → 503) |
| shop-service | `POST /internal/shops/batch` | `shop` lồng (qua cache) |
| product-service | `GET /internal/products/{id}` | kiểm tra sản phẩm khi đăng ký (404 → 403 như NestJS, lỗi → 503) |
| product-service | `POST /internal/products/lookup` | `product` lồng (1 lời gọi / response; bỏ các trường `shop*` chỉ có trong snapshot) |
| category-service / brand-service | `POST /internal/categories/batch`, `/internal/brands/batch` | `product.category` / `product.brand` của `/active` (đã xóa mềm → `null`) |

Đọc dữ liệu lồng lỗi → field để `null`, response vẫn trả về.

## Sự kiện miền
| Hướng | Sự kiện | Ghi chú |
|---|---|---|
| phát | `campaign.registration-approved` `{registrationId, productId, campaignPrice}` | khi duyệt đăng ký → product-service đặt `salePrice = campaignPrice`, `isFeatured = true` |
| nghe | `product.deleted` | đăng ký `pending/approved` của sản phẩm → `rejected` (trả slot) |
| nghe | `product.purged` | xóa các đăng ký của sản phẩm |
| nghe | `shop.changed` | xóa cache `shopSummary` của shop |

## Cache (Redis)
`shopSummary::{shopId}` → `ShopDto` (TTL 10 phút, chung). Đọc từng id từ cache, id thiếu lấy bằng 1 lời gọi batch;
xóa khi nhận `shop.changed`.
