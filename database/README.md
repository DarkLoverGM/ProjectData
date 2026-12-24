# Dữ liệu mẫu (seed SQL) – ShopNova Microservices

Mỗi microservice có **database riêng** (database-per-service) trong cùng một container PostgreSQL
`shopnova-ms-postgres` (cổng host `5433`, user/pass `social` / `social`). Các database được tạo bởi
`docker/init-databases.sql`. Dữ liệu mẫu của từng service nằm **trong chính service đó**:
`services/<service>/src/main/resources/db/seed.sql`.

## 1. Danh sách file seed và số dòng

| Service | Database | File seed | Bảng → số dòng mẫu |
|---|---|---|---|
| auth-service | `auth_db` | `services/auth-service/src/main/resources/db/seed.sql` | `users` 16 |
| customer-service | `customer_db` | `services/customer-service/src/main/resources/db/seed.sql` | `customer` 9 |
| shop-service | `shop_db` | `services/shop-service/src/main/resources/db/seed.sql` | `shop` 4 |
| category-service | `category_db` | `services/category-service/src/main/resources/db/seed.sql` | `category` 8 (6 gốc + 2 con) |
| brand-service | `brand_db` | `services/brand-service/src/main/resources/db/seed.sql` | `brand` 10 |
| product-service | `product_db` | `services/product-service/src/main/resources/db/seed.sql` | `products` 16, `stock_reservation` 13, `stock_reservation_item` 19 |
| cart-service | `cart_db` | `services/cart-service/src/main/resources/db/seed.sql` | `cart_item` 8 |
| campaign-service | `campaign_db` | `services/campaign-service/src/main/resources/db/seed.sql` | `campaign` 4, `campaign_product` 8 |
| review-service | `review_db` | `services/review-service/src/main/resources/db/seed.sql` | `comment` 14 (10 đánh giá có sao + trả lời/câu hỏi) |
| coupon-service | `coupon_db` | `services/coupon-service/src/main/resources/db/seed.sql` | `coupon` 9, `user_coupon` 10, `coupon_redemption` 7 |
| order-service | `order_db` | `services/order-service/src/main/resources/db/seed.sql` | `orders` 13, `order_detail` 19 |
| complaint-service | `complaint_db` | `services/complaint-service/src/main/resources/db/seed.sql` | `complaint` 5 |
| chat-service | `chat_db` | `services/chat-service/src/main/resources/db/seed.sql` | `conversations` 5, `chat_messages` 13 |

Các service không có DataSource (gateway, config, discovery, media, notification, assistant) không có seed.
Bảng `outbox_event`, `processed_event`, `refresh_tokens` để trống.

## 2. Tài khoản mẫu

Mật khẩu chung cho **tất cả** tài khoản: **`Password@123`** (BCrypt `$2b$`, cost 10).
Đăng nhập bằng email **hoặc** username: `POST http://localhost:3000/api/auth/login`
với body `{"identifier": "admin", "password": "Password@123"}`
(giới hạn 10 lần/phút).

| Username | Email | Vai trò | Mục đích |
|---|---|---|---|
| `admin` | admin@shopnova.vn | admin | Quản trị toàn sàn (duyệt shop, sản phẩm, sự kiện, mã giảm giá) |
| `staff.lan` | staff@shopnova.vn | staff | Nhân viên CSKH – xử lý khiếu nại |
| `shipper.hung` | shipper.hung@shopnova.vn | shipper | Shipper (đơn đã giao / đang giao) |
| `shipper.tuan` | shipper.tuan@shopnova.vn | shipper | Shipper thứ 2 |
| `techzone` | techzone@shopnova.vn | seller | Chủ shop **TechZone Official** (điện thoại, tai nghe) |
| `maifashion` | maifashion@shopnova.vn | seller | Chủ shop **Mai Fashion** (thời trang) |
| `nhaxinh` | nhaxinh@shopnova.vn | seller | Chủ shop **Nhà Xinh Decor** (gia dụng) |
| `habeauty` | habeauty@shopnova.vn | customer | Đã đăng ký shop **Hà Beauty** đang *chờ duyệt* → admin duyệt thì được nâng lên seller |
| `an.nguyen` | an.nguyen@gmail.com | customer | Khách hàng – có đơn đã giao + đơn đang giao, giỏ hàng |
| `bich.tran` | bich.tran@gmail.com | customer | Khách hàng |
| `cuong.le` | cuong.le@gmail.com | customer | Khách hàng |
| `dung.pham` | dung.pham@gmail.com | customer | Khách hàng |
| `duc.hoang` | duc.hoang@gmail.com | customer | Khách hàng |
| `giang.huynh` | giang.huynh@gmail.com | customer | Khách hàng |
| `huy.vu` | huy.vu@gmail.com | customer | Khách hàng |
| `kim.do` | kim.do@gmail.com | customer | Khách hàng |

