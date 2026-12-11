const express = require('express');
const http = require('http');
const fs = require('fs');
const cors = require('cors');
const cookieParser = require('cookie-parser');
const path = require('path');
const ws = require('ws');
const realtime = require('./utils/realtime');
require("dotenv").config({ path: path.join(__dirname, '.env'),debug:'true' });

const { verifyToken } = require('./middleware/verifyJWT');
const {
  apiLimiter, authLimiter, uploadLimiter, deviceIssueLimiter, captchaLimiter, CAPTCHA_PATHS
} = require('./middleware/rateLimit');
const { deviceId, issueDeviceId } = require('./middleware/deviceId');
const { loadShedding } = require('./middleware/loadShedding');
const VideoControllers = require('./controllers/VideoControllers');
const UserControllers = require('./controllers/UserController');
const FollowerControllers = require('./controllers/user/followController');
const AdminControllers = require('./controllers/AdminController');
const GoogleAuthControllers = require('./controllers/user/googleAuthController');
const StudioControllers = require('./controllers/StudioController');
const TagControllers = require('./controllers/TagController');
const SearchControllers = require('./controllers/SearchController');

const VideoServices = require('./services/VideoServices');
const videoService = new VideoServices();

const app = express();
const PORT = process.env.PORT || 3001;
// Chỉ tin X-Forwarded-For khi request đến từ nginx trên cùng máy (nginx/hello-react.conf);
// client gọi thẳng vào port 3001 thì req.ip vẫn là IP thật, không giả header được.
app.set('trust proxy', 'loopback');

// Log all requests
// app.use((req, res, next) => {
//   console.log(`[${new Date().toISOString()}] ${req.method} ${req.url} (Origin: ${req.headers.origin})`);
//   next();
// });

// Middlewares
app.use(cookieParser());
app.use(deviceId);
// 2mb: phụ đề của video dài gửi lên dạng JSON có thể vượt mức mặc định 100kb
app.use(express.json({ limit: '2mb' }));
app.use(cors({
  origin: [
    "http://192.168.100.122:3000",
    "http://localhost:3000",
    "http://192.168.1.7:3000",
    "http://192.168.100.122:8081"
  ],
  credentials: true
}));

// Admin root route (đặt trước express.static để không bị index.html đè)
app.get("/", (req, res) => {
  res.json({ message: "Chào admin!", user: req.user });
});

// Trang quản trị (HTML/JS thuần trong server/admin), dữ liệu lấy qua /api/admin/*
app.use('/admin', express.static(path.join(__dirname, 'admin'), { index: 'index.html' }));

// Serve static assets từ thư mục build & public.
// build/static/* có hash trong tên file nên cache vĩnh viễn được; các file còn
// lại (index.html, manifest…) thì phải revalidate để không phục vụ bản cũ.
app.use(express.static(path.join(__dirname, '../build'), {
  index: false,
  setHeaders: (res, filePath) => {
    const isHashed = filePath.includes(`${path.sep}static${path.sep}`);
    res.setHeader(
      'Cache-Control',
      isHashed ? 'public, max-age=31536000, immutable' : 'no-cache'
    );
  }
}));
// Thumbnail / avatar / video: cho cache 1 ngày thay vì tải lại mỗi lần điều hướng.
// uploads/ chứa video, thumbnail, avatar, ảnh bìa người dùng đăng (xem videoCoreController.js, utils/imageUpload.js), public/ chứa file cũ và file tĩnh.
app.use(express.static(path.join(__dirname, 'uploads'), {
  maxAge: '1d'
}));
app.use(express.static(path.join(__dirname, '../public'), {
  maxAge: '1d'
}));

// Rate limit: đặt trước các route; limiter riêng của auth/upload chạy sau limiter chung
app.use('/api', apiLimiter);
app.use([
  '/api/user/login',
  '/api/user/register',        // gồm cả /register/send-code
  '/api/user/forgot-password', // request / verify / resend-otp / reset
  '/api/user/find-user',
  '/api/user/change-password',
  '/api/user/verify-captcha',
  '/api/auth/firebase'
], authLimiter);
app.use(['/api/video/upload', '/api/videos/upload', '/api/studio/videos'], uploadLimiter);
app.use(CAPTCHA_PATHS, captchaLimiter);
// Sau rate limit: request bị chặn 429 trả về ngay, không chiếm chỗ của request thật
app.use('/api', loadShedding);

