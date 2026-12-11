const express = require('express');
const router = express.Router();

const authRoutes = require('./user/authController');
const passwordRoutes = require('./user/passwordController');
const profileRoutes = require('./user/profileController');
const captchaRoutes = require('./user/captchaController');
const notificationRoutes = require('./user/notificationController');
const blockRoutes = require('./user/blockController');

router.use('/', authRoutes);
router.use('/', passwordRoutes);
router.use('/', profileRoutes);
router.use('/', captchaRoutes);
router.use('/', notificationRoutes);
router.use('/', blockRoutes);

module.exports = router;