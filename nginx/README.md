# Rate limit & Nginx — giải thích dễ hiểu

## 1. Vấn đề là gì?

Mỗi request gọi vào server Node đều tốn RAM và CPU. Nếu có ai đó (hoặc chính frontend bị lỗi,
ví dụ `useEffect` gọi API lặp vô hạn) gửi hàng nghìn request mỗi giây, server sẽ:

- Ngốn hết RAM → treo hoặc bị tắt.
- Spam gửi email OTP, dò mật khẩu ở trang đăng nhập.

**Rate limit** = giới hạn mỗi người chỉ được gọi bao nhiêu lần trong một khoảng thời gian.
Vượt quá thì trả lỗi `429 Too Many Requests` ngay, không xử lý tiếp → không tốn tài nguyên.

Cái khó là **"mỗi người" là ai?** Trên web không có cách nào biết chắc:

- IMEI, địa chỉ MAC: trình duyệt không cho web đọc.
- Fingerprint: máy cùng đời (vd. 2 chiếc iPhone giống nhau) ra cùng fingerprint → trùng.
- IP: cả lớp học chung 1 wifi = chung 1 IP → chặn 1 người là chặn cả lớp.
- Cookie, localStorage: người dùng xoá được.

Nên dự án không cố "biết chắc ai là ai", mà kết hợp nhiều cách đếm, mỗi cách chặn một kiểu tấn công.

## 2. Tổng quan

```
Trình duyệt ──►  NGINX (port 80)  ──►  NODE / Express (port 3001)  ──►  MongoDB
                 Lớp 1: chặn flood       Lớp 2: chặn chi tiết
                 (rất nhẹ, nhanh)        (server/middleware/rateLimit.js)
                                         Lớp 3: giới hạn tổng tải toàn server
                                         (server/middleware/loadShedding.js)
```

Ví von: Nginx là **bảo vệ ở cổng toà nhà** (đuổi đám đông), Express là **lễ tân** (kiểm tra
từng người), còn giới hạn tổng tải là **sức chứa của toà nhà** (đầy rồi thì không cho vào thêm,
bất kể là ai).

Ai gọi thì được đếm theo gì:

| Ai gọi | Đếm theo | Vượt giới hạn thì |
|---|---|---|
| Đã đăng nhập | **user ID** | Bắt giải captcha |
| Khách (chưa đăng nhập) | **device ID** (xem mục 6), chưa có thì IP | Bắt giải captcha |
| Đăng nhập / OTP / quên mật khẩu | thêm **email đích** | Chặn hẳn (429) |
| Mọi người chung 1 mạng | **IP** (trần chung, mức rất cao) | Chặn hẳn (429) |
| Toàn server | **số request đang xử lý cùng lúc** | Báo bận (503) |

## 3. Lớp 1 — Nginx (`nginx/hello-react.conf`)

Nginx là một chương trình rất nhẹ đứng trước Node. Mọi request đi qua nó trước.
Request bị chặn ở đây **không bao giờ chạm tới Node** → Node không tốn chút RAM nào.

| Đường dẫn | Mỗi thiết bị | Mỗi IP (trần chung) |
|---|---|---|
| `/api/...` (tất cả API) | ~10 request/giây, dồn được 100 | 50 request/giây, dồn được 500 |
| Đăng nhập, đăng ký, OTP, quên mật khẩu | 10 lần/phút, dồn được 20 | 10 lần/phút, dồn được 50 |
| Upload / sửa video (không tính GET) | 1 lần/phút, dồn được 20 | 10 lần/phút, dồn được 200 |
| Xin device ID mới | | 1 lần/phút, dồn được 30 |
| Số kết nối mở cùng lúc | tối đa 20 | tối đa 200 |
| Dung lượng file upload | tối đa 2100MB | |

> "Dồn được" (`burst`) nghĩa là: cho phép gửi nhanh một loạt trong lúc ngắn, sau đó phải
> chậm lại theo tốc độ trung bình. Giống cái xô nước: đổ vào nhanh được đến khi đầy,
> nước rỉ ra từ từ.

Mức của nginx **cố ý đặt cao hơn Node**: người dùng thật lỡ vượt mức thì Node sẽ hỏi captcha
(cho dùng tiếp), nginx chỉ chặn hẳn khi bị flood thật sự.

