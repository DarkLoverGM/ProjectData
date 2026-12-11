package com.yt.backend.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LiveServiceTest {

    @Test
    void superChatColorScalesWithAmount() {
        assertEquals("#2563eb", LiveService.superChatColor(20_000));
        assertEquals("#10b981", LiveService.superChatColor(50_000));
        assertEquals("#d97706", LiveService.superChatColor(100_000));
        assertEquals("#ea580c", LiveService.superChatColor(250_000));
        assertEquals("#e11d48", LiveService.superChatColor(500_000));
    }

    @Test
    void cleansAndDeduplicatesTags() {
        List<String> result = LiveService.cleanTags(List.of("#gaming", " Gaming ", "java", "#java", "", "  "));
        assertEquals(List.of("gaming", "Gaming", "java"), result);
    }

    @Test
    void normalizesStreamModes() {
        assertEquals("WEBRTC", LiveService.normalizeMode(null, null));
        assertEquals("HLS", LiveService.normalizeMode(null, "https://example.com/stream.m3u8"));
        assertEquals("DEMO", LiveService.normalizeMode("demo", null));
    }
}
