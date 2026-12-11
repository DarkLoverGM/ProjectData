# Chuyển MySQL → MongoDB: ghi chú

Server không còn dùng MySQL nữa, dữ liệu giờ nằm trong MongoDB. File này ghi lại **những gì mới** và **những chỗ khác MySQL dễ gây lỗi**.

## 1. Cài đặt và chạy

1. Cài MongoDB 6+ (hoặc chạy bằng Docker: `docker run -d --name mongo -p 127.0.0.1:27017:27017 mongo:7`).
2. Trong `server/.env` có biến mới:
   ```
   MONGO_URI = mongodb://127.0.0.1:27017/YT
   ```
   - Dùng `127.0.0.1`, **không dùng `localhost`**: Node 17+ có thể hiểu `localhost` là `::1` (IPv6), còn mongod mặc định chỉ nghe `127.0.0.1`, kết quả là lỗi `ECONNREFUSED`.
   - Nếu không có `MONGO_URI` thì code tự dùng `mongodb://127.0.0.1:27017/<DB_NAME>`.
3. Tạo DB mới kèm tài khoản test (thay cho `database.sql`):
   ```
   npm run db:seed            # chỉ thêm/cập nhật 3 tài khoản test, không xoá gì
   npm run db:seed -- --reset # XOÁ TOÀN BỘ DB rồi seed lại
   ```
   Tài khoản: `admin@test.local`, `user1@test.local`, `user2@test.local`, mật khẩu `123456`.
4. Hoặc **chép dữ liệu cũ từ MySQL sang** (MySQL chỉ bị đọc, không bị sửa):
   ```
   npm run db:migrate             # dừng lại nếu Mongo đã có dữ liệu
   npm run db:migrate -- --drop   # xoá các collection đích rồi chép lại
   ```
   Script đọc MySQL bằng `DB_HOST/DB_USER/DB_PASS/DB_NAME` cũ trong `.env`, nên **đừng xoá mấy biến này trước khi migrate xong**.
5. Chạy server như cũ (`node server/Servertest.js`). Lúc khởi động server sẽ tự kết nối Mongo và tạo index, log sẽ in `MongoDB đã kết nối: ...`.

## 2. Bảng → collection

Tên field giữ y như tên cột cũ (`user_id`, `created_at`, `uploadAt`, ...), nên dữ liệu trả về frontend không đổi.

| MySQL              | MongoDB              |
|--------------------|----------------------|
| USERS              | `users`              |
| VIDEO              | `videos`             |
| TAG / VIDEO_TAG    | `tags` / `video_tags` |
| ACTION_VIDEO       | `action_video`       |
| ACTION_COMMENT     | `action_comment`     |
| COMMENT            | `comments`           |
| FOLLOWERS          | `followers`          |
| BLOCKED_USERS      | `blocked_users`      |
| LIBRARY            | `library`            |
| VALUE_IN_LIBRARY   | `value_in_library`   |
| NOTIFICATION       | `notifications`      |
| REPORTS            | `reports`            |
| REPORT_COMMENT     | `report_comment`     |
| USER_RESETPASS     | `user_resetpass`     |
| EMAIL_VERIFICATION | `email_verification` |
| LOGS               | không chuyển (code ghi log vào `data/log.json`, không đọc bảng này) |

## 3. Những điểm khác MySQL cần nhớ (dễ lỗi)

