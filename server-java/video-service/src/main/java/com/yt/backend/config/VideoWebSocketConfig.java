package com.yt.backend.config;

import com.yt.backend.auth.BanList;
import com.yt.backend.auth.JwtService;
import com.yt.backend.security.AccessTokenReader;
import com.yt.backend.websocket.AuthHandshakeInterceptor;
import com.yt.backend.websocket.AuthSocketHandler;
import com.yt.backend.websocket.UserRealtime;
import com.yt.backend.websocket.ViewSocketHandler;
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

/** WebSocket endpoints hosted by video-service: "/" (video rooms) and "/ws/user" (Studio updates). */
@Configuration
public class VideoWebSocketConfig {

    @Bean
    public WebSocketHandlerMapping videoSocketMapping(
            ViewSocketHandler viewHandler,
            UserRealtime userRealtime,
            JwtService jwt,
            BanList banList,
            AccessTokenReader tokens,
            @Value("${app.cors.allowed-origins:}") String extraOrigins,
            @Value("${app.client-url:http://localhost:3000}") String clientUrl,
            @Value("${app.server-url:http://localhost:3001}") String serverUrl) {
        List<String> origins = CorsConfig.resolveOrigins(extraOrigins, clientUrl, serverUrl);
        WebSocketHttpRequestHandler userHandler = new WebSocketHttpRequestHandler(
                new AuthSocketHandler(userRealtime), new DefaultHandshakeHandler());
        userHandler.setHandshakeInterceptors(List.of(
                new OriginHandshakeInterceptor(origins),
                new AuthHandshakeInterceptor(jwt, banList, tokens, false)));

        WebSocketHandlerMapping mapping = new WebSocketHandlerMapping();
        mapping.setUrlMap(Map.of(
                "/", new WebSocketHttpRequestHandler(viewHandler, new DefaultHandshakeHandler()),
                "/ws/video", new WebSocketHttpRequestHandler(viewHandler, new DefaultHandshakeHandler()),
                "/ws/user", userHandler
        ));
        mapping.setWebSocketUpgradeMatch(true);
        mapping.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return mapping;
    }
}
