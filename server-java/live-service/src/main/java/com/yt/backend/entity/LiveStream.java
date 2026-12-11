package com.yt.backend.entity;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Live streaming session stored in MongoDB collection `live_streams`.
 * Supports WebRTC browser broadcasting (camera/screen share) and HLS/MP4/WebM stream URLs.
 */
@Getter
@Setter
@NoArgsConstructor
@Document("live_streams")
public class LiveStream extends BaseDocument {

    @Field("id")
    private String id;

    @Field("host_id")
    private String hostId;

    @Field("host_name")
    private String hostName;

    @Field("host_avatar")
    private String hostAvatar;

    private String title;
    private String description;
    private String category;
    private List<String> tags = new ArrayList<>();
    private String thumbnail;

    /** LIVE | ENDED | SCHEDULED */
    private String status;

    /** WEBRTC | HLS | DEMO */
    @Field("stream_mode")
    private String streamMode;

    @Field("stream_url")
    private String streamUrl;

    @Field("stream_key")
    private String streamKey;

    @Field("viewer_count")
    private long viewerCount;

    @Field("peak_viewers")
    private long peakViewers;

    @Field("like_count")
    private long likeCount;

    @Field("chat_enabled")
    private boolean chatEnabled = true;

    @Field("started_at")
    private Date startedAt;

    @Field("ended_at")
    private Date endedAt;

    @Field("created_at")
    private Date createdAt;
}
