package com.yt.backend.config;

import com.yt.backend.websocket.LiveSocketHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.socket.server.support.DefaultHandshakeHandler;
import org.springframework.web.socket.server.support.WebSocketHandlerMapping;
import org.springframework.web.socket.server.support.WebSocketHttpRequestHandler;

import java.util.Map;

/** Registers /ws/live WebSocket endpoint on live-service. */
@Configuration
public class LiveWebSocketConfig {

    @Bean
    public WebSocketHandlerMapping liveSocketMapping(LiveSocketHandler handler) {
        WebSocketHandlerMapping mapping = new WebSocketHandlerMapping();
        mapping.setUrlMap(Map.of(
                "/ws/live", new WebSocketHttpRequestHandler(handler, new DefaultHandshakeHandler())
        ));
        mapping.setWebSocketUpgradeMatch(true);
        mapping.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return mapping;
    }
}
