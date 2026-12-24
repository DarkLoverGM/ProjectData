-- =====================================================================
-- ShopNova – dữ liệu mẫu cho campaign-service (campaign_db)
-- Spring Boot nạp file này sau khi Hibernate tạo bảng (spring.sql.init + defer-datasource-initialization,
-- cấu hình ở config-repo/application.yml). Idempotent: ON CONFLICT DO NOTHING → chạy lại mỗi lần khởi động
-- không nhân bản dữ liệu và không ghi đè dữ liệu đã sửa qua ứng dụng. Tắt bằng SEED_DATA=never.
-- ID cố định dùng chung giữa các service: xem database/README.md.
-- =====================================================================

-- 4 sự kiện: đã kết thúc / đang diễn ra / sắp diễn ra / đã tắt
INSERT INTO campaign ("id", "createdAt", "updatedAt", "deletedAt", "name", "slug", "bannerUrl", "description", "startDate", "endDate", "minDiscountPercent", "maxSlots", "isActive") VALUES
  ('ce000000-0000-4000-8000-000000000001', '2026-12-01 08:00:00+07'::timestamptz, '2026-12-01 08:00:00+07'::timestamptz, NULL, 'Siêu sale 12.12', 'sieu-sale-12-12', 'https://picsum.photos/seed/sieu-sale-12-12/1200/400', 'Ngày hội mua sắm 12.12 – giảm đến 50%', '2026-12-10 00:00:00+07'::timestamptz, '2026-12-14 23:59:59+07'::timestamptz, 10, 30, TRUE),
  ('ce000000-0000-4000-8000-000000000002', '2026-12-01 08:00:00+07'::timestamptz, '2026-12-01 08:00:00+07'::timestamptz, NULL, 'Giáng sinh an lành 2026', 'giang-sinh-an-lanh-2026', 'https://picsum.photos/seed/giang-sinh-an-lanh-2026/1200/400', 'Quà Noel giảm sâu cho cả nhà', '2026-12-20 00:00:00+07'::timestamptz, '2026-12-31 23:59:59+07'::timestamptz, 5, 20, TRUE),
  ('ce000000-0000-4000-8000-000000000003', '2026-12-01 08:00:00+07'::timestamptz, '2026-12-01 08:00:00+07'::timestamptz, NULL, 'Tết sum vầy 2027', 'tet-sum-vay-2027', 'https://picsum.photos/seed/tet-sum-vay-2027/1200/400', 'Sắm Tết Đinh Mùi – sắp diễn ra', '2027-01-15 00:00:00+07'::timestamptz, '2027-02-05 23:59:59+07'::timestamptz, 10, 50, TRUE),
  ('ce000000-0000-4000-8000-000000000004', '2026-07-15 08:00:00+07'::timestamptz, '2026-07-15 08:00:00+07'::timestamptz, NULL, 'Back to School 2026', 'back-to-school-2026', 'https://picsum.photos/seed/back-to-school-2026/1200/400', 'Laptop, phụ kiện cho mùa tựu trường (đã kết thúc)', '2026-08-01 00:00:00+07'::timestamptz, '2026-08-31 23:59:59+07'::timestamptz, 5, 20, FALSE)
ON CONFLICT DO NOTHING;

-- Đăng ký sản phẩm vào sự kiện (approved khớp products.salePrice)
INSERT INTO campaign_product ("id", "createdAt", "updatedAt", "campaignId", "productId", "shopId", "campaignPrice", "status") VALUES
  ('cf000000-0000-4000-8000-000000000001', '2026-12-05 10:00:00+07'::timestamptz, '2026-12-06 10:00:00+07'::timestamptz, 'ce000000-0000-4000-8000-000000000001', 'd1000000-0000-4000-8000-000000000001', '5e000000-0000-4000-8000-000000000001', 18490000, 'approved'),
  ('cf000000-0000-4000-8000-000000000002', '2026-12-05 10:00:00+07'::timestamptz, '2026-12-06 10:00:00+07'::timestamptz, 'ce000000-0000-4000-8000-000000000001', 'd1000000-0000-4000-8000-000000000006', '5e000000-0000-4000-8000-000000000001', 6990000, 'approved'),
  ('cf000000-0000-4000-8000-000000000003', '2026-12-05 10:00:00+07'::timestamptz, '2026-12-06 10:00:00+07'::timestamptz, 'ce000000-0000-4000-8000-000000000002', 'd1000000-0000-4000-8000-000000000009', '5e000000-0000-4000-8000-000000000002', 399000, 'approved'),
  ('cf000000-0000-4000-8000-000000000004', '2026-12-05 10:00:00+07'::timestamptz, '2026-12-06 10:00:00+07'::timestamptz, 'ce000000-0000-4000-8000-000000000002', 'd1000000-0000-4000-8000-000000000011', '5e000000-0000-4000-8000-000000000003', 790000, 'approved'),
  ('cf000000-0000-4000-8000-000000000005', '2026-12-05 10:00:00+07'::timestamptz, '2026-12-06 10:00:00+07'::timestamptz, 'ce000000-0000-4000-8000-000000000002', 'd1000000-0000-4000-8000-000000000008', '5e000000-0000-4000-8000-000000000002', 259000, 'pending'),
  ('cf000000-0000-4000-8000-000000000006', '2026-12-05 10:00:00+07'::timestamptz, '2026-12-06 10:00:00+07'::timestamptz, 'ce000000-0000-4000-8000-000000000003', 'd1000000-0000-4000-8000-000000000002', '5e000000-0000-4000-8000-000000000001', 20990000, 'approved'),
  ('cf000000-0000-4000-8000-000000000007', '2026-12-05 10:00:00+07'::timestamptz, '2026-12-06 10:00:00+07'::timestamptz, 'ce000000-0000-4000-8000-000000000003', 'd1000000-0000-4000-8000-000000000012', '5e000000-0000-4000-8000-000000000003', 299000, 'pending'),
  ('cf000000-0000-4000-8000-000000000008', '2026-12-05 10:00:00+07'::timestamptz, '2026-12-06 10:00:00+07'::timestamptz, 'ce000000-0000-4000-8000-000000000002', 'd1000000-0000-4000-8000-000000000013', '5e000000-0000-4000-8000-000000000003', 310000, 'rejected')
ON CONFLICT DO NOTHING;
