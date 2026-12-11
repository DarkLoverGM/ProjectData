package com.yt.backend.service;

import com.yt.backend.common.MongoUtils;
import com.yt.backend.entity.LiveChatMessage;
import com.yt.backend.entity.LiveStream;
import com.yt.backend.internal.InternalEventClient;
import com.yt.backend.repository.LiveChatMessageRepository;
import com.yt.backend.repository.LiveStreamRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.Date;
import java.util.List;

/** Seeds 2 showcase LIVE streams in isolated `live_db` when live_streams collection is empty. */
@Component
public class LiveSeedService {

    private static final Logger log = LoggerFactory.getLogger(LiveSeedService.class);

    private final LiveStreamRepository streams;
    private final LiveChatMessageRepository chats;
    private final InternalEventClient internal;
    private final boolean enabled;

    public LiveSeedService(LiveStreamRepository streams, LiveChatMessageRepository chats,
                           InternalEventClient internal, @Value("${app.seed.enabled:true}") boolean enabled) {
        this.streams = streams;
        this.chats = chats;
        this.internal = internal;
        this.enabled = enabled;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void seedDemoLiveStreams() {
        if (!enabled) return;
        try {
            if (streams.count() > 0) return;

            InternalEventClient.UserSummary host1 = internal.fetchUserByEmail("admin@test.local");
            InternalEventClient.UserSummary host2 = internal.fetchUserByEmail("user2@test.local");

            Date now = new Date();
            LiveStream s1 = new LiveStream();
            s1.setId("live-showcase-main");
            s1.setHostId(host1 != null ? host1.id() : "seed-host-1");
            s1.setHostName(host1 != null && !host1.username().isBlank() ? host1.username() : "Dark Lover GM");
            s1.setHostAvatar(host1 != null && !host1.avatar().isBlank() ? host1.avatar() : "/avatar.png");
            s1.setTitle("🔴 LIVE 24/7: Chill Gaming & Dev Talk — Microservices Java 21 + React");
            s1.setDescription("Trò chuyện trực tiếp về kiến trúc Microservices, Docker 200MB RAM tuning và giao diện mới với Motion + TanStack Query + Zustand!");
            s1.setCategory("Công nghệ");
            s1.setTags(List.of("microservices", "java21", "live", "devtalk"));
            s1.setThumbnail("/banner14banner14.jpg");
            s1.setStatus("LIVE");
            s1.setStreamMode("DEMO");
            s1.setStreamUrl("/video/VideoTrailer.mp4");
            s1.setStreamKey("live_showcase_demo_key_1");
            s1.setViewerCount(128);
            s1.setPeakViewers(164);
            s1.setLikeCount(542);
            s1.setChatEnabled(true);
            s1.setStartedAt(new Date(now.getTime() - 42 * 60_000L));
            s1.setCreatedAt(new Date(now.getTime() - 42 * 60_000L));

            LiveStream s2 = new LiveStream();
            s2.setId("live-showcase-music");
            s2.setHostId(host2 != null ? host2.id() : "seed-host-2");
            s2.setHostName(host2 != null && !host2.username().isBlank() ? host2.username() : "Anime Vibes Radio");
            s2.setHostAvatar(host2 != null && !host2.avatar().isBlank() ? host2.avatar() : "/default-avatar.png");
            s2.setTitle("🎵 Summer Pockets OST & Lofi Beats — Học bài / Coding xuyên đêm");
            s2.setDescription("Nhạc thư giãn chất lượng cao cùng cộng đồng. Gửi Super Chat để yêu cầu bài hát nhé!");
            s2.setCategory("Âm nhạc");
            s2.setTags(List.of("lofi", "music", "chill", "coding"));
            s2.setThumbnail("/SummerPockets.jpg");
            s2.setStatus("LIVE");
            s2.setStreamMode("DEMO");
            s2.setStreamUrl("/video/VideoTrailer.mp4");
            s2.setStreamKey("live_showcase_demo_key_2");
            s2.setViewerCount(86);
            s2.setPeakViewers(112);
            s2.setLikeCount(319);
            s2.setChatEnabled(true);
            s2.setStartedAt(new Date(now.getTime() - 95 * 60_000L));
            s2.setCreatedAt(new Date(now.getTime() - 95 * 60_000L));

            streams.insert(List.of(s1, s2));

            LiveChatMessage m1 = new LiveChatMessage();
            m1.setId(MongoUtils.uuid());
            m1.setStreamId(s1.getId());
            m1.setUserId(s1.getHostId());
            m1.setUsername(s1.getHostName());
            m1.setAvatar(s1.getHostAvatar());
            m1.setRole("host");
            m1.setType("CHAT");
            m1.setPinned(true);
            m1.setContent("Chào mừng anh em đến với luồng LIVE mới! Thử thả tim ❤️ hoặc gửi Super Chat bên dưới nhé!");
            m1.setCreatedAt(new Date(now.getTime() - 10 * 60_000L));

            LiveChatMessage m2 = new LiveChatMessage();
            m2.setId(MongoUtils.uuid());
            m2.setStreamId(s1.getId());
            m2.setUserId("viewer-demo");
            m2.setUsername("Minh Dev");
            m2.setAvatar("/default-avatar.png");
            m2.setRole("viewer");
            m2.setType("SUPER_CHAT");
            m2.setAmount(100_000);
            m2.setColor(LiveService.superChatColor(100_000));
            m2.setContent("Giao diện mới mượt quá, Docker 200MB mỗi cụm đỉnh thực sự! 🔥");
            m2.setCreatedAt(new Date(now.getTime() - 3 * 60_000L));

            chats.insert(List.of(m1, m2));
            log.info("Da nap 2 luong LIVE mau vao collection live_streams");
        } catch (Exception e) {
            log.warn("Khong the nap du lieu LIVE mau: {}", e.getMessage());
        }
    }
}
