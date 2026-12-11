const express = require('express');
const router = express.Router();
const UserServices = require('../../services/UserServices');
const userService = new UserServices();
const { resetCaptchaLimits } = require('../../middleware/rateLimit');

/* ================= CAPTCHA ================= */
router.get('/create-captcha', (req, res) => {
    try {
        const captchaToken = userService.createCaptcha();
        const svg = userService.createCaptchaSVG(captchaToken);

        res.json({
            success: true,
            message: 'Tạo captcha thành công',
            token: captchaToken,
            data: { svg }
        });
    } catch (error) {
        console.error('Create captcha error:', error);
        res.status(500).json({
            success: false,
            message: 'Lỗi server'
        });
    }
});

router.post('/verify-captcha', (req, res) => {
    const { captchaToken, userInput } = req.body;
    try {
        const isValid = userService.verifyCaptcha(captchaToken, userInput);
        if (!isValid) {
            return res.status(400).json({
                success: false,
                message: 'Captcha không hợp lệ'
            });
        }

        res.json({
            success: true,
            message: 'Captcha hợp lệ'
        });
    } catch (error) {
        res.status(500).json({
            success: false,
            message: error.message || 'Lỗi server'
        });
    }
});

/* ================= CAPTCHA KHI VƯỢT RATE LIMIT ================= */
// Frontend (src/utils/captchaGate.js) gọi khi nhận 429 CAPTCHA_REQUIRED; đúng thì được tính lượt lại từ đầu
router.post('/captcha/solve', async (req, res) => {
    const { captchaToken, userInput } = req.body;
    if (!userService.verifyCaptcha(captchaToken, userInput)) {
        return res.status(400).json({ code: 'CAPTCHA_INVALID', error: 'Captcha không đúng, vui lòng thử lại' });
    }
    await resetCaptchaLimits(req);
    res.json({ success: true });
});

module.exports = router;