## 4. Lớp 2 — Express (`server/middleware/rateLimit.js`)

### Giới hạn theo người (user ID / device ID) — vượt thì hỏi captcha

| Limiter | Áp dụng cho | Mỗi người | Mỗi IP (trần chung, chặn hẳn) |
|---|---|---|---|
| `apiLimiter` | Tất cả `/api` | 300 request / phút | 3000 / phút |
| `authLimiter` | Đăng nhập, đăng ký, OTP, quên mật khẩu... | 5 lần / giờ | 50 / giờ |
| `uploadLimiter` | Upload / sửa video | 20 lần / giờ (chặn hẳn) | 200 / giờ |

"Mỗi người" = **user ID** nếu đã đăng nhập, không thì **device ID**, không có nữa thì IP.
Đã đăng nhập thì đổi máy hay đổi IP cũng vẫn là 1 người. Muốn có tài khoản mới phải xác thực
email bằng OTP, nên đây là cách nhận diện mạnh nhất dự án đang có.

### Giới hạn theo email — chặn hẳn

Gắn ở từng route trong `server/controllers/user/authController.js` và `passwordController.js`:

| Limiter | Áp dụng cho | Giới hạn mỗi email |
|---|---|---|
| `passwordEmailLimiter` | Đăng nhập, đổi mật khẩu | sai 10 lần / giờ (đăng nhập đúng không tính) |
| `otpSendEmailLimiter` | Gửi mã đăng ký, quên mật khẩu, gửi lại OTP | 5 mail / giờ (gửi lỗi không tính) |
| `otpVerifyEmailLimiter` | Nhập OTP quên mật khẩu | sai 5 lần / 15 phút |

**Vì sao đếm theo email?** Kẻ dò mật khẩu nhắm vào **một tài khoản**. Họ đổi máy, đổi IP, xoá
cookie thoải mái, nhưng email đích thì vẫn là email đó → vẫn bị chặn. Còn người dùng chung wifi
thì mỗi người có email riêng → không ảnh hưởng nhau.

### Captcha khi vượt giới hạn

Thay vì chặn hẳn (người thật chung mạng cũng bị chặn oan), server trả:

```json
// HTTP status 429
{ "code": "CAPTCHA_REQUIRED", "error": "Bạn thao tác quá nhanh, vui lòng xác nhận captcha để tiếp tục" }
```

Frontend tự xử lý, **các trang không cần sửa gì**:

```
fetch() bất kỳ ──► 429 CAPTCHA_REQUIRED
                   │
                   ▼
src/utils/captchaGate.js báo sự kiện "captcha:required"
                   │
                   ▼
src/components/auth/CaptchaGate.js hiện hộp captcha
                   │
       ┌───────────┴───────────┐
   nhập đúng                bấm đóng
       │                       │
POST /api/user/captcha/solve   fetch() nhận lại lỗi 429 như cũ
→ server xoá lượt đã dùng
→ tự gửi lại request ban đầu
```

Người thật giải xong là dùng tiếp; bot thì kẹt lại. Nhiều request cùng bị chặn chỉ hiện 1 hộp.

Các lỗi chặn hẳn khác vẫn có dạng `{ "code": "TOO_MANY_REQUESTS", "error": "..." }`.

## 5. Lớp 3 — Giới hạn tổng tải (`server/middleware/loadShedding.js`)

Rate limit theo từng người **không cứu được RAM** nếu bị gọi dồn từ rất nhiều nơi cùng lúc
(mỗi nơi đều chưa vượt mức của mình). Lớp này đếm **tổng số request `/api` đang xử lý cùng lúc**
trên toàn server: quá `MAX_IN_FLIGHT` (mặc định 100) thì trả ngay:

```json
// HTTP status 503, header Retry-After: 5
{ "code": "SERVER_BUSY", "error": "Server đang quá tải, vui lòng thử lại sau vài giây" }
```

Trả lỗi ngay tốn gần như 0 RAM, còn để request xếp hàng thì mỗi cái giữ body, kết nối DB...
cho tới khi server sập.