- **Khoá chính vẫn là field `id` (chuỗi UUID), không phải `_id`.** Mongo tự thêm `_id` (ObjectId) nhưng code không dùng. Khi viết query mới, nhớ bỏ `_id` khỏi kết quả (`NO_ID` trong `models/connectDB.js`) để không lộ ra frontend.
- **`insertOne(obj)` tự gắn `_id` vào chính object truyền vào.** Nếu định trả object đó về client, hãy truyền bản sao: `insertOne({ ...doc })`.
- **Không có FOREIGN KEY và ON DELETE CASCADE.** Xoá gì thì phải tự xoá dữ liệu liên quan. Ví dụ `AdminServices.deleteComment` tự xoá reply và like/dislike của bình luận.
- **Không có JOIN.** Các JOIN cũ được thay bằng truy vấn thêm theo danh sách id (`mapById`, `countBy` trong `connectDB.js`) hoặc `$lookup`.
- **Không có `INSERT IGNORE` / `ON DUPLICATE KEY UPDATE`.** Thay bằng `updateOne(..., { upsert: true })` cộng với **unique index**. Các index nằm trong `INDEXES` ở `connectDB.js` và được tạo lúc server khởi động. Có thêm collection hoặc khoá unique mới thì nhớ khai báo ở đó.
- **Kiểu dữ liệu phải khớp chính xác.** MySQL coi `WHERE id = 5` và `'5'` là như nhau, Mongo thì không. Mọi id đều lưu dạng chuỗi, nên code luôn `String(id)` trước khi query.
- **`undefined` trong filter thành `null`.** `findOne({ email: undefined })` sẽ khớp document có `email` null hoặc không có field `email`. Vì vậy các hàm tìm kiếm trả `null` ngay khi thiếu tham số.
- **Phân biệt hoa/thường.** MySQL (`utf8mb4_general_ci`) không phân biệt, Mongo thì có. Email/username dùng collation `CI` để `User1@Test.local` vẫn đăng nhập được. Tìm kiếm kiểu `LIKE '%x%'` được thay bằng `$regex` cờ `i`, đã escape ký tự đặc biệt.
- **Không có ON DELETE CASCADE.** Xoá 1 user trong Compass/mongosh thì video, bình luận, like, follow, thư viện... có `user_id` đó vẫn còn. Xoá user qua trang admin (`DELETE /api/admin/users/:id`, `AdminServices.deleteUser`) để xoá kèm dữ liệu. Đã lỡ xoá tay: `npm run db:cleanup` liệt kê dữ liệu mồ côi, `npm run db:cleanup -- --apply` để xoá.
- **`$inc` lỗi nếu field đang `null`.** `incrementViewCount` dùng pipeline `view = (view ?? 0) + 1`. Lúc migrate, `view` null cũng được đổi thành 0.
- **Ngày giờ lưu dạng `Date` (UTC).** Không cần `toMySQLDateTime` nữa (đã bỏ khỏi `utils/dateTime.js`). Frontend nhận chuỗi ISO và `new Date(...)` vẫn đọc đúng. `uploadAt` giờ lưu cả giờ chứ không chỉ ngày.
- **`videos.speciallist` thay cho 4 cột `start_op_time/end_op_time/start_ep_time/end_ep_time`.** Dạng `{ op?: { start, end }, ep?: { start, end } }` (giây). Video không có mốc OP/ED thì **không có field này** (không ghi null), nên luôn kiểm tra trước khi dùng (`speciallist?.op`).
- **`affectedRows` không còn.** Dùng `result.matchedCount` (update) hoặc `deletedCount` (delete).

## 4. File thay đổi / file mới

- `models/connectDB.js`: kết nối Mongo, các helper và danh sách index (**viết lại**)
- `services/*Services.js`, `services/CommentService.js`: toàn bộ query chuyển sang Mongo
- `utils/dateTime.js`: chỉ còn `dateAfterMinutes`
- `Servertest.js`: kết nối Mongo và tạo index khi khởi động
- `mongo/seed.js`: seed DB mới (**mới**)
- `mongo/migrate-from-mysql.js`: chép dữ liệu MySQL sang Mongo (**mới**)
- `database.sql`, `migrations/*.sql`: chỉ còn để tham khảo, server không dùng nữa

## 5. Dọn dẹp sau khi migrate xong

Khi đã chép dữ liệu sang Mongo và kiểm tra ổn:
- `npm uninstall mysql2` (sau đó script `db:migrate` sẽ không chạy được nữa)
- Xoá `DB_HOST/DB_USER/DB_PASS` trong `.env` (giữ `DB_NAME` nếu không đặt `MONGO_URI`)
