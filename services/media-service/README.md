# media-service (cổng 8114, không DB/Redis)

Upload và phục vụ ảnh — port từ `backend/src/uploads` + `useStaticAssets('/uploads')` (giữ nguyên bản v1).

## Lưu trữ
Thư mục `UPLOAD_DIR` (docker: volume `/app/uploads`) — không có bảng nào.

## API public
| Route | Ghi chú |
|---|---|
| `POST /api/uploads` | **Cần đăng nhập**. Multipart field `file`, tối đa 5MB (vượt → 413 `File too large`). Loại ảnh xác định bằng **magic bytes** (JPEG/PNG/GIF/WEBP), không tin mimetype/tên tệp client gửi; sai → 400 `Chỉ hỗ trợ tệp hình ảnh (JPG, PNG, WEBP, GIF)`. Tên tệp `<epochMillis>-<12 hex ngẫu nhiên><đuôi theo loại thật>`. Trả 201 `{url, filename, size, mimetype}`. |
| `GET /uploads/{filename}` | Public. Chỉ tệp phẳng trong `UPLOAD_DIR` (không `..`, không symlink), Content-Type lấy lại từ magic bytes (không phải ảnh → 404). `Cache-Control: public, max-age=31536000, immutable`. |

## Cấu hình (`config-repo/media-service.yml`)
- `UPLOAD_DIR` (mặc định `./uploads`)
- `PUBLIC_BASE_URL` — gốc URL ảnh trả về; rỗng thì suy từ request (tôn trọng `X-Forwarded-Host/Proto` của gateway).
- Giới hạn multipart 5MB/6MB, `server.tomcat.max-swallow-size: 10MB` (để client nhận được 413).

## API nội bộ / sự kiện / cache
Không dùng, không cung cấp.
