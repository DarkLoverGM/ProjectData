// loggerRoutes.js
const express = require('express');
const fs = require('fs');
const path = require('path');

const router = express.Router();
const logFile = path.join(__dirname, 'data', 'log.json');

function saveLog(data) {
  let logs = [];
  if (fs.existsSync(logFile)) {
    logs = JSON.parse(fs.readFileSync(logFile));
  }
  logs.push(data);
  fs.writeFileSync(logFile, JSON.stringify(logs, null, 2));
}
// API ghi log
router.post('/api/track', (req, res) => {
  const ip = req.headers['x-forwarded-for'] || req.socket.remoteAddress;
  const userAgent = req.headers['user-agent'];
  const referrer = req.headers['referer'] || 'Direct';
  const timestamp = new Date().toISOString();

  saveLog({ ip, userAgent, referrer, timestamp });
  res.json({ message: 'Logged' });
});

// API xem log
router.get('/api/log', (req, res) => {
  if (!fs.existsSync(logFile)) return res.json([]);
  const logs = JSON.parse(fs.readFileSync(logFile));
  res.json(logs);
});

module.exports = router;