Ngoài ra đã sửa 2 chỗ làm RAM tăng mãi:

- **Captcha** (`server/services/UserServices.js`): mã hết hạn không bao giờ bị xoá khỏi RAM →
  spam `/create-captcha` là đầy. Giờ dọn mỗi phút, tối đa 10000 mã. Mỗi mã cũng chỉ được thử
  **1 lần** (trước đây nhập sai vẫn thử tiếp được → đoán mãi).
- **`/api/track`** (`server/Servertest.js`): mỗi request đọc + ghi lại toàn bộ file log, file
  không bao giờ được cắt. Giờ chỉ giữ 5000 dòng mới nhất.

## 6. Device ID — phân biệt từng khách dùng chung wifi

**Vấn đề:** cả lớp học dùng chung 1 wifi → chung 1 IP. Nếu chỉ đếm theo IP thì 5 bạn đăng nhập
xong là bạn thứ 6 bị chặn, dù chưa thử lần nào.

**Cách làm** (server: `server/middleware/deviceId.js`, frontend: `src/utils/deviceId.js`):

```
Mở web:   frontend gọi POST /api/device
          server chưa thấy ID → tạo bằng crypto.randomUUID() + chữ ký
          → ví dụ  1d3feac8-deca-4b61-....<chữ ký>
          ID được lưu ở 2 NƠI:
            ① cookie device_id   (server ghi, trình duyệt tự gửi kèm mọi request)
            ② localStorage       (frontend lưu, gửi kèm qua header X-Device-Id)

Các lần sau: server đọc ID từ cookie, không có thì đọc header
          → mỗi máy có bộ đếm riêng, không ăn lượt của nhau
```

**Lưu 2 nơi để làm gì?** Xoá một nơi thì nơi kia khôi phục lại:

| Người dùng xoá | Chuyện gì xảy ra |
|---|---|
| Chỉ cookie | Header từ localStorage vẫn gửi ID cũ → server nhận ra máy cũ và **ghi lại cookie** |
| Chỉ localStorage | Lần mở web sau, `/api/device` thấy cookie → trả ID cũ → frontend **lưu lại** |
| Cả hai | Thành máy mới → nhưng bị giới hạn (xem dưới) |

**Vì sao server tạo ID mà không để trình duyệt tự tạo?**

- `crypto.randomUUID()` trên trình duyệt chỉ chạy khi web mở bằng HTTPS hoặc `localhost`.
  Mở bằng `http://192.168.x.x` thì không có hàm này.
- Nếu trình duyệt tự tạo, kẻ spam chỉ cần mỗi lần gửi một ID mới là không bao giờ bị chặn.
  Server **ký** ID bằng `COOKIE_SECRET` (chưa đặt thì dùng `JWT_SECRET`), nên ID tự bịa
  không có chữ ký đúng → bị bỏ qua, đếm theo IP.

**Vậy xoá sạch cả hai để xin ID mới (có lượt mới) thì sao?**

Không có chỗ lưu nào ở phía người dùng mà họ không xoá được. Nên device ID chỉ là lớp phụ
cho khách, chặn kẻ spam là việc của các lớp khác:

1. **Mỗi IP chỉ xin được 30 ID mới / giờ** (`deviceIssueLimiter`). Máy đã có ID gọi lại thì không tính.
2. **Trần chung theo IP** ở mỗi loại giới hạn.
3. **Giới hạn theo email** ở đăng nhập / OTP (mục 4).
4. **Captcha**: ID mới cũng chỉ có 5 lượt đăng nhập, hết thì phải giải captcha.

| Trường hợp | Bị đếm theo |
|---|---|
| Đã đăng nhập | user ID (+ trần chung theo IP) |
| Có device ID hợp lệ (cookie hoặc header) | device ID (+ trần chung theo IP) |
| Chưa có ID / ID bị sửa, tự bịa | IP |

## 7. "trust proxy" là gì? (dòng `app.set('trust proxy', 'loopback')` trong `Servertest.js`)

Khi có Nginx đứng giữa, Node thấy **mọi request đều đến từ Nginx (`127.0.0.1`)**, không thấy IP
thật của người dùng. Hậu quả: Express tưởng tất cả mọi người là 1 người → trần chung theo IP
bị cả hệ thống dùng chung.

