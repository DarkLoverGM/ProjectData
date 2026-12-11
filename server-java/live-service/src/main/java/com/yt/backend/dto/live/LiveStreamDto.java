package com.yt.backend.dto.live;

import com.yt.backend.entity.LiveStream;

import java.util.Date;
import java.util.List;

public record LiveStreamDto(
        String id,
        String hostId,
        String hostName,
        String hostAvatar,
        String title,
        String description,
        String category,
        List<String> tags,
        String thumbnail,
        String status,
        String streamMode,
        String streamUrl,
        long viewerCount,
        long peakViewers,
        long likeCount,
        boolean chatEnabled,
        boolean broadcasterOnline,
        Date startedAt,
        Date endedAt,
        Date createdAt
) {
    public static LiveStreamDto from(LiveStream s, long liveViewers, boolean broadcasterOnline) {
        long effectiveViewers = "LIVE".equals(s.getStatus())
                ? Math.max(liveViewers, s.getViewerCount())
                : s.getViewerCount();
        return new LiveStreamDto(
                s.getId(),
                s.getHostId(),
                s.getHostName(),
                s.getHostAvatar(),
                s.getTitle(),
                s.getDescription(),
                s.getCategory() == null ? "Trò chuyện" : s.getCategory(),
                s.getTags() == null ? List.of() : s.getTags(),
                s.getThumbnail(),
                s.getStatus(),
                s.getStreamMode() == null ? "WEBRTC" : s.getStreamMode(),
                s.getStreamUrl(),
                effectiveViewers,
                Math.max(s.getPeakViewers(), effectiveViewers),
                s.getLikeCount(),
                s.isChatEnabled(),
                broadcasterOnline,
                s.getStartedAt(),
                s.getEndedAt(),
                s.getCreatedAt()
        );
    }
}
