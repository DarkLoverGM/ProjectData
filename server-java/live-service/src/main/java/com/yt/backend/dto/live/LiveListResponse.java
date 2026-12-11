package com.yt.backend.dto.live;

import java.util.List;

public record LiveListResponse(
        List<LiveStreamDto> live,
        List<LiveStreamDto> recent,
        long activeCount,
        long totalViewers
) {}
