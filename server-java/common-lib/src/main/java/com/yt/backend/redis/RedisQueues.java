package com.yt.backend.redis;

/**
 * Central registry of Redis Streams (persistent work queues), Dead-Letter Queues (DLQ),
 * and Pub/Sub broadcast channels shared across all microservices.
 */
public final class RedisQueues {

    private RedisQueues() {}

    // Persistent work queues (Redis Streams + Consumer Groups + ACK)
    public static final String STREAM_MEDIA_TRANSCODE = "stream:media:transcode";
    public static final String STREAM_MEDIA_DLQ = "stream:media:dlq";
    public static final String GROUP_MEDIA = "cg-media";

    public static final String STREAM_NOTIFICATIONS = "stream:notifications";
    public static final String STREAM_NOTIFICATIONS_DLQ = "stream:notifications:dlq";
    public static final String GROUP_NOTIFICATIONS = "cg-auth-notify";

    public static final String STREAM_SUPER_THANKS = "stream:payment:super_thanks";
    public static final String STREAM_SUPER_THANKS_DLQ = "stream:payment:super_thanks:dlq";
    public static final String GROUP_SUPER_THANKS = "cg-video-superthanks";

    // Real-time fanout broadcast channels (Redis Pub/Sub)
    /** Lab 04: demo gửi Email bất đồng bộ (Producer/Consumer trong payment-service). */
    public static final String STREAM_DEMO_EMAIL = "stream:demo:email";
    public static final String STREAM_DEMO_EMAIL_DLQ = "stream:demo:email:dlq";
    public static final String GROUP_DEMO_EMAIL = "cg-payment-email";
    /** Khóa chống xử lý trùng Message: processed:{group}:{eventId}. */
    public static final String PROCESSED_KEY_PREFIX = "processed:";
    public static final String CHANNEL_BAN_SYNC = "channel:ban-sync";
}
