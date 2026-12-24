# product-service (cổng 8106, DB `product_db`)

Sản phẩm (thông số `specs` jsonb, lọc / tìm kiếm / sắp xếp, spec-facets, sản phẩm C2C của seller + duyệt),
tồn kho và đặt chỗ tồn kho cho saga đặt hàng. Port từ module NestJS `products` (tách từ `catalog-service` v1).
Bình luận (`/api/products/{id}/comments`) thuộc review-service.

## Bảng
| Bảng | Ghi chú |
|---|---|
| `products` | xóa mềm; `slug`, `sku` unique; `specs` jsonb (GIN `jsonb_path_ops`); index trigram `f_unaccent(lower(name ‖ ' ' ‖ sku))`; `categoryId` / `brandId` / `shopId` chỉ là UUID (dữ liệu ở service khác, **không FK**) |
| `stock_reservation`, `stock_reservation_item` | đặt chỗ tồn kho (reserved → confirmed / released); FK nội bộ item → reservation (CASCADE) |
| `outbox_event`, `processed_event` | của `common-messaging` |

`SchemaInitializer` (idempotent): extension `pg_trgm`/`unaccent`, hàm `f_unaccent`, index tìm kiếm / GIN, default cột, FK nội bộ.

## API public (qua gateway)
| Route | Quyền | Ghi chú |
|---|---|---|
| `GET /api/products` | public | `page, limit, q, categoryId, brandId, minPrice, maxPrice, featured, includeInactive, specs (JSON), sort` → `{items, page, limit, total, hasMore}`; mỗi item kèm `category`, `brand`, `shop` |
| `GET /api/products/spec-facets?categoryId=` | public | mẫu thông số lấy từ category-service |
| `GET /api/products/seller/mine` | seller, admin | shop từ shop-service (`by-owner`) |
| `POST /api/products/seller` | seller, admin | shop phải `approved` (403); sản phẩm `pending` |
| `PATCH /api/products/seller/{id}` | seller, admin | chỉ sản phẩm của shop mình (403) |
| `PATCH /api/products/{id}/approve` | admin, staff | `{status}` pending/approved/rejected |
| `GET /api/products/trash` | admin, staff | |
| `GET /api/products/{idOrSlug}` | public | kèm `category`, `brand`, `shop` |
| `POST /api/products`, `PATCH /api/products/{id}` | admin, staff | specs kiểm tra theo `specFields` của danh mục; danh mục / thương hiệu không tồn tại hoặc đã xóa → 400 |
| `DELETE /api/products/{id}` | admin, staff | xóa mềm + phát `product.deleted` |
| `PATCH /api/products/{id}/restore` | admin, staff | danh mục / thương hiệu đang bị xóa → 409; phát `product.restored` |
| `DELETE /api/products/{id}/permanent` | admin | chỉ bản ghi trong thùng rác; phát `product.purged` |

Quan hệ lồng `category` / `brand` (đã xóa mềm → `null`) và `shop`: **1 lời gọi batch mỗi loại cho cả response**,
qua cache Redis. Service đích lỗi khi ĐỌC → quan hệ = `null`, trang vẫn trả về. Khi GHI (kiểm tra danh mục,
thương hiệu, shop của seller, khôi phục) → đọc tươi, service đích lỗi → 503.

## API nội bộ cung cấp (`X-Internal-Token`)
| Endpoint | Trả về | Người gọi |
|---|---|---|
| `POST /internal/products/lookup` `{ids}` | `ProductSnapshot[]` sản phẩm chưa xóa mềm (kể cả `isActive=false`) | order, cart, campaign, chat, review |
| `GET /internal/products/{id}` | `ProductSnapshot` (chưa xóa mềm) / 404 | review, campaign |
| `GET /internal/products/count?categoryId=&brandId=` | `{count}` chưa xóa mềm (lọc tùy chọn) | category, brand, order |
| `POST /internal/stock/reserve` `{reservationId, items[{productId, quantity}]}` | `{reservationId, status}`; trừ kho nguyên tử mọi item trong 1 transaction (thiếu → 400, rollback); gọi lại cùng id → trạng thái cũ, không trừ lần hai; id đã `released` → 409 | order |
| `POST /internal/stock/release` `{reservationId}` | `reserved` → cộng lại kho, `released`; đã `confirmed`/`released` → giữ nguyên; chưa từng thấy → `not_found` + ghi bia mộ `released` | order |
| `POST /internal/assistant/products/search` `AssistantSearchQuery` | `{total, items: AssistantProductRow[]}` sản phẩm **đang bán** xếp theo độ liên quan (xem dưới) | assistant |
| `POST /internal/assistant/products/resolve` `{keys}` (id hoặc slug, ≤ 500) | `AssistantProductRow[]` chưa xóa mềm, kể cả đang ẩn | assistant |

