// Giới hạn số request /api được xử lý CÙNG LÚC trên toàn server (không phân biệt ai gọi).
// Rate limit theo người/máy không cứu được khi bị gọi dồn từ rất nhiều nơi; quá mức này thì
// trả 503 ngay thay vì để request xếp hàng giữ RAM (body, kết nối DB...) đến khi server sập.
const MAX_IN_FLIGHT = Number(process.env.MAX_IN_FLIGHT) || 100;

let inFlight = 0;

function loadShedding(req, res, next) {
  if (inFlight >= MAX_IN_FLIGHT) {
    res.set('Retry-After', '5');
    return res.status(503).json({ code: 'SERVER_BUSY', error: 'Server đang quá tải, vui lòng thử lại sau vài giây' });
  }

  inFlight++;
  let released = false;
  // 'finish' khi trả xong, 'close' khi client ngắt giữa chừng; chỉ trừ 1 lần
  const release = () => {
    if (released) return;
    released = true;
    inFlight--;
  };
  res.on('finish', release);
  res.on('close', release);
  next();
}

module.exports = { loadShedding };
