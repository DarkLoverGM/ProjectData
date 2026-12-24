# Kiểm tra chéo – ShopNova Microservices (thay cho `HoTenKhongDau_MSSV_HoTenSinhVienKiemTra.xlsx`)

> Theo Lab 05 – mục **KIỂM TRA CHÉO**:
> - Sử dụng **cấu trúc tập tin đã xây dựng ở phần tự kiểm thử** ([TEST_CASES.md](TEST_CASES.md)): 3 Worksheet CRUD, Technical, Business.
> - Lưu thành tập tin mới tên `HoTenKhongDau_MSSV_HoTenSinhVienKiemTra` (bản Markdown: sao chép file này, đổi tên tương ứng,
>   vd. `CROSS_CHECK_NguyenVanA.md`).
> - Kiểm thử các chức năng và ghi nhận kết quả trên **từng Worksheet**.
> - Ghi nhận lỗi, chức năng chưa hoàn thành và đề xuất hướng cải thiện.
> - Gửi kết quả cho sinh viên được kiểm tra để khắc phục lỗi.
>
> **Kết quả kiểm tra chéo phải phản ánh đúng tình trạng thực tế của Project.** Mọi ô kết quả bên dưới để trống cho tới khi kiểm tra.

## Thông tin kiểm tra

| Mục | Người được kiểm tra | Người kiểm tra |
|---|---|---|
| Họ tên | _(điền)_ | _(điền)_ |
| MSSV | _(điền)_ | _(điền)_ |
| Lớp / Nhóm | _(điền)_ | _(điền)_ |
| Đề tài | Sàn thương mại điện tử C2C ShopNova | — |
| Link GitHub / nhánh / commit được kiểm tra | _(điền)_ | — |
| Ngày kiểm tra | — | _(điền)_ |
| Môi trường chạy | — | _(vd. Docker Compose, máy ..., RAM ...)_ |

Quy ước: cột **Đạt** đánh `☑` (đạt) / `☒` (không đạt) / `—` (không áp dụng); **Mức độ**: Nghiêm trọng / Cao / Trung bình / Thấp;
**Trạng thái khắc phục**: Chưa khắc phục / Đang khắc phục / Đã khắc phục (người được kiểm tra cập nhật) / Đã xác nhận (người kiểm tra xác nhận lại).

---

## Sheet 1 – CRUD

| STT | Chức năng | Danh sách | Chi tiết | Thêm | Sửa | Xóa | Tìm kiếm | Validation | Lỗi/Góp ý |
|---|---|---|---|---|---|---|---|---|---|
| 1 | Quản lý tài khoản / người dùng (auth-service) | ☐ | ☐ | ☐ | ☐ | — | ☐ | ☐ | |
| 2 | Quản lý danh mục (category-service) | ☐ | ☐ | ☐ | ☐ | ☐ | — | ☐ | |
| 3 | Quản lý thương hiệu (brand-service) | ☐ | ☐ | ☐ | ☐ | ☐ | — | ☐ | |
| 4 | Quản lý sản phẩm (product-service) | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | |
| 5 | Quản lý khách hàng (customer-service) | ☐ | ☐ | ☐ | ☐ | — | ☐ | ☐ | |
| 6 | Quản lý gian hàng / nhà bán (shop-service) | ☐ | ☐ | ☐ | ☐ | — | ☐ | ☐ | |
| 7 | Giỏ hàng (cart-service) | ☐ | — | ☐ | ☐ | ☐ | — | ☐ | |
| 8 | Quản lý mã giảm giá (coupon-service) | ☐ | ☐ | ☐ | ☐ | ☐ | — | ☐ | |
| 9 | Quản lý sự kiện khuyến mãi (campaign-service) | ☐ | ☐ | ☐ | ☐ | ☐ | — | ☐ | |
| 10 | Đánh giá / bình luận (review-service) | ☐ | — | ☐ | ☐ | ☐ | — | ☐ | |
| 11 | Khiếu nại (complaint-service) | ☐ | — | ☐ | ☐ | — | ☐ | ☐ | |
| 12 | Quản lý đơn hàng (order-service) | ☐ | ☐ | ☐ | ☐ | — | ☐ | ☐ | |
| 13 | Thông báo (notification-service) | ☐ | — | — | ☐ | — | — | — | |

## Sheet 2 – Technical

