-- =====================================================================
-- ShopNova – dữ liệu mẫu cho customer-service (customer_db)
-- Spring Boot nạp file này sau khi Hibernate tạo bảng (spring.sql.init + defer-datasource-initialization,
-- cấu hình ở config-repo/application.yml). Idempotent: ON CONFLICT DO NOTHING → chạy lại mỗi lần khởi động
-- không nhân bản dữ liệu và không ghi đè dữ liệu đã sửa qua ứng dụng. Tắt bằng SEED_DATA=never.
-- ID cố định dùng chung giữa các service: xem database/README.md.
-- =====================================================================

-- Hồ sơ khách hàng (userId = users.id ở auth_db); loyaltyPoints = 1 điểm / 10.000đ đã đặt
INSERT INTO customer ("id", "createdAt", "updatedAt", "userId", "fullName", "phone", "email", "address", "city", "district", "ward", "dateOfBirth", "gender", "loyaltyPoints") VALUES
  ('c1000000-0000-4000-8000-000000000008', '2026-09-09 09:08:00+07'::timestamptz, '2026-09-09 09:08:00+07'::timestamptz, 'a1000000-0000-4000-8000-000000000008', 'Bùi Thu Hà', '0905123408', 'habeauty@shopnova.vn', '45 Trần Phú', 'Đà Nẵng', 'Quận Hải Châu', 'Phường Phước Ninh', DATE '1994-03-12', 'female', 0),
  ('c1000000-0000-4000-8000-000000000009', '2026-01-10 09:09:00+07'::timestamptz, '2026-01-10 09:09:00+07'::timestamptz, 'a1000000-0000-4000-8000-000000000009', 'Nguyễn Văn An', '0912345609', 'an.nguyen@gmail.com', '12 Nguyễn Huệ', 'TP. Hồ Chí Minh', 'Quận 1', 'Phường Bến Nghé', DATE '1995-05-20', 'male', 2987),
  ('c1000000-0000-4000-8000-000000000010', '2026-02-11 09:10:00+07'::timestamptz, '2026-02-11 09:10:00+07'::timestamptz, 'a1000000-0000-4000-8000-000000000010', 'Trần Thị Bích', '0987654310', 'bich.tran@gmail.com', '88 Láng Hạ', 'Hà Nội', 'Quận Đống Đa', 'Phường Láng Hạ', DATE '1998-11-02', 'female', 2576),
  ('c1000000-0000-4000-8000-000000000011', '2026-03-12 09:11:00+07'::timestamptz, '2026-03-12 09:11:00+07'::timestamptz, 'a1000000-0000-4000-8000-000000000011', 'Lê Hoàng Cường', '0934567811', 'cuong.le@gmail.com', '215 Lê Văn Việt', 'TP. Hồ Chí Minh', 'TP. Thủ Đức', 'Phường Hiệp Phú', DATE '1992-07-15', 'male', 228),
  ('c1000000-0000-4000-8000-000000000012', '2026-04-13 09:12:00+07'::timestamptz, '2026-04-13 09:12:00+07'::timestamptz, 'a1000000-0000-4000-8000-000000000012', 'Phạm Thị Dung', '0978123412', 'dung.pham@gmail.com', '30 Hai Bà Trưng', 'Hà Nội', 'Quận Hoàn Kiếm', 'Phường Tràng Tiền', DATE '2000-01-25', 'female', 2088),
  ('c1000000-0000-4000-8000-000000000013', '2026-05-14 09:13:00+07'::timestamptz, '2026-05-14 09:13:00+07'::timestamptz, 'a1000000-0000-4000-8000-000000000013', 'Hoàng Minh Đức', '0369852113', 'duc.hoang@gmail.com', '102 Nguyễn Văn Linh', 'Đà Nẵng', 'Quận Thanh Khê', 'Phường Vĩnh Trung', DATE '1990-09-09', 'male', 178),
  ('c1000000-0000-4000-8000-000000000014', '2026-06-15 09:14:00+07'::timestamptz, '2026-06-15 09:14:00+07'::timestamptz, 'a1000000-0000-4000-8000-000000000014', 'Huỳnh Thị Giang', '0398765414', 'giang.huynh@gmail.com', '56 Mậu Thân', 'Cần Thơ', 'Quận Ninh Kiều', 'Phường An Hòa', DATE '1997-04-18', 'female', 51),
  ('c1000000-0000-4000-8000-000000000015', '2026-07-16 09:15:00+07'::timestamptz, '2026-07-16 09:15:00+07'::timestamptz, 'a1000000-0000-4000-8000-000000000015', 'Vũ Quang Huy', '0823456715', 'huy.vu@gmail.com', '7 Lạch Tray', 'Hải Phòng', 'Quận Ngô Quyền', 'Phường Lạch Tray', DATE '1996-12-30', 'male', 2099),
  ('c1000000-0000-4000-8000-000000000016', '2026-08-17 09:16:00+07'::timestamptz, '2026-08-17 09:16:00+07'::timestamptz, 'a1000000-0000-4000-8000-000000000016', 'Đỗ Thị Kim', '0856789016', 'kim.do@gmail.com', '19 Lý Thường Kiệt', 'Huế', 'Quận Phú Xuân', 'Phường Phú Nhuận', DATE '2001-06-06', 'female', 66)
ON CONFLICT DO NOTHING;
