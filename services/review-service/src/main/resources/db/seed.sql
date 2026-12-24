-- =====================================================================
-- ShopNova – dữ liệu mẫu cho review-service (review_db)
-- Spring Boot nạp file này sau khi Hibernate tạo bảng (spring.sql.init + defer-datasource-initialization,
-- cấu hình ở config-repo/application.yml). Idempotent: ON CONFLICT DO NOTHING → chạy lại mỗi lần khởi động
-- không nhân bản dữ liệu và không ghi đè dữ liệu đã sửa qua ứng dụng. Tắt bằng SEED_DATA=never.
-- ID cố định dùng chung giữa các service: xem database/README.md.
-- =====================================================================

-- Đánh giá có sao (mua hàng đã giao, isVerifiedPurchase = true)
INSERT INTO comment ("id", "createdAt", "updatedAt", "deletedAt", "productId", "userId", "parentId", "rating", "isVerifiedPurchase", "content", "images") VALUES
  ('7c000000-0000-4000-8000-000000000001', '2026-11-09 11:15:00+07'::timestamptz, '2026-11-09 11:15:00+07'::timestamptz, NULL, 'd1000000-0000-4000-8000-000000000001', 'a1000000-0000-4000-8000-000000000009', NULL, 5, TRUE, 'Máy đẹp, giao nhanh, đóng hộp cẩn thận. Shop tư vấn nhiệt tình!', ARRAY['https://picsum.photos/seed/review-1/600/600']::text[]),
  ('7c000000-0000-4000-8000-000000000002', '2026-11-09 12:15:00+07'::timestamptz, '2026-11-09 12:15:00+07'::timestamptz, NULL, 'd1000000-0000-4000-8000-000000000006', 'a1000000-0000-4000-8000-000000000009', NULL, 5, TRUE, 'Chống ồn rất tốt, đeo cả ngày không đau tai. Đáng tiền.', '{}'::text[]),
  ('7c000000-0000-4000-8000-000000000003', '2026-11-12 17:20:00+07'::timestamptz, '2026-11-12 17:20:00+07'::timestamptz, NULL, 'd1000000-0000-4000-8000-000000000009', 'a1000000-0000-4000-8000-000000000010', NULL, 4, TRUE, 'Váy xinh, vải mát, nhưng hơi rộng một chút so với bảng size.', '{}'::text[]),
  ('7c000000-0000-4000-8000-000000000004', '2026-11-12 18:20:00+07'::timestamptz, '2026-11-12 18:20:00+07'::timestamptz, NULL, 'd1000000-0000-4000-8000-000000000010', 'a1000000-0000-4000-8000-000000000010', NULL, 5, TRUE, 'Quần đẹp, form chuẩn, sẽ ủng hộ shop tiếp.', '{}'::text[]),
  ('7c000000-0000-4000-8000-000000000005', '2026-11-16 14:05:00+07'::timestamptz, '2026-11-16 14:05:00+07'::timestamptz, NULL, 'd1000000-0000-4000-8000-000000000011', 'a1000000-0000-4000-8000-000000000011', NULL, 5, TRUE, 'Nồi nấu cơm ngon, dễ vệ sinh.', ARRAY['https://picsum.photos/seed/review-5/600/600']::text[]),
  ('7c000000-0000-4000-8000-000000000006', '2026-11-16 15:05:00+07'::timestamptz, '2026-11-16 15:05:00+07'::timestamptz, NULL, 'd1000000-0000-4000-8000-000000000012', 'a1000000-0000-4000-8000-000000000011', NULL, 4, TRUE, 'Hộp chắc chắn, nắp kín. Giao hơi chậm 1 ngày.', '{}'::text[]),
  ('7c000000-0000-4000-8000-000000000007', '2026-11-24 23:40:00+07'::timestamptz, '2026-11-24 23:40:00+07'::timestamptz, NULL, 'd1000000-0000-4000-8000-000000000004', 'a1000000-0000-4000-8000-000000000012', NULL, 4, TRUE, 'Màn OLED đẹp, chạy mượt. Loa hơi nhỏ.', '{}'::text[]),
  ('7c000000-0000-4000-8000-000000000008', '2026-11-29 19:00:00+07'::timestamptz, '2026-11-29 19:00:00+07'::timestamptz, NULL, 'd1000000-0000-4000-8000-000000000007', 'a1000000-0000-4000-8000-000000000013', NULL, 5, TRUE, 'Áo mặc mát, giặt không bị xù. Mua thêm màu khác.', '{}'::text[]),
  ('7c000000-0000-4000-8000-000000000009', '2026-11-29 20:00:00+07'::timestamptz, '2026-11-29 20:00:00+07'::timestamptz, NULL, 'd1000000-0000-4000-8000-000000000008', 'a1000000-0000-4000-8000-000000000013', NULL, 3, TRUE, 'Áo ổn nhưng màu hơi khác so với ảnh.', '{}'::text[]),
  ('7c000000-0000-4000-8000-000000000010', '2026-12-06 18:30:00+07'::timestamptz, '2026-12-06 18:30:00+07'::timestamptz, NULL, 'd1000000-0000-4000-8000-000000000014', 'a1000000-0000-4000-8000-000000000014', NULL, 5, TRUE, 'Tẩy trang sạch, không cay mắt, mùi dễ chịu.', '{}'::text[])
ON CONFLICT DO NOTHING;

-- Trả lời của người bán và câu hỏi (rating NULL)
INSERT INTO comment ("id", "createdAt", "updatedAt", "deletedAt", "productId", "userId", "parentId", "rating", "isVerifiedPurchase", "content", "images") VALUES
  ('7c000000-0000-4000-8000-000000000011', '2026-11-10 09:00:00+07'::timestamptz, '2026-11-10 09:00:00+07'::timestamptz, NULL, 'd1000000-0000-4000-8000-000000000001', 'a1000000-0000-4000-8000-000000000005', '7c000000-0000-4000-8000-000000000001', NULL, FALSE, 'Cảm ơn bạn đã tin tưởng TechZone! Chúc bạn dùng máy vui vẻ.', '{}'::text[]),
  ('7c000000-0000-4000-8000-000000000012', '2026-11-13 10:00:00+07'::timestamptz, '2026-11-13 10:00:00+07'::timestamptz, NULL, 'd1000000-0000-4000-8000-000000000009', 'a1000000-0000-4000-8000-000000000006', '7c000000-0000-4000-8000-000000000003', NULL, FALSE, 'Cảm ơn chị, lần sau chị chọn nhỏ hơn 1 size giúp shop nhé!', '{}'::text[]),
  ('7c000000-0000-4000-8000-000000000013', '2026-12-19 20:00:00+07'::timestamptz, '2026-12-19 20:00:00+07'::timestamptz, NULL, 'd1000000-0000-4000-8000-000000000002', 'a1000000-0000-4000-8000-000000000015', NULL, NULL, FALSE, 'Máy này có hỗ trợ eSIM không shop?', '{}'::text[]),
  ('7c000000-0000-4000-8000-000000000014', '2026-12-22 08:15:00+07'::timestamptz, '2026-12-22 08:15:00+07'::timestamptz, NULL, 'd1000000-0000-4000-8000-000000000005', 'a1000000-0000-4000-8000-000000000016', NULL, NULL, FALSE, 'MacBook này còn bảo hành Apple bao lâu vậy ạ?', '{}'::text[])
ON CONFLICT DO NOTHING;