// Cấp device id cho frontend (middleware/deviceId.js)
app.post('/api/device', deviceIssueLimiter, issueDeviceId);

// Mount API routes
app.use('/api/user', UserControllers);
app.use('/api/videos', VideoControllers);
app.use('/api/video', VideoControllers); // Unified endpoint for /api/video upload
app.use('/api/follow', FollowerControllers);
app.use('/api/admin', AdminControllers);
app.use('/api/auth', GoogleAuthControllers);
app.use('/api/studio', StudioControllers);
app.use('/api/tag', TagControllers);
app.use('/api/search', SearchControllers);

const server = http.createServer(app);
const WebSocketServer = new ws.Server({ server });

WebSocketServer.on('connection', (socket) => {
    console.log("Client connected");
    realtime.register(socket);
    socket.on('message', async (message) => {
        try {
          const d = JSON.parse(message);
          // join/leave phòng (vd. bình luận của 1 video), xem utils/realtime.js
          if (realtime.handleMessage(socket, d)) return;
          console.log('Received:', message.toString());
          if (d.type === 'view') {
            const updated = await videoService.incrementViewCount(d.id);
            // Chỉ gửi cho người đang xem video này, không phải mọi client
            if (updated) realtime.broadcastVideoStats(updated);
          }
        } catch (err) {
          console.error("WebSocket message parse error:", err);
        }
    });
    socket.on('error', (error) => {
        console.error('WebSocket error:', error);
    });
    socket.on('close', () => {
        console.log('Client disconnected');
    });
});
// Logs tracking
const logFile = path.join(__dirname, 'data', 'log.json');
const LOG_MAX = 5000;
function saveLog(data) {
  let logs = [];
  if (fs.existsSync(logFile)) {
    try {
      logs = JSON.parse(fs.readFileSync(logFile, 'utf8') || '[]');
    } catch (err) {
      console.error("Error reading log file:", err);
    }
  }
  logs.push(data);
  // Chỉ giữ LOG_MAX dòng mới nhất, không thì file (và RAM mỗi lần đọc nó) phình mãi
  if (logs.length > LOG_MAX) logs = logs.slice(-LOG_MAX);
  fs.writeFileSync(logFile, JSON.stringify(logs, null, 2), 'utf8');
}

app.post('/api/track', (req, res) => {
  const ip = req.ip;
  const userAgent = req.headers['user-agent'];
  const referrer = req.headers['referer'] || 'Direct';
  const timestamp = new Date().toISOString();

  saveLog({ ip, userAgent, referrer, timestamp });
  res.json({ message: 'Logged' });
});

app.get('/api/log', (req, res) => {
  if (!fs.existsSync(logFile)) return res.json([]);
  try {
    const logs = JSON.parse(fs.readFileSync(logFile, 'utf8') || '[]');
    res.json(logs);
  } catch (err) {
    res.status(500).json({ error: 'Failed to read logs' });
  }
});

// MongoDB: tạo index (thay cho PRIMARY/UNIQUE KEY của MySQL) ngay khi khởi động.
// Không kết nối được thì vẫn báo lỗi rõ ràng thay vì để từng request bị treo rồi lỗi.
const { client: mongoClient, ensureIndexes, MONGO_URI } = require('./models/connectDB');

mongoClient.connect()
  .then(() => ensureIndexes())
  // Nạp danh sách tài khoản đang bị khoá cho verifyToken (utils/banList.js)
  .then(() => require('./utils/banList').load())
  .then(() => console.log(`MongoDB đã kết nối: ${MONGO_URI.replace(/\/\/[^@]*@/, '//***@')}`))
  .catch((err) => console.error('Không kết nối được MongoDB (kiểm tra MONGO_URI trong server/.env):', err.message));

server.listen(PORT, "0.0.0.0", () => {
  console.log(`WebSocket Server chạy ở http://localhost:${PORT}`);
});