Cả 16 tài khoản đã được kiểm tra đăng nhập thành công qua gateway (JWT trả về đúng role).

## 3. ID cố định dùng chung giữa các service

Mọi ID có dạng `<tiền tố>000000-0000-4000-8000-0000000000NN` (NN = số thứ tự), nên dễ tham chiếu chéo.

| Đối tượng | Tiền tố ID | Ví dụ |
|---|---|---|
| User (auth_db) | `a1000000-…` | `…0001` admin, `…0005` techzone, `…0009` an.nguyen |
| Customer (customer_db) | `c1000000-…` | `c1000000-…-000000000009` ↔ user `a1000000-…-000000000009` (NN trùng nhau, 0008–0016) |
| Shop | `5e000000-…` | `…0001` TechZone Official, `…0002` Mai Fashion, `…0003` Nhà Xinh Decor, `…0004` Hà Beauty (pending) |
| Category | `ca000000-…` | `…0001`–`…0006` gốc; `…0007` Tai nghe & Âm thanh (con của 0001); `…0008` Đồ dùng nhà bếp (con của 0005) |
| Brand | `b1000000-…` | `…0001` Apple, `…0002` Samsung, `…0003` Xiaomi, `…0004` ASUS, `…0005` Sony, `…0006` Coolmate, `…0007` Canifa, `…0008` Sunhouse, `…0009` Lock&Lock, `…0010` Cocoon |
| Product | `d1000000-…` | xem bảng dưới |
| Campaign | `ce000000-…` | `…0001` Siêu sale 12.12 (đã kết thúc), `…0002` Giáng sinh 2026 (đang diễn ra), `…0003` Tết 2027 (sắp tới), `…0004` Back to School (đã tắt) |
| Coupon | `c0000000-…` | `…0001` WELCOME50K, `…0002` GIAM10, `…0003` FREESHIP30, `…0004` TECHZONE5 (shop), `…0005` MAIFASHION20K (shop), `…0006` SALE1111 (hết hạn), `…0007` XMAS2026, `…0008` TET2027 (sắp tới), `…0009` NOEL50 (đã tắt) |
| Order | `0d000000-…` | xem bảng dưới |
| Complaint | `7a000000-…` | 5 khiếu nại: resolved / in_progress / rejected / open ×2 |
| Conversation | `7b000000-…` | 5 hội thoại người mua ↔ chủ shop (`…0005` với admin) |

### Sản phẩm

| ID (NN) | SKU | Tên | Shop | Trạng thái |
|---|---|---|---|---|
| 01 | TZ-IP15-128 | iPhone 15 128GB | TechZone | approved |
| 02 | TZ-SS-S24-256 | Samsung Galaxy S24 256GB | TechZone | approved |
| 03 | TZ-XM-RN13 | Xiaomi Redmi Note 13 | TechZone | approved |
| 04 | SN-ASUS-VB15 | Laptop ASUS Vivobook 15 OLED | Sàn (shopId NULL) | approved |
| 05 | SN-APL-MBA-M2 | MacBook Air M2 | Sàn | approved |
| 06 | TZ-SONY-XM5 | Tai nghe Sony WH-1000XM5 | TechZone | approved |
| 07 | MF-CM-TEE-01 | Áo thun nam Coolmate | Mai Fashion | approved |
| 08 | MF-CM-POLO-01 | Áo polo nam Coolmate | Mai Fashion | approved |
| 09 | MF-CNF-DRESS-01 | Váy liền hoa nhí Canifa | Mai Fashion | approved |
| 10 | MF-CNF-JEAN-01 | Quần jean nữ Canifa | Mai Fashion | approved |
| 11 | NX-SH-RC18 | Nồi cơm điện Sunhouse 1.8L | Nhà Xinh | approved |
| 12 | NX-LL-GLASS3 | Bộ 3 hộp thủy tinh Lock&Lock | Nhà Xinh | approved |
| 13 | NX-SH-PAN26 | Chảo chống dính Sunhouse 26cm | Nhà Xinh | approved |
| 14 | SN-CC-MW310 | Nước tẩy trang Cocoon 310ml | Sàn | approved |
| 15 | NX-DEC-LAMP01 | Đèn ngủ gỗ decor | Nhà Xinh | approved |
| 16 | MF-CM-JKT-01 | Áo khoác gió nam Coolmate | Mai Fashion | **pending** (chờ admin duyệt) |

