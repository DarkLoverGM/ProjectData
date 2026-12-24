# brand-service (cổng 8105, DB `brand_db`)

Thương hiệu sản phẩm. Port từ module NestJS `brands` (tách từ `catalog-service` của v1) — route, status code,
JSON giữ nguyên.

## Bảng
| Bảng | Ghi chú |
|---|---|
| `brand` | xóa mềm (`deletedAt`); `name`, `slug` unique (tính cả thùng rác) |
| `outbox_event`, `processed_event` | của `common-messaging` |

## API public (qua gateway)
| Route | Quyền | Ghi chú |
|---|---|---|
| `GET /api/brands?active=true` | public | sắp theo tên; **cache Redis** |
| `GET /api/brands/trash` | admin, staff | |
| `GET /api/brands/{idOrSlug}` | public | |
| `POST /api/brands` | admin, staff | 201; tên / slug trùng → 409 |
| `PATCH /api/brands/{id}` | admin, staff | |
| `DELETE /api/brands/{id}` | admin, staff | xóa mềm; còn sản phẩm → 409 `(... sản phẩm)`; product-service lỗi → 503 |
| `PATCH /api/brands/{id}/restore` | admin, staff | |
| `DELETE /api/brands/{id}/permanent` | admin | chỉ bản ghi trong thùng rác |

## API nội bộ cung cấp (`X-Internal-Token`)
| Endpoint | Trả về | Người gọi |
|---|---|---|
| `GET /internal/brands/{id}` | mọi cột (`id, name, slug, logoUrl, isActive, deletedAt`, ...) kể cả đã xóa mềm / 404 | product |
| `POST /internal/brands/batch` `{ids}` | danh sách như trên (kể cả đã xóa mềm) | product |
| `GET /internal/assistant/brands` | `[{id, name}]` mọi thương hiệu chưa xóa mềm (kể cả đang tắt), theo tên | assistant |

## API nội bộ gọi đi
- product-service `GET /internal/products/count?brandId=` — chặn xóa mềm (409). Lỗi → 503.

## Sự kiện
| Hướng | Sự kiện | Ghi chú |
|---|---|---|
| phát (outbox) | `brand.changed {brandId}` | mọi lần ghi. product-service xóa cache `brandSummary`; thương hiệu đã xóa vĩnh viễn → gỡ `brandId` khỏi sản phẩm |
| nghe | — | |

## Cache
`shopnova:cache:brands::true|false` — danh sách `GET /api/brands` (`ArrayList<BrandDto>`), TTL 10 phút, xóa bằng
`@CacheEvict` ở controller sau mỗi lần ghi thành công.

## Test
`SlugsTest`, `CacheSerializationTest`.
