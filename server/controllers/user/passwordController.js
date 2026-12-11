const express = require('express');
const router = express.Router();
const UserServices = require('../../services/UserServices');
const { sendOTPEmail } = require('../../utils/mailer');
const { passwordEmailLimiter, otpSendEmailLimiter, otpVerifyEmailLimiter } = require('../../middleware/rateLimit');
const userService = new UserServices();

/* ================= CHANGE PASSWORD ================= */
router.post('/change-password', passwordEmailLimiter, async (req, res) => {
    const { email, oldPassword, newPassword } = req.body;
    try {
        const user = await userService.findUserByEmail(email);
        if (!user) {
            return res.status(404).json({
                success: false,
                message: 'Người dùng không tồn tại'
            });
        }

        const result = await userService.changePassword(user.id, oldPassword, newPassword);
        if (!result.success) {
            return res.status(403).json({
                success: false,
                message: result.message
            });
        }

        res.json({
            success: true,
            message: 'Đổi mật khẩu thành công'
        });
    } catch (error) {
        console.error('Change password error:', error);
        res.status(500).json({
            success: false,
            message: 'Lỗi server'
        });
    }
});

/* ================= FIND USER & SEND OTP ================= */
router.post('/find-user', async (req, res) => {
    const { email } = req.body;
    try {
        const result = await userService.createOTPResetPass(email);
        if (!result.success) {
            return res.status(404).json({
                success: false,
                message: result.message
            });
        }

        await sendOTPEmail(email, result.otp);

        res.json({
            success: true,
            message: 'OTP is sending to email'
        });
    } catch (err) {
        console.error('Error finding user / sending OTP:', err);
        res.status(500).json({
            success: false,
            message: 'Lỗi server'
        });
    }
});

/* ================= FORGOT PASSWORD - REQUEST OTP ================= */
router.post('/forgot-password/request', otpSendEmailLimiter, async (req, res) => {
    const { email } = req.body;

    try {
        const result = await userService.createOTP(email);
        if (!result.success) {
            return res.status(200).json({ message: 'Not Find Account in my Host' });
        }

        await sendOTPEmail(email, result.otp);

        res.json({ message: 'OTP is sending to email' });
    } catch (err) {
        console.error('Error creating OTP:', err);
        res.status(500).json({ message: 'Lỗi khi tạo OTP' });
    }
});

/* ================= FORGOT PASSWORD - VERIFY OTP ================= */
router.post('/forgot-password/verify', otpVerifyEmailLimiter, async (req, res) => {
    const { email, otp } = req.body;

    try {
        const result = await userService.verifyOTP(email, otp);

        if (!result.success) {
            return res.status(400).json({ message: result.message });
        }

        res.json({ message: result.message });
    } catch (err) {
        console.error('Error verifying OTP:', err);
        res.status(500).json({ message: 'Lỗi khi xác minh OTP' });
    }
});

/* ================= FORGOT PASSWORD - RESEND OTP ================= */
router.post('/forgot-password/resend-otp', otpSendEmailLimiter, async (req, res) => {
    const { email } = req.body;

    try {
        const result = await userService.createOTP(email);
        if (!result.success) {
            return res.status(200).json({ message: 'Not Find Account in my Host' });
        }

        await sendOTPEmail(email, result.otp, 'Mã OTP đặt lại mật khẩu (Gửi lại)', { resend: true });

        res.json({ message: 'OTP is sending to email' });
    } catch (err) {
        console.error('Error resending OTP:', err);
        res.status(500).json({ message: 'Lỗi khi gửi lại OTP' });
    }
});

/* ================= FORGOT PASSWORD - RESET PASSWORD ================= */
router.post('/forgot-password/reset', async (req, res) => {
    const { email, newPassword } = req.body;

    try {
        const otpCheck = await userService.checkOTPVerified(email);
        if (!otpCheck.verified) {
            const status = otpCheck.message === 'OTP chưa được xác minh.' ? 403 : 400;
            return res.status(status).json({ message: otpCheck.message });
        }

        const result = await userService.resetPassword(otpCheck.userId, newPassword);
        res.json({ message: result.message });
    } catch (err) {
        console.error('Error resetting password:', err);
        res.status(500).json({ message: 'Lỗi khi đặt lại mật khẩu' });
    }
});

module.exports = router;