| STT | Nội dung kiểm thử | Kết quả mong muốn | Đạt | Lỗi/Góp ý |
|---|---|---|---|---|
| 1 | Khởi động các Microservices | Khởi động thành công | ☐ | |
| 2 | Kết nối Database | Kết nối thành công | ☐ | |
| 3 | Frontend kết nối Backend | Gửi và nhận dữ liệu thành công | ☑ | Frontend `./frontend` (cổng 3001) gọi Gateway `:3000/api`: các API frontend dùng trả 200, CORS cho `http://localhost:3001` (kiểm tra bằng curl, 24/12/2026) |
| 4 | Gọi API giữa các Service (RestClient) | Nhận và xử lý đúng dữ liệu | ☐ | |
| 5 | Gửi và nhận Message qua Redis Streams (thay RabbitMQ) | Message được xử lý thành công | ☐ | |
| 6 | Consumer ngừng hoạt động | Message chờ xử lý trong Stream (consumer group) | ☐ | |
| 7 | Consumer hoạt động trở lại | Tiếp tục xử lý Message | ☐ | |
| 8 | Message được nhận nhiều lần | Không tạo dữ liệu nghiệp vụ trùng lặp | ☐ | |
| 9 | Tác vụ định kỳ (Scheduler) | Thực hiện đúng lịch đã cấu hình (nếu có) | ☐ | |
| 10 | Ghi nhận lỗi (Logging) | Thông tin lỗi được ghi nhận phù hợp | ☐ | |
| 11 | Microservice được gọi ngừng hoạt động | Thông báo lỗi phù hợp | ☐ | |
| 12 | Exception Handling | Xử lý và trả về lỗi phù hợp | ☐ | |
| 13 | Sử dụng tài khoản giả lập / tài khoản mẫu (Mock Authentication) | Sử dụng đúng thông tin người dùng | ☐ | |
| 14 | `@Async` – xử lý đồng bộ và bất đồng bộ | `/async` nhanh hơn `/sync` | ☐ | |
| 15 | Message không hợp lệ → Dead letter | Message vào stream `…:dead`, không lặp vô hạn | ☐ | |
| 16 | Message Broker (Redis) ngừng hoạt động | Thông báo lỗi 503 rõ ràng | ☐ | |
| 17 | Sự kiện miền Redis Streams + Outbox | Xử lý đúng một lần | ☐ | |
| 18 | Eureka – đăng ký service | Tất cả service UP | ☐ | |
| 19 | Load Balancing (2 instance product-service) | Phân phối luân phiên, chịu lỗi 1 instance | ☐ | |
| 20 | API Gateway – định tuyến, CORS, chặn `/internal/**` | Định tuyến đúng, API nội bộ không lộ | ☐ | |
| 21 | Config Server – cấu hình tập trung, làm mới | Đổi cấu hình không sửa mã | ☐ | |
| 22 | Rate Limit | Vượt ngưỡng trả 429 | ☐ | |
| 23 | Bảo mật cấu hình (.env, .gitignore, thông báo lỗi) | Không lộ thông tin nhạy cảm | ☐ | |

## Sheet 3 – Business

| STT | Nội dung kiểm thử | Kết quả mong muốn | Đạt | Lỗi/Góp ý |
|---|---|---|---|---|
| 1 | Lập đơn hàng | Tạo đơn hàng thành công | ☐ | |
| 2 | Kiểm tra tồn kho | Không cho phép bán vượt tồn kho | ☐ | |
| 3 | Kiểm tra sản phẩm / giá bán | Sản phẩm không hợp lệ bị từ chối | ☐ | |
| 4 | Tính tổng tiền đơn hàng | Tính toán chính xác | ☐ | |
| 5 | Áp dụng mã giảm giá | Giảm đúng, mã không hợp lệ bị từ chối | ☐ | |
| 6 | Chống đặt trùng / chống bot | Không tạo đơn trùng | ☐ | |
| 7 | Xác nhận đơn hàng | Cập nhật đúng trạng thái | ☐ | |
| 8 | Hủy đơn hàng | Xử lý đúng quy định nghiệp vụ, hoàn kho | ☐ | |
| 9 | Gửi thông báo xác nhận | Message được gửi và xử lý | ☐ | |
| 10 | Giao hàng và thanh toán | Trạng thái và thanh toán cập nhật đúng | ☐ | |
| 11 | Bù trừ Saga khi service lỗi | Không trừ kho / giữ mã sai | ☐ | |
| 12 | Đăng ký gian hàng → duyệt → bán hàng | Đúng quy trình duyệt | ☐ | |
| 13 | Đánh giá sản phẩm sau khi nhận hàng | Đúng điều kiện, điểm cập nhật | ☐ | |
| 14 | Thống kê doanh thu | Hiển thị đúng kết quả | ☐ | |
| 15 | Quy trình End-to-End trên giao diện | Hoàn chỉnh từ đầu đến cuối | ☐ | |
| 16 | Giao diện theo vai trò (admin / seller / shipper) | Đúng chức năng theo vai trò | ☐ | |
| 17 | Validation, Loading, thông báo, Responsive | Hiển thị đúng trên các kích thước màn hình | ☐ | |

Kịch bản chi tiết để thực hiện từng mục: xem Phụ lục trong [TEST_CASES.md](TEST_CASES.md) (mã CRUD-xx, TECH-xx, BUS-xx).

---

## Danh sách lỗi phát hiện và đề xuất

| STT | Sheet / STT mục | Mã TC | Mô tả lỗi / chức năng chưa hoàn thành | Bước tái hiện | Mức độ | Đề xuất hướng cải thiện | Trạng thái khắc phục | Ngày khắc phục | Ghi chú |
|---|---|---|---|---|---|---|---|---|---|
| 1 | | | | | | | | | |
| 2 | | | | | | | | | |
| 3 | | | | | | | | | |
| 4 | | | | | | | | | |
| 5 | | | | | | | | | |

## Tổng hợp kết quả

| Sheet | Tổng mục | Đạt | Không đạt | Không áp dụng |
|---|---|---|---|---|
| CRUD | 13 | | | |
| Technical | 23 | | | |
| Business | 17 | | | |

Nhận xét chung của người kiểm tra:

> _(điền)_

## Xác nhận

| | Người kiểm tra | Người được kiểm tra |
|---|---|---|
| Họ tên | _(điền)_ | _(điền)_ |
| Ngày gửi kết quả / ngày nhận | _(điền)_ | _(điền)_ |
| Xác nhận (ký / ghi tên) | _(ký)_ | _(ký)_ |
| Xác nhận đã khắc phục lỗi (người kiểm tra kiểm lại) | _(ký, ngày)_ | — |
