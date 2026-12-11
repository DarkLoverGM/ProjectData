package com.yt.backend.entity;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.util.Date;

/**
 * Real-time chat message / Super Chat inside a LiveStream room (`live_chat_messages`).
 */
@Getter
@Setter
@NoArgsConstructor
@Document("live_chat_messages")
public class LiveChatMessage extends BaseDocument {

    @Field("id")
    private String id;

    @Field("stream_id")
    private String streamId;

    @Field("user_id")
    private String userId;

    private String username;
    private String avatar;
    private String role;
    private String content;

    /** CHAT | SUPER_CHAT | SYSTEM */
    private String type;

    /** Optional Super Chat amount in VND */
    private long amount;

    /** Highlight color for Super Chat */
    private String color;

    private boolean pinned;

    @Field("created_at")
    private Date createdAt;
}
