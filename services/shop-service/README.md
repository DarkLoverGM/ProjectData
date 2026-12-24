# shop-service (cổng 8107, DB `shop_db`)

Gian hàng C2C: đăng ký shop, chủ shop sửa thông tin, Admin/Staff duyệt / đình chỉ kèm điểm phạt, ví người bán.
Port từ `backend/src/shops` (bản v1: phần shop của `catalog-service`).

## Bảng (chỉ của service này)
| Bảng | Ghi chú |
|---|---|
| `shop` | `ownerId` (→ auth-service) chỉ là cột UUID, **không có khóa ngoại**; unique `ownerId`, unique `slug`. `status`: `pending \| approved \| suspended`. `penaltyPoints` (≥ 10 tự đình chỉ), `escrowBalance`, `availableBalance`, `ratingAvg`. |

`outbox_event`, `processed_event` do common-messaging tạo.

## API public (qua gateway `/api/shops/**`)
| Route | Ghi chú |
|---|---|
| `GET /api/shops` | public; chỉ shop `approved`, kèm `owner` (không email). `?all=true` → mọi shop, `owner` kèm email |
| `GET /api/shops/me` | shop của tôi (hoặc `null`), `owner` đầy đủ |
| `POST /api/shops/register` | 201; `name` 2–120 ký tự, `description`, `logoUrl`, `businessLicenseUrl` (URL); đã có shop → 409 |
| `PATCH /api/shops/me` | sửa shop của mình; chưa có → 404 |
| `PATCH /api/shops/:id/review` | admin/staff; `{status, addPenaltyPoints?}`; điểm phạt ≥ 10 → `suspended` |
| `GET /api/shops/:idOrSlug` | public; kèm `owner` (không email) |

## API nội bộ cung cấp (`X-Internal-Token`)
| Endpoint | Trả về |
|---|---|
| `GET /internal/shops/{id}` | ShopDto (cột của shop, không kèm owner) / 404 |
| `GET /internal/shops/by-owner/{ownerId}` | ShopDto / 404 |
| `POST /internal/shops/batch` `{ids}` | ShopDto[] |
| `GET /internal/assistant/shops` | `[{id, name, status, ratingAvg, ownerId}]` mọi shop, điểm cao trước (assistant: dò tên shop khớp từ khóa, tên / chủ shop của sản phẩm, danh sách shop) |
| `GET /internal/assistant/shops/info?name=` | shop (mọi trạng thái) tên chứa `name`, điểm cao nhất: `{id, name, description, status, ratingAvg, penaltyPoints, createdAt}` / 404 (assistant `get_shop_info`) |
| `GET /internal/assistant/shops/contact?name=` | shop **đã duyệt** đầu tiên tên chứa `name` (ILIKE): `{id, name, ownerId}` / 404 (assistant `propose_action` contact_seller) |

## API nội bộ gọi đi
- auth-service `POST /internal/users/batch` → `owner` (1 lời gọi mỗi response). auth lỗi → `owner: null`, trang vẫn trả.

## Sự kiện miền
| Hướng | Sự kiện | Ghi chú |
|---|---|---|
| phát | `shop.approved` `{shopId, ownerId}` | khi duyệt ra `approved` → auth-service nâng role `customer` → `seller` |
| phát | `shop.changed` `{shopId}` | MỌI lần ghi shop (đăng ký, sửa, duyệt, cộng ví) → product / campaign / coupon xóa cache shop |
| nghe | `order.delivered` `{orderId, shopId, sellerPayout, ...}` | `availableBalance += sellerPayout` (bỏ qua nếu `shopId` null), rồi phát `shop.changed`. Chống trùng theo event id |

## Cache / Realtime
Không có (các service khác cache dữ liệu shop và xóa theo `shop.changed`).
