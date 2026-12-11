package com.yt.backend.dto.live;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateLiveRequest(
        @NotBlank(message = "Tiêu đề buổi phát trực tiếp không được để trống")
        @Size(max = 150, message = "Tiêu đề tối đa 150 ký tự")
        String title,
        @Size(max = 2000, message = "Mô tả tối đa 2000 ký tự")
        String description,
        String category,
        List<String> tags,
        String streamMode,
        String streamUrl,
        String thumbnail,
        Boolean chatEnabled
) {}