**Cho trợ lý AI** (package `assistant`): chỉ đọc bảng `products`, tên danh mục / thương hiệu / shop do assistant-service
ghép (API Composition). `AssistantProductRow` = `{id, slug, sku, name, description, price, salePrice, stock, soldCount,
ratingAvg, reviewCount, thumbnailUrl, firstImage, isActive, approvalStatus, categoryId, brandId, shopId}`.
`AssistantSearchQuery` = `{terms[{pattern, accented, categoryIds, brandIds, shopIds, required, feature}], minScore?,
categoryIds?, brandId?, shopId?, minPrice?, maxPrice?, inStockOnly?, sort?, limit? (1–10, mặc định 6)}`: mỗi từ khóa được
2 điểm nếu khớp tên (regex PostgreSQL, bỏ dấu bằng `f_unaccent` khi từ không dấu), 1 điểm nếu khớp mô tả hoặc sản phẩm
thuộc danh mục / thương hiệu / shop mà assistant đã dò thấy tên khớp; tổng điểm ≥ `minScore` (mặc định nửa số từ),
từ `required` (mã thông số) phải khớp, các từ `feature` phải khớp ít nhất 1; `categoryIds: []` = không có kết quả.
Sắp xếp: độ liên quan rồi `sort` (`price_asc|price_desc|rating|discount|newest`, mặc định bán chạy), cuối cùng `id`.

`ProductSnapshot.shop*` (`shopOwnerId, shopName, shopSlug, shopStatus`) lấy từ cache shop (null nếu hàng của Sàn).
Snapshot dùng cho kiểm tra ghi (order) nên shop-service lỗi khi cache thiếu → 503 (không trả `shop*` rỗng gây hiểu nhầm).

Job `StockReservationCleanup` (mỗi `product.stock.cleanup-interval-ms`, mặc định 60 s) tự release reservation còn
`reserved` quá 15 phút.

## API nội bộ gọi đi
| Service | Endpoint | Dùng cho |
|---|---|---|
| category-service | `POST /internal/categories/batch` | `product.category`, `specFields` (kiểm tra specs, spec-facets), chặn khôi phục |
| brand-service | `POST /internal/brands/batch` | `product.brand`, kiểm tra brandId, chặn khôi phục |
| shop-service | `POST /internal/shops/batch` | `product.shop`, `ProductSnapshot.shop*` |
| shop-service | `GET /internal/shops/by-owner/{ownerId}` | route seller (404 → coi như chưa có shop) |

## Sự kiện
| Hướng | Sự kiện | Xử lý |
|---|---|---|
| phát | `product.deleted {productId, deletedAt}` | review xóa mềm bình luận cùng mốc; campaign từ chối đăng ký pending/approved |
| phát | `product.restored {productId, deletedAt}` (mốc đã xóa) | review khôi phục bình luận đúng mốc |
| phát | `product.purged {productId}` | review xóa hẳn bình luận; campaign xóa đăng ký |
| nghe | `review.stats-changed` | ghi `ratingAvg`, `reviewCount` |
| nghe | `campaign.registration-approved` | `salePrice = campaignPrice`, `isFeatured = true` (sản phẩm chưa xóa) |
| nghe | `order.placed` | reservation → `confirmed` (đã bị dọn mất thì trừ kho lại) |
| nghe | `order.cancelled` | `stock += q`, `soldCount -= q` |
| nghe | `category.changed` / `brand.changed` | xóa cache; nếu còn sản phẩm trỏ tới mà service sở hữu báo không còn (đã xóa vĩnh viễn) → `categoryId`/`brandId = null` (thay FK SET NULL) |
| nghe | `shop.changed` | xóa cache shop |

Xóa mềm / khôi phục / xóa vĩnh viễn ghi sự kiện vào outbox **trong cùng transaction** với thay đổi sản phẩm.

## Cache (Redis, TTL 10 phút)
`shopnova:cache:categorySummary::<id>`, `brandSummary::<id>`, `shopSummary::<id>` — record (`CategorySummary`,
`BrandSummary`, `ShopSummary`). `RefDataClient` tra từng id trong cache, các id thiếu lấy bằng 1 lời gọi batch rồi
ghi lại; dùng `CacheManager` trực tiếp vì `@Cacheable` chỉ cache theo cả danh sách tham số. Xóa theo sự kiện
`*.changed`. Redis lỗi khi đọc cache → coi như cache trượt.

## Cấu hình (`config-repo/product-service.yml`)
`STOCK_CLEANUP_INTERVAL_MS` (mặc định 60000).

## Test
`AssistantSearchQueryTest` (dựng SQL chấm điểm cho trợ lý). `ProductSpecsTest`, `SlugsTest` (port từ v1), `RefDataClientTest` (cache từng id + 1 batch cho phần thiếu, xóa cache,
nuốt lỗi khi đọc, giá trị cache đọc lại được bằng serializer dùng chung).