### Đơn hàng

| ID (NN) | Mã đơn | Khách | Shop | Trạng thái |
|---|---|---|---|---|
| 01 | ORD-20261105-K7Q2M | an.nguyen | TechZone | delivered (vnpay) |
| 02 | ORD-20261108-B3X9P | bich.tran | Mai Fashion | delivered (cod) |
| 03 | ORD-20261112-H8N4T | cuong.le | Nhà Xinh | delivered (momo) |
| 04 | ORD-20261120-Z2C6R | dung.pham | Sàn | delivered (bank_transfer) |
| 05 | ORD-20261125-M5V1D | duc.hoang | Mai Fashion | delivered (cod) |
| 06 | ORD-20261202-Q9L3F | giang.huynh | Sàn | delivered (cod) |
| 07 | ORD-20261218-T4R8W | an.nguyen | TechZone | shipping |
| 08 | ORD-20261220-A6E2J | huy.vu | TechZone | confirmed (đã thanh toán vnpay) |
| 09 | ORD-20261221-P1S7K | kim.do | Nhà Xinh | confirmed |
| 10 | ORD-20261223-N2D5G | bich.tran | Sàn | pending |
| 11 | ORD-20261223-Y8U3H | cuong.le | Mai Fashion | pending |
| 12 | ORD-20261210-C5F9Z | dung.pham | TechZone | cancelled |
| 13 | ORD-20261215-W3G6B | duc.hoang | Nhà Xinh | cancelled |

### Tính nhất quán giữa các DB (đã kiểm tra)

- `products.shopId/categoryId/brandId` tồn tại trong `shop_db`, `category_db`, `brand_db`.
- `orders.userId/customerId/shopId/shipperId/reservationId/couponId` khớp `auth_db`, `customer_db`, `shop_db`,
  `product_db.stock_reservation`, `coupon_db`; `order_detail.productId` thuộc đúng shop của đơn;
  `subtotal − discountAmount + shippingFee = totalAmount`; chi tiết đặt chỗ kho = chi tiết đơn.
- `products.soldCount` = tổng số lượng trong các đơn chưa hủy; `ratingAvg/reviewCount` khớp `review_db`.
- `coupon.usedCount` = số `coupon_redemption` reserved/confirmed; redemption khớp mã đơn/coupon/user của đơn.
- `shop.availableBalance` = tổng (subtotal − phí sàn 5%) của các đơn đã giao.
- Hội thoại: `sellerId` = chủ shop; người gửi tin nhắn thuộc hội thoại.

## 4. Cơ chế nạp dữ liệu

- Cấu hình chung trong `config-repo/application.yml`:
  `spring.sql.init.mode: ${SEED_DATA:always}`, `data-locations: optional:classpath:db/seed.sql`,
  `spring.jpa.defer-datasource-initialization: true` → Hibernate tạo bảng **trước**, rồi Spring chạy `seed.sql`.
- Chạy **mỗi lần service khởi động**, nhưng **idempotent**: mọi câu lệnh `INSERT … ON CONFLICT DO NOTHING`
  nên không nhân bản dữ liệu và không ghi đè dữ liệu đã sửa qua ứng dụng.
- **Tắt seed**: đặt biến môi trường `SEED_DATA=never` (ví dụ trong `.env` hoặc `docker-compose.yml`).
- **Reset về dữ liệu mẫu ban đầu**: xóa volume rồi chạy lại
  ```bash
  docker compose down -v
  docker compose up -d
  ```
- Sửa `seed.sql` chỉ có hiệu lực sau khi **build lại image** service đó (file nằm trong jar):
  `docker compose up -d --build <service>`; dòng đã tồn tại (cùng ID) sẽ không bị cập nhật – cần reset volume.

## 5. Xem dữ liệu bằng psql

```bash
# Danh sách database
docker exec -it shopnova-ms-postgres psql -U social -d postgres -c '\l'

# Vào một database
docker exec -it shopnova-ms-postgres psql -U social -d order_db

# Ví dụ truy vấn (tên cột camelCase phải đặt trong dấu ngoặc kép)
docker exec shopnova-ms-postgres psql -U social -d auth_db \
  -c 'SELECT username, email, role FROM users ORDER BY id;'
docker exec shopnova-ms-postgres psql -U social -d order_db \
  -c 'SELECT "orderCode", status, "totalAmount" FROM orders ORDER BY "createdAt";'
```

Hoặc dùng công cụ GUI (DBeaver, pgAdmin…): host `localhost`, port `5433`, user `social`, password `social`.
