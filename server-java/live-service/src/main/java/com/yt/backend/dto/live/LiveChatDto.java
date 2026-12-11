package com.yt.backend.dto.live;

import com.yt.backend.entity.LiveChatMessage;

import java.util.Date;

public record LiveChatDto(
        String id,
        String streamId,
        String userId,
        String username,
        String avatar,
        String role,
        String content,
        String type,
        long amount,
        String color,
        boolean pinned,
        Date createdAt
) {
    public static LiveChatDto from(LiveChatMessage m) {
        return new LiveChatDto(
                m.getId(),
                m.getStreamId(),
                m.getUserId(),
                m.getUsername(),
                m.getAvatar(),
                m.getRole(),
                m.getContent(),
                m.getType() == null ? "CHAT" : m.getType(),
                m.getAmount(),
                m.getColor(),
                m.isPinned(),
                m.getCreatedAt()
        );
    }
}
