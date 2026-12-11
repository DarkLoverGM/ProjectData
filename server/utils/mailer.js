const nodemailer = require('nodemailer');
const path = require('path');

require('dotenv').config({ path: path.join(__dirname, '../.env') });

// ---------- Helper: send OTP email ----------
const APP_NAME = 'MyWeb.com';

const transporter = nodemailer.createTransport({
    service: 'gmail',
    auth: {
        user: process.env.MAIL_SENDER_EMAIL,
        pass: process.env.MAIL_SENDER_PASSWORD,
    },
});

// Noi dung theo muc dich: dat lai mat khau / xac minh email khi dang ky
const PURPOSES = {
    reset: {
        title: 'Xác minh đặt lại mật khẩu',
        intro: 'Chúng tôi nhận được yêu cầu đặt lại mật khẩu cho tài khoản của bạn. Hãy dùng mã dưới đây để tiếp tục.',
        resendIntro: 'Bạn vừa yêu cầu <b>gửi lại</b> mã xác minh để đặt lại mật khẩu. Mã cũ sẽ không còn hiệu lực.',
        ignore: 'Nếu bạn không yêu cầu đặt lại mật khẩu, hãy bỏ qua email này — mật khẩu của bạn vẫn an toàn.',
    },
    register: {
        title: 'Xác minh email đăng ký',
        intro: 'Bạn đang đăng ký tài khoản bằng email này. Hãy nhập mã dưới đây vào form đăng ký để xác minh email.',
        resendIntro: 'Bạn vừa yêu cầu <b>gửi lại</b> mã xác minh email đăng ký. Mã cũ sẽ không còn hiệu lực.',
        ignore: 'Nếu bạn không đăng ký tài khoản, hãy bỏ qua email này — sẽ không có tài khoản nào được tạo.',
    },
};

function buildOTPEmail(otp, { resend = false, purpose = 'reset', expiresMinutes = 5 } = {}) {
    const content = PURPOSES[purpose] || PURPOSES.reset;
    const digits = String(otp).split('');
    const time = new Date().toLocaleString('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh' });
    const intro = resend ? content.resendIntro : content.intro;

    const digitCells = digits.map(d => `
        <td style="padding:0 4px;">
            <div style="width:44px;height:54px;line-height:54px;text-align:center;font-size:26px;font-weight:700;
                        font-family:'Courier New',monospace;color:#111827;background:#f3f4f6;
                        border:1px solid #e5e7eb;border-radius:8px;">${d}</div>
        </td>`).join('');

    const html = `
<!doctype html>
<html lang="vi">
<body style="margin:0;padding:0;background:#f4f5f7;font-family:Segoe UI,Roboto,Helvetica,Arial,sans-serif;">
  <span style="display:none;max-height:0;overflow:hidden;">Mã OTP của bạn là ${otp} — hết hạn sau ${expiresMinutes} phút.</span>
  <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background:#f4f5f7;padding:32px 12px;">
    <tr><td align="center">
      <table role="presentation" width="100%" cellpadding="0" cellspacing="0"
             style="max-width:520px;background:#ffffff;border-radius:12px;overflow:hidden;box-shadow:0 2px 8px rgba(0,0,0,.06);">
        <tr>
          <td style="background:#e11d48;padding:22px 28px;color:#ffffff;font-size:20px;font-weight:700;">
            ${APP_NAME}
          </td>
        </tr>
        <tr>
          <td style="padding:28px;color:#374151;font-size:15px;line-height:1.6;">
            <h2 style="margin:0 0 12px;font-size:20px;color:#111827;">${content.title}</h2>
            <p style="margin:0 0 20px;">${intro}</p>

            <table role="presentation" cellpadding="0" cellspacing="0" align="center" style="margin:0 auto 20px;">
              <tr>${digitCells}</tr>
            </table>

            <p style="margin:0 0 20px;text-align:center;font-size:14px;color:#6b7280;">
              Mã có hiệu lực trong <b style="color:#e11d48;">${expiresMinutes} phút</b>
            </p>

            <div style="background:#fff7ed;border-left:4px solid #f97316;padding:12px 16px;border-radius:6px;font-size:13px;color:#7c2d12;">
              <b>Lưu ý bảo mật:</b> Không chia sẻ mã này với bất kỳ ai, kể cả người tự xưng là nhân viên ${APP_NAME}.
              ${content.ignore}
            </div>
          </td>
        </tr>
        <tr>
          <td style="padding:16px 28px;background:#f9fafb;color:#9ca3af;font-size:12px;line-height:1.5;border-top:1px solid #f0f0f0;">
            Yêu cầu lúc ${time}.<br>
            Đây là email tự động, vui lòng không trả lời.<br>
            © ${new Date().getFullYear()} ${APP_NAME}
          </td>
        </tr>
      </table>
    </td></tr>
  </table>
</body>
</html>`;

    const text = [
        `${APP_NAME} - ${content.title}`,
        '',
        `Mã OTP của bạn: ${otp}`,
        `Mã có hiệu lực trong ${expiresMinutes} phút.`,
        '',
        'Không chia sẻ mã này với bất kỳ ai. Nếu bạn không yêu cầu, hãy bỏ qua email này.',
        `Yêu cầu lúc ${time}.`,
    ].join('\n');

    return { html, text };
}

/**
 * @param options { resend?: boolean, purpose?: 'reset' | 'register', expiresMinutes?: number }
 */
async function sendOTPEmail(email, otp, subject = 'Mã OTP đặt lại mật khẩu', options = {}) {
    const { html, text } = buildOTPEmail(otp, options);

    await transporter.sendMail({
        from: `"${APP_NAME}" <${process.env.MAIL_SENDER_EMAIL}>`,
        to: email,
        subject: `[${APP_NAME}] ${subject}`,
        html,
        text,
    });
}

module.exports = { sendOTPEmail };
