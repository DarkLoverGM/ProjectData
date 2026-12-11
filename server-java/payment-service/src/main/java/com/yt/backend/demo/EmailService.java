package com.yt.backend.demo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * Lab 04 - Mô phỏng gửi Email xác nhận (Thread.sleep 5 giây, không gửi Email thật).
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    /** Gửi đồng bộ: chạy trên chính Request Thread. */
    public void sendEmail(String to, String subject) throws InterruptedException {
        log.info("Bắt đầu gửi Email tới {} | Tiêu đề: {}", to, subject);
        log.info("Email Thread: {}", Thread.currentThread().getName());
        Thread.sleep(5000);
        log.info("Gửi Email thành công tới {}", to);
    }

    /** Gửi bất đồng bộ: @Async chạy trên Thread riêng (task-N), Request trả về ngay. */
    @Async
    public void sendEmailAsync(String to, String subject) throws InterruptedException {
        sendEmail(to, subject);
    }
}
