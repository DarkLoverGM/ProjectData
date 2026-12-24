-- =====================================================================
-- ShopNova – dữ liệu mẫu cho complaint-service (complaint_db)
-- Spring Boot nạp file này sau khi Hibernate tạo bảng (spring.sql.init + defer-datasource-initialization,
-- cấu hình ở config-repo/application.yml). Idempotent: ON CONFLICT DO NOTHING → chạy lại mỗi lần khởi động
-- không nhân bản dữ liệu và không ghi đè dữ liệu đã sửa qua ứng dụng. Tắt bằng SEED_DATA=never.
-- ID cố định dùng chung giữa các service: xem database/README.md.
-- =====================================================================

-- Khiếu nại: open / in_progress / resolved / rejected
INSERT INTO complaint ("id", "createdAt", "updatedAt", "userId", "orderId", "subject", "content", "evidenceUrls", "status", "handledById", "staffReply", "repliedAt") VALUES
  ('7a000000-0000-4000-8000-000000000001', '2026-11-11 10:00:00+07'::timestamptz, '2026-11-12 15:00:00+07'::timestamptz, 'a1000000-0000-4000-8000-000000000009', '0d000000-0000-4000-8000-000000000001', 'Tai nghe bị rè bên trái', 'Tai nghe Sony nhận ngày 08/11 bị rè bên trái khi bật chống ồn. Mong shop hỗ trợ đổi mới.', ARRAY['https://picsum.photos/seed/complaint-1/800/600']::text[], 'resolved', 'a1000000-0000-4000-8000-000000000002', 'ShopNova đã liên hệ TechZone đổi sản phẩm mới cho bạn, shipper sẽ lấy hàng lỗi trong 2 ngày tới.', '2026-11-12 15:00:00+07'::timestamptz),
  ('7a000000-0000-4000-8000-000000000002', '2026-11-12 08:30:00+07'::timestamptz, '2026-11-12 08:30:00+07'::timestamptz, 'a1000000-0000-4000-8000-000000000010', '0d000000-0000-4000-8000-000000000002', 'Váy giao sai size', 'Mình đặt size M nhưng nhận được size L.', '{}'::text[], 'in_progress', 'a1000000-0000-4000-8000-000000000002', NULL, NULL),
  ('7a000000-0000-4000-8000-000000000003', '2026-11-29 19:00:00+07'::timestamptz, '2026-11-30 09:00:00+07'::timestamptz, 'a1000000-0000-4000-8000-000000000013', '0d000000-0000-4000-8000-000000000005', 'Áo polo khác màu so với ảnh', 'Màu áo thực tế đậm hơn nhiều so với hình trên web.', ARRAY['https://picsum.photos/seed/complaint-3/800/600']::text[], 'rejected', 'a1000000-0000-4000-8000-000000000001', 'Màu sắc có thể chênh lệch nhẹ do ánh sáng chụp; sản phẩm vẫn đúng mã màu shop công bố.', '2026-11-30 09:00:00+07'::timestamptz),
  ('7a000000-0000-4000-8000-000000000004', '2026-12-23 18:00:00+07'::timestamptz, '2026-12-23 18:00:00+07'::timestamptz, 'a1000000-0000-4000-8000-000000000009', '0d000000-0000-4000-8000-000000000007', 'Đơn hàng giao chậm', 'Đơn ORD-20261218-T4R8W đã 5 ngày vẫn đang giao.', '{}'::text[], 'open', NULL, NULL, NULL),
  ('7a000000-0000-4000-8000-000000000005', '2026-12-22 07:45:00+07'::timestamptz, '2026-12-22 07:45:00+07'::timestamptz, 'a1000000-0000-4000-8000-000000000015', NULL, 'Không nhận được mã OTP', 'Mình không nhận được email xác nhận khi đổi mật khẩu.', '{}'::text[], 'open', NULL, NULL, NULL)
ON CONFLICT DO NOTHING;
