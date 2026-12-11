package com.yt.backend.dto.live;

import java.util.List;

public record LiveDetailResponse(
        LiveStreamDto stream,
        List<LiveChatDto> messages,
        LiveChatDto pinnedMessage,
        boolean isHost,
        String streamKey
) {}
