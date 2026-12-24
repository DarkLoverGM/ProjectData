-- =====================================================================
-- ShopNova – dữ liệu mẫu cho brand-service (brand_db)
-- Spring Boot nạp file này sau khi Hibernate tạo bảng (spring.sql.init + defer-datasource-initialization,
-- cấu hình ở config-repo/application.yml). Idempotent: ON CONFLICT DO NOTHING → chạy lại mỗi lần khởi động
-- không nhân bản dữ liệu và không ghi đè dữ liệu đã sửa qua ứng dụng. Tắt bằng SEED_DATA=never.
-- ID cố định dùng chung giữa các service: xem database/README.md.
-- =====================================================================

-- 10 thương hiệu
INSERT INTO brand ("id", "createdAt", "updatedAt", "deletedAt", "name", "slug", "logoUrl", "description", "website", "isActive") VALUES
  ('b1000000-0000-4000-8000-000000000001', '2026-01-11 08:00:00+07'::timestamptz, '2026-01-11 08:00:00+07'::timestamptz, NULL, 'Apple', 'apple', 'https://picsum.photos/seed/brand-apple/200/200', 'Thương hiệu công nghệ Mỹ: iPhone, iPad, MacBook', 'https://www.apple.com/vn', TRUE),
  ('b1000000-0000-4000-8000-000000000002', '2026-01-12 08:00:00+07'::timestamptz, '2026-01-12 08:00:00+07'::timestamptz, NULL, 'Samsung', 'samsung', 'https://picsum.photos/seed/brand-samsung/200/200', 'Tập đoàn điện tử Hàn Quốc', 'https://www.samsung.com/vn', TRUE),
  ('b1000000-0000-4000-8000-000000000003', '2026-01-13 08:00:00+07'::timestamptz, '2026-01-13 08:00:00+07'::timestamptz, NULL, 'Xiaomi', 'xiaomi', 'https://picsum.photos/seed/brand-xiaomi/200/200', 'Điện thoại, thiết bị thông minh giá tốt', 'https://www.mi.com/vn', TRUE),
  ('b1000000-0000-4000-8000-000000000004', '2026-01-14 08:00:00+07'::timestamptz, '2026-01-14 08:00:00+07'::timestamptz, NULL, 'ASUS', 'asus', 'https://picsum.photos/seed/brand-asus/200/200', 'Laptop, linh kiện máy tính Đài Loan', 'https://www.asus.com/vn', TRUE),
  ('b1000000-0000-4000-8000-000000000005', '2026-01-15 08:00:00+07'::timestamptz, '2026-01-15 08:00:00+07'::timestamptz, NULL, 'Sony', 'sony', 'https://picsum.photos/seed/brand-sony/200/200', 'Thiết bị âm thanh, giải trí Nhật Bản', 'https://www.sony.com.vn', TRUE),
  ('b1000000-0000-4000-8000-000000000006', '2026-01-16 08:00:00+07'::timestamptz, '2026-01-16 08:00:00+07'::timestamptz, NULL, 'Coolmate', 'coolmate', 'https://picsum.photos/seed/brand-coolmate/200/200', 'Thời trang nam Việt Nam', 'https://www.coolmate.me', TRUE),
  ('b1000000-0000-4000-8000-000000000007', '2026-01-17 08:00:00+07'::timestamptz, '2026-01-17 08:00:00+07'::timestamptz, NULL, 'Canifa', 'canifa', 'https://picsum.photos/seed/brand-canifa/200/200', 'Thời trang gia đình Việt Nam', 'https://canifa.com', TRUE),
  ('b1000000-0000-4000-8000-000000000008', '2026-01-18 08:00:00+07'::timestamptz, '2026-01-18 08:00:00+07'::timestamptz, NULL, 'Sunhouse', 'sunhouse', 'https://picsum.photos/seed/brand-sunhouse/200/200', 'Đồ gia dụng Việt Nam', 'https://sunhouse.com.vn', TRUE),
  ('b1000000-0000-4000-8000-000000000009', '2026-01-19 08:00:00+07'::timestamptz, '2026-01-19 08:00:00+07'::timestamptz, NULL, 'Lock&Lock', 'lock-lock', 'https://picsum.photos/seed/brand-lock-lock/200/200', 'Hộp đựng thực phẩm Hàn Quốc', 'https://locknlock.vn', TRUE),
  ('b1000000-0000-4000-8000-000000000010', '2026-01-20 08:00:00+07'::timestamptz, '2026-01-20 08:00:00+07'::timestamptz, NULL, 'Cocoon', 'cocoon', 'https://picsum.photos/seed/brand-cocoon/200/200', 'Mỹ phẩm thuần chay Việt Nam', 'https://cocoonvietnam.com', TRUE)
ON CONFLICT DO NOTHING;
