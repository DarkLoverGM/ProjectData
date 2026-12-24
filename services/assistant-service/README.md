# assistant-service (cổng 8116, không có DB)

Trợ lý AI **Nova** (Google Gemini, function calling, Server-Sent Events). Port từ `backend/src/assistant`
(NestJS) qua bản Java v1 (`../backend-java/services/assistant-service`) — route, status code, JSON và định dạng SSE
giữ nguyên để `AssistantChatWidget` của frontend chạy không cần sửa.

Service **không có database**. Ở v1 mỗi công cụ gọi 1 endpoint của 1 service "to" (catalog JOIN sẵn sản phẩm +
danh mục + thương hiệu + shop + đánh giá + sự kiện). Ở v2 dữ liệu nằm ở 10 service, mỗi service chỉ trả dữ liệu
**của bảng mình** qua `/internal/assistant/**`; assistant **ghép lại** (pattern *API Composition*), không service nào
phải gọi dây chuyền sang service khác chỉ để phục vụ trợ lý.

## API public (qua gateway)

| Route | Mô tả |
|---|---|
| `POST /api/assistant/chat` | `@Public` (token tùy chọn), rate limit 15/phút, **200** `{ reply, products, actions }` |
| `POST /api/assistant/chat/stream` | như trên nhưng trả `text/event-stream`: mỗi sự kiện `data: {"type": ...}\n\n` |

Body: `{ messages: [{ role: "user" \| "model", text (1–2000 ký tự), productIds? (≤ 10 UUID) }] }`, 1–20 tin, tin
cuối phải của user. Sai định dạng → 400 JSON (thông báo kiểu class-validator); quá rate limit → 429 JSON.

Sự kiện stream: `status` `{text}` (đang chạy công cụ), `delta` `{text}` (chữ mới), `reset` `{text}` (stream lỗi giữa
chừng và sẽ chạy lại — thay toàn bộ nội dung đang hiện), `done` `{reply, products, actions}`, `error` `{message}`.
Như bản NestJS, header SSE được gửi ngay nên các lỗi sau đó (thiếu `GEMINI_API_KEY`, bận, quá tải, tin cuối không
phải của user...) đến dưới dạng sự kiện `error` với HTTP 200; bản `/chat` trả lỗi JSON với status tương ứng (503/400/502).

`products` = thẻ sản phẩm (`{ id, slug, name, price, salePrice, thumbnailUrl, ratingAvg, stock }`) của các sản phẩm đã
tra cứu **và được nhắc tới trong câu trả lời** (+ sản phẩm trong nút "thêm vào giỏ"). `actions` = nút xác nhận
(`add_to_cart`, `apply_coupon`, `cancel_order`, `create_complaint`, `contact_seller`, tối đa 4) — trợ lý không tự
ghi dữ liệu, frontend gọi API thật khi khách bấm.

## Cấu trúc

| Package | Nội dung |
|---|---|
| `web` | `AssistantController` (JSON + SSE ghi thẳng ra response, client ngắt → dừng sinh), DTO + validation |
| `chat` | `AssistantService` (vòng function calling ≤ 6 lượt, lượt cuối `mode: NONE`; tra cứu sẵn; cache; giới hạn đồng thời), `ChatText`, `Prompts` (system prompt + 13 khai báo hàm, nguyên văn NestJS trong `resources/assistant/`) |
| `gemini` | `GeminiStreamer` (`streamGenerateContent?alt=sse`, timeout, hedging), `JdkGeminiTransport` (`java.net.http.HttpClient` riêng — **không** dùng `RestClient.Builder` load-balanced vì bean đó gắn secret nội bộ) |
| `tools` | `AssistantTools` (13 công cụ + `propose_action`, `estimate_checkout` tính tách đơn / phí ship / mã lợi nhất — giữ nguyên v1), `Backends` (nguồn dữ liệu của công cụ: trả JSON y như v1; ghép đơn hàng + tên shop, khiếu nại + mã đơn) |
| `catalog` | `CatalogComposer` (port `AssistantCatalogService` của catalog v1: tìm kiếm, tra cứu sẵn, chi tiết, đánh giá, danh mục, shop, sự kiện, resolve), `CatalogApis` (lời gọi nội bộ), `RefData` (danh mục / thương hiệu / shop, cache bộ nhớ 60 s), `AssistantText` (tách từ khóa, khoảng giá, ý sắp xếp, loại sản phẩm, chủ đề câu hỏi tiếp nối — hàm thuần) |

## Ghép dữ liệu (API Composition)

| Công cụ | Lời gọi nội bộ |
|---|---|
| `search_products`, tra cứu sẵn | danh mục + thương hiệu + shop (cache 60 s) → product `POST /internal/assistant/products/search` (từ khóa kèm id danh mục / thương hiệu / shop có tên khớp; lọc chặt "tính năng" không ra gì → gọi lần 2 nới lỏng) → review `POST /internal/assistant/reviews/highlights` |
| `get_product_detail` | product `POST .../products/resolve` → campaign `GET /internal/assistant/campaigns/by-product/{id}` (+ tên từ cache) |
| `get_product_reviews` | product `resolve` → review `GET /internal/assistant/reviews/{productId}` |
| `list_categories_and_brands` | category `GET /internal/assistant/categories` + brand `GET /internal/assistant/brands` |
| `get_shop_info` | không tên: shop `GET /internal/assistant/shops` (lọc `approved`, 20 shop điểm cao); có tên: shop `GET .../shops/info?name=` → product `search` theo `shopId` (top 6 bán chạy + `productCount`) |
| `list_active_campaigns` | campaign `GET /internal/assistant/campaigns` → product `resolve` các sản phẩm đăng ký |
| `list_active_coupons` | coupon `GET /internal/assistant/coupons` |
| `estimate_checkout` | (cart `GET /internal/assistant/cart/{userId}`) → product `resolve` (+ tên / chủ shop từ cache) → coupon `POST /internal/assistant/coupons/evaluate` |
| `get_my_cart` | cart `GET /internal/assistant/cart/{userId}` |
| `get_my_orders`, `get_order_by_code` | order `GET /internal/assistant/orders[/by-code]` → `shopId` đổi thành tên shop (cache shop) |
| `get_my_complaints` | complaint `GET /internal/assistant/complaints` → order `POST /internal/assistant/orders/codes` |
| `propose_action` | add_to_cart / contact_seller: product `resolve`; apply_coupon: cart + coupon evaluate; cancel_order / create_complaint: order by-code; contact_seller theo tên shop: shop `GET .../shops/contact` |

