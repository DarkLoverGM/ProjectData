# category-service (cổng 8104, DB `category_db`)

Danh mục sản phẩm nhiều cấp + mẫu thông số kỹ thuật (`specFields`). Port từ module NestJS `categories`
(tách từ `catalog-service` của v1) — route, status code, JSON giữ nguyên.

## Bảng
| Bảng | Ghi chú |
|---|---|
| `category` | xóa mềm (`deletedAt`); `slug` unique (tính cả thùng rác); `specFields` jsonb (default `[]`); FK nội bộ `parentId → category.id ON DELETE SET NULL` (tạo trong `SchemaInitializer`) |
| `outbox_event`, `processed_event` | của `common-messaging` |

Không có bảng / khóa ngoại nào trỏ sang database khác. Số sản phẩm của một danh mục hỏi product-service.

## API public (qua gateway)
| Route | Quyền | Ghi chú |
|---|---|---|
| `GET /api/categories?active=true` | public | kèm `parent`, `children` (chỉ cột); **cache Redis** |
| `GET /api/categories/trash` | admin, staff | |
| `GET /api/categories/{idOrSlug}` | public | kèm `parent`, `children` |
| `POST /api/categories` | admin, staff | 201; kiểm tra `specFields` (key regex, kiểu, select cần option, key trùng → 400); slug trùng → 409 |
| `PATCH /api/categories/{id}` | admin, staff | chọn cha là chính nó / con cháu → 409 (chống vòng lặp) |
| `DELETE /api/categories/{id}` | admin, staff | xóa mềm; còn danh mục con hoặc sản phẩm → 409 `(... sản phẩm, ... danh mục con)`; product-service lỗi → 503 |
| `PATCH /api/categories/{id}/restore` | admin, staff | cha đang bị xóa → 409 |
| `DELETE /api/categories/{id}/permanent` | admin | chỉ bản ghi trong thùng rác |

## API nội bộ cung cấp (`X-Internal-Token`)
| Endpoint | Trả về | Người gọi |
|---|---|---|
| `GET /internal/categories/{id}` | mọi cột (`id, name, slug, parentId, isActive, specFields, deletedAt`, ...) kể cả đã xóa mềm / 404 | product |
| `POST /internal/categories/batch` `{ids}` | danh sách như trên (kể cả đã xóa mềm) | product |
| `GET /internal/assistant/categories` | `[{id, name, parentId}]` mọi danh mục chưa xóa mềm (kể cả đang tắt), theo tên | assistant |

## API nội bộ gọi đi
- product-service `GET /internal/products/count?categoryId=` — chặn xóa mềm (409). Lỗi → 503.

## Sự kiện
| Hướng | Sự kiện | Ghi chú |
|---|---|---|
| phát (outbox) | `category.changed {categoryId}` | mọi lần ghi: tạo, sửa, xóa mềm, khôi phục, xóa vĩnh viễn. product-service xóa cache `categorySummary`; nếu danh mục đã bị xóa vĩnh viễn thì gỡ `categoryId` khỏi sản phẩm (thay cho FK SET NULL cũ) |
| nghe | — | |

## Cache
- `shopnova:cache:categories::true|false` — danh sách `GET /api/categories` (TTL 10 phút). Xóa toàn bộ bằng
  `@CacheEvict` đặt ở controller (chạy sau khi transaction của service đã commit) cho mọi route ghi thành công.
- Giá trị cache là `ArrayList<CategoryTreeDto>` (record) — không dùng `List.of()`/`toList()` ở cấp ngoài vì
  serializer dùng chung không đọc lại được list bất biến (xem `CacheSerializationTest`).

## Test
`SpecFieldNormalizerTest`, `SlugsTest` (port từ v1), `CacheSerializationTest` (giá trị cache đọc lại được).
