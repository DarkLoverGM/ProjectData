// Dev server của CRA tự nạp file này. Chuyển tiếp media, API và WebSocket sang API Gateway (mặc định :3001).
// Không proxy bare "/ws" để tránh xung đột với Hot Reload WebSocket của webpack-dev-server.
const { createProxyMiddleware } = require("http-proxy-middleware");

const target = process.env.REACT_APP_API_URL || "http://localhost:3001";

module.exports = function (app) {
  app.use(
    ["/video", "/hls", "/thumb", "/avatar", "/banner", "/api", "/ws/live", "/ws/user", "/ws/video", "/ws/admin"],
    createProxyMiddleware({
      target,
      changeOrigin: true,
      ws: true,
    })
  );
};
