package com.yt.backend.config;

import com.yt.backend.auth.BanList;
import com.yt.backend.auth.JwtService;
import com.yt.backend.security.AccessTokenReader;
import com.yt.backend.websocket.AdminRealtime;
import com.yt.backend.websocket.AuthHandshakeInterceptor;
import com.yt.backend.websocket.AuthSocketHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.socket.server.support.DefaultHandshakeHandler;
import org.springframework.web.socket.server.support.OriginHandshakeInterceptor;
import org.springframework.web.socket.server.support.WebSocketHandlerMapping;
import org.springframework.web.socket.server.support.WebSocketHttpRequestHandler;

import java.util.List;
import java.util.Map;

/** WebSocket endpoint /ws/admin hosted by admin-service. */
@Configuration
public class AdminWebSocketConfig {

    @Bean
    public WebSocketHandlerMapping adminSocketMapping(
            AdminRealtime adminRealtime,
            JwtService jwt,
            BanList banList,
            AccessTokenReader tokens,
            @Value("${app.cors.allowed-origins:}") String extraOrigins,
            @Value("${app.client-url:http://localhost:3000}") String clientUrl,
            @Value("${app.server-url:http://localhost:3001}") String serverUrl) {
        List<String> origins = CorsConfig.resolveOrigins(extraOrigins, clientUrl, serverUrl);
        WebSocketHttpRequestHandler adminHandler = new WebSocketHttpRequestHandler(
                new AuthSocketHandler(adminRealtime), new DefaultHandshakeHandler());
        adminHandler.setHandshakeInterceptors(List.of(
                new OriginHandshakeInterceptor(origins),
                new AuthHandshakeInterceptor(jwt, banList, tokens, true)));

        WebSocketHandlerMapping mapping = new WebSocketHandlerMapping();
        mapping.setUrlMap(Map.of("/ws/admin", adminHandler));
        mapping.setWebSocketUpgradeMatch(true);
        mapping.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return mapping;
    }
}
