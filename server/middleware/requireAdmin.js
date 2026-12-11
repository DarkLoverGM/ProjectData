// Dùng sau verifyToken: chỉ cho role 'admin' đi tiếp
function requireAdmin(req, res, next) {
  if (req.user?.role !== 'admin') {
    return res.status(403).json({ code: 'FORBIDDEN', error: 'Chỉ admin mới được truy cập' });
  }
  next();
}

module.exports = { requireAdmin };
