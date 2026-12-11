package com.yt.backend.dto.live;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LiveChatRequest(
        @NotBlank(message = "Nội dung chat không được để trống")
        @Size(max = 300, message = "Tin nhắn tối đa 300 ký tự")
        String content,
        String type,
        Long amount
) {}