Dữ liệu phụ lỗi khi ĐỌC → bỏ trống (tên danh mục / thương hiệu / shop = null, `reviewHighlights` = null,
`activeCampaigns` = [], mã đơn của khiếu nại = null); dữ liệu chính của công cụ lỗi → công cụ trả `{ error: "INTERNAL_ERROR" }`
cho model (như v1).

## Hành vi giữ nguyên từ NestJS / v1
- Model chính `GEMINI_MODEL` + `GEMINI_FALLBACK_MODELS`; lượt đầu thử model hiện tại 2 lần rồi chuyển model dự phòng,
  các lượt sau giữ model (thoughtSignature gắn với model); thử lại tối đa 3 lần với backoff 400 ms × lần khi 429/500/503/504,
  lỗi giữa stream hoặc stream đóng mà chưa có `finishReason` (đã hiện chữ → gửi `reset`).
- Không có dữ liệu đầu tiên sau **10 s** → hủy & thử lại; tổng **30 s**/request. Chưa có dữ liệu sau 3 s (lượt đầu) /
  3,5 s thì bắn thêm 1 request song song, lấy request về trước, hủy request còn lại; lúc đông (> nửa sức chứa) không hedging.
- Tra cứu sẵn (xem bảng trên) đưa kết quả vào system prompt để thường chỉ cần 1 lượt.
- Câu hỏi 1 lượt không dùng công cụ cá nhân được cache **3 phút** (tối đa 300 mục, khóa theo khách/đã đăng nhập +
  câu hỏi đã bỏ dấu).
- `ASSISTANT_MAX_CONCURRENT` (mặc định 8) cuộc chat đồng thời / instance; vượt → 503 "Trợ lý đang bận, bạn vui lòng
  thử lại sau ít giây". Thiếu `GEMINI_API_KEY` → 503 "Trợ lý AI chưa được cấu hình (thiếu GEMINI_API_KEY)".
- Công cụ trong cùng 1 lượt chạy song song (virtual thread); công cụ lỗi → `{ error: "INTERNAL_ERROR" }` cho model.
- Công cụ cá nhân (`get_my_cart`, `get_my_orders`, `get_order_by_code`, `get_my_complaints`) cần đăng nhập
  (`NOT_LOGGED_IN`); userId luôn lấy từ token, không bao giờ từ model.

## Khác biệt so với v1
- Tìm kiếm: v1 so regex trên chuỗi ghép `mô tả ‖ thương hiệu ‖ danh mục ‖ shop` trong SQL. v2 dò tên danh mục /
  thương hiệu / shop ở assistant (`AssistantText.nameMatches`: cùng regex đầu từ, bỏ dấu bằng `Normalizer` ≈ `unaccent`)
  rồi gửi danh sách id cho product-service; điểm số và thứ tự kết quả như v1.
- "Đã dùng mã" (`alreadyUsedByYou`, kiểm tra mã) tính từ `coupon_redemption` của coupon-service (CONTRACTS §4) thay cho
  "đơn chưa hủy" — cùng ý nghĩa.
- Danh mục / thương hiệu / shop được cache trong bộ nhớ 60 s (đổi tên shop có thể trễ tới 60 s trong câu trả lời).

## Cấu hình (`config-repo/assistant-service.yml`, biến môi trường)

`GEMINI_API_KEY` (bắt buộc để chat), `GEMINI_MODEL` (`gemini-flash-lite-latest`), `GEMINI_FALLBACK_MODELS`
(`gemini-3.1-flash-lite`, phân tách bằng dấu phẩy), `ASSISTANT_MAX_CONCURRENT` (8), `GEMINI_BASE_URL`
(mặc định API v1beta của Google). Không nghe Redis Stream (`shopnova.messaging.consumer-enabled: false`).

## Test
`AssistantServiceTest` (port `assistant.service.spec.ts`: giới hạn đồng thời, reset khi stream đứt, actions không
cache, thiếu key, vòng công cụ + body gửi lại kèm thoughtSignature, cache, hedging, đổi model), `ChatTextTest`,
`AssistantToolsTest` (tính tiền, thêm vào giỏ, hủy đơn, CSKH) — 20 test của v1; `AssistantTextTest` (tách từ khóa /
giá / chủ đề, chuyển từ catalog-service v1); `CatalogComposerTest` (dò tên không dấu, danh mục con, lọc tính năng rồi nới
lỏng, ghép tên + tóm tắt đánh giá, resolve kèm chủ shop); `BackendsTest` (đổi `shopId` → tên shop giữ vị trí khóa).