Nginx giải quyết bằng cách ghi IP thật vào header `X-Forwarded-For`. Dòng `trust proxy` bảo
Express: *"Nếu request đến từ chính máy này (Nginx) thì hãy đọc IP thật trong header đó"*.

Chữ `'loopback'` là để an toàn: ai gọi thẳng vào port 3001 từ máy khác thì Express **không** tin
header đó → không thể tự ghi IP giả để né giới hạn.

## 8. Cách bật Nginx

Hiện tại **chưa cần** nếu bạn chỉ đang dev — lớp Express vẫn hoạt động bình thường.
Khi muốn chạy thật:

```bash
# 1. Cài nginx
sudo apt install nginx

# 2. Gắn file config của dự án vào nginx
sudo ln -s "$PWD/nginx/hello-react.conf" /etc/nginx/conf.d/hello-react.conf

# 3. Xoá site mặc định (nó cũng chiếm port 80, sẽ bị trùng)
sudo rm /etc/nginx/sites-enabled/default

# 4. Kiểm tra config có lỗi không, rồi nạp lại
sudo nginx -t && sudo systemctl reload nginx
```

Sau đó:

1. **Frontend phải gọi qua Nginx**, không gọi thẳng `:3001` nữa.
   Đặt `REACT_APP_API_URL=http://<ip-máy-chủ>` (không có `:3001`) rồi `npm run build` lại.
2. **Thêm địa chỉ mới vào CORS** trong `server/Servertest.js` (mục `cors({ origin: [...] })`)
   nếu mở web qua địa chỉ đó.
3. **(Nên làm)** Đổi `server.listen(PORT, "0.0.0.0")` thành `"127.0.0.1"` để không ai gọi
   thẳng vào Node được nữa — bắt buộc phải đi qua Nginx.

## 9. Muốn chỉnh giới hạn thì sửa ở đâu?

| Muốn chỉnh | Sửa file | Sửa gì |
|---|---|---|
| Giới hạn theo người / email / IP | `server/middleware/rateLimit.js` | `windowMs` (thời gian) và `limit` (số lần) |
| Số request xử lý cùng lúc | `server/.env` | `MAX_IN_FLIGHT=100` |
| Giới hạn ở Nginx | `nginx/hello-react.conf` | `rate=` (tốc độ) và `burst=` (số dồn được) |
| Secret ký device ID | `server/.env` | thêm `COOKIE_SECRET=<chuỗi ngẫu nhiên dài>` |

> Đổi `COOKIE_SECRET` thì mọi device ID cũ mất hiệu lực, mỗi máy sẽ được cấp ID mới — không sao cả.

Hạ mức ở Node thì nên giữ nginx cao hơn, không thì nginx chặn hẳn trước khi Node kịp hỏi captcha.

Sửa Express thì **khởi động lại server Node**. Sửa Nginx thì chạy
`sudo nginx -t && sudo systemctl reload nginx`.

## 10. Lưu ý

- Bộ đếm của Express nằm trong RAM của 1 process. Nếu sau này chạy nhiều instance
  (PM2 cluster...), mỗi instance đếm riêng → cần chuyển sang lưu bằng Redis.
- Rate limit chỉ áp dụng cho HTTP, **chưa** giới hạn số tin nhắn gửi qua WebSocket.
- **Giới hạn theo email có mặt trái:** kẻ xấu cố tình nhập sai mật khẩu email của người khác
  10 lần thì chủ tài khoản thật cũng bị khoá đăng nhập 1 giờ. Đây là đánh đổi thường gặp.
- Captcha của dự án khá đơn giản (chữ SVG), bot có OCR vẫn có thể giải được. Lúc đó các giới hạn
  theo email và theo IP vẫn còn chặn.
- Upload video vượt giới hạn thì chặn hẳn, không hỏi captcha (upload dùng XHR, không đi qua
  lớp captcha của `fetch`).
- Chế độ ẩn danh / trình duyệt chặn cả cookie lẫn localStorage → không có device ID → đếm theo IP.
- Mấy request đầu tiên của máy mới (trước khi `/api/device` trả về) vẫn đếm theo IP.
