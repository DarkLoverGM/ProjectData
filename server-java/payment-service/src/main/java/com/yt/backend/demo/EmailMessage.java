package com.yt.backend.demo;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Lab 04 - Message JSON (Record DTO) gửi qua Redis Stream stream:demo:email. */
public record EmailMessage(
        @NotBlank(message = "Email người nhận không được để trống")
        @Email(message = "Email người nhận không đúng định dạng")
        String to,

        @NotBlank(message = "Tiêu đề không được để trống")
        @Size(max = 200, message = "Tiêu đề tối đa 200 ký tự")
        String subject,

        @NotBlank(message = "Nội dung không được để trống")
        @Size(max = 1000, message = "Nội dung tối đa 1000 ký tự")
        String content,

        String orderId
) {}
