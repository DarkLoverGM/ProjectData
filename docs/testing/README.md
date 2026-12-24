# Tài liệu kiểm thử (Lab 05)

Các file Markdown trong thư mục này **thay cho các tập tin Excel** mà Lab 05 yêu cầu nộp:

| Yêu cầu trong đề | File thay thế | Nội dung |
|---|---|---|
| `HoTenKhongDau_MSSV.xlsx` – tự kiểm thử (3 Worksheet CRUD / Technical / Business) | [TEST_CASES.md](TEST_CASES.md) | 3 sheet giữ đúng cột của đề + phụ lục 78 kịch bản chi tiết (CRUD 25, Technical 33, Business 20) |
| `HoTenKhongDau_MSSV_HoTenSinhVienKiemTra.xlsx` – kiểm tra chéo | [CROSS_CHECK.md](CROSS_CHECK.md) | Cùng cấu trúc 3 sheet + bảng lỗi / mức độ / đề xuất / trạng thái khắc phục + xác nhận |

Cột kết quả đều để trống / "Chưa chạy": chỉ điền sau khi thực sự chạy kiểm thử. Nếu cần nộp đúng định dạng `.xlsx`,
sao chép từng bảng sang một Worksheet cùng tên (CRUD, Technical, Business).

## Chạy hệ thống

```bash
cd backend-microservices
docker compose up -d --build      # postgres, redis, config, eureka, gateway, 16 service + frontend Next.js (mã nguồn ./frontend)
docker compose ps                 # chờ tất cả healthy / running
```

| Thành phần | Địa chỉ |
|---|---|
| API Gateway | http://localhost:3000/api (Swagger gộp: http://localhost:3000/docs) |
| Eureka | http://localhost:8761 |
| Config Server | http://localhost:8888/product-service/default |
| Redis (stream Lab 04) | `docker exec shopnova-ms-redis redis-cli XINFO GROUPS shopnova:demo:email` |
| Frontend (`./frontend`, container `shopnova-ms-frontend`) | http://localhost:3001 |

Tài khoản và dữ liệu mẫu (admin, staff, seller, shipper, customer, sản phẩm, mã giảm giá…): xem `database/README.md`.

## Chạy kiểm thử API bằng Postman

1. Import `postman/ShopNova-Lab01-03.postman_collection.json` (biến `baseUrl = http://localhost:3000/api`).
2. Sửa biến `adminIdentifier` / `adminPassword` theo tài khoản admin mẫu.
3. Chạy cả collection (Runner) hoặc từng thư mục: Auth → Category → Brand → Product → Quy trình đặt hàng → Dọn dữ liệu.
   Request đặt hàng có pre-request script tự lấy và giải Proof-of-Work.

Chạy bằng dòng lệnh với Newman:

```bash
npx newman run postman/ShopNova-Lab01-03.postman_collection.json \
  --env-var "adminIdentifier=<email admin mẫu>" \
  --env-var "adminPassword=<mật khẩu admin mẫu>"
```

Các kịch bản không có trong collection (Consumer Redis Streams dừng / dead letter, Load Balancing 2 instance, Config refresh, service
ngừng hoạt động, giao diện) thực hiện thủ công theo cột "Các bước" trong [TEST_CASES.md](TEST_CASES.md).

Unit test của từng service: `mvn test` (thư mục gốc `backend-microservices`).
