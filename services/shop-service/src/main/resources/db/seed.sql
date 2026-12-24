-- =====================================================================
-- ShopNova – dữ liệu mẫu cho shop-service (shop_db)
-- Spring Boot nạp file này sau khi Hibernate tạo bảng (spring.sql.init + defer-datasource-initialization,
-- cấu hình ở config-repo/application.yml). Idempotent: ON CONFLICT DO NOTHING → chạy lại mỗi lần khởi động
-- không nhân bản dữ liệu và không ghi đè dữ liệu đã sửa qua ứng dụng. Tắt bằng SEED_DATA=never.
-- ID cố định dùng chung giữa các service: xem database/README.md.
-- =====================================================================

-- 4 shop: 3 đã duyệt + 1 chờ duyệt. availableBalance = tổng (subtotal − phí sàn 5%) của đơn đã giao
INSERT INTO shop ("id", "createdAt", "updatedAt", "ownerId", "name", "slug", "logoUrl", "description", "businessLicenseUrl", "status", "penaltyPoints", "escrowBalance", "availableBalance", "ratingAvg") VALUES
  ('5e000000-0000-4000-8000-000000000001', '2026-02-01 09:00:00+07'::timestamptz, '2026-02-01 09:00:00+07'::timestamptz, 'a1000000-0000-4000-8000-000000000005', 'TechZone Official', 'techzone-official', 'https://picsum.photos/seed/shop-techzone-official/300/300', 'Điện thoại, tai nghe chính hãng – bảo hành 12 tháng', 'https://picsum.photos/seed/license-techzone-official/800/1100', 'approved', 0, 0, 24206000, 5.0),
  ('5e000000-0000-4000-8000-000000000002', '2026-03-01 09:00:00+07'::timestamptz, '2026-03-01 09:00:00+07'::timestamptz, 'a1000000-0000-4000-8000-000000000006', 'Mai Fashion', 'mai-fashion', 'https://picsum.photos/seed/shop-mai-fashion/300/300', 'Thời trang nam nữ Coolmate, Canifa chính hãng', 'https://picsum.photos/seed/license-mai-fashion/800/1100', 'approved', 0, 0, 2035850, 4.3),
  ('5e000000-0000-4000-8000-000000000003', '2026-04-01 09:00:00+07'::timestamptz, '2026-04-01 09:00:00+07'::timestamptz, 'a1000000-0000-4000-8000-000000000007', 'Nhà Xinh Decor', 'nha-xinh-decor', 'https://picsum.photos/seed/shop-nha-xinh-decor/300/300', 'Đồ gia dụng, nhà bếp, trang trí nhà cửa', 'https://picsum.photos/seed/license-nha-xinh-decor/800/1100', 'approved', 2, 0, 1415500, 4.5),
  ('5e000000-0000-4000-8000-000000000004', '2026-05-01 09:00:00+07'::timestamptz, '2026-05-01 09:00:00+07'::timestamptz, 'a1000000-0000-4000-8000-000000000008', 'Hà Beauty', 'ha-beauty', 'https://picsum.photos/seed/shop-ha-beauty/300/300', 'Mỹ phẩm thuần chay – đang chờ duyệt', 'https://picsum.photos/seed/license-ha-beauty/800/1100', 'pending', 0, 0, 0, 5.0)
ON CONFLICT DO NOTHING;
