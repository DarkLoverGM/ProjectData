package com.yt.backend.websocket;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yt.backend.entity.LiveStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * WebSocket handler for /ws/live:
 * - join / leave rooms as broadcaster or viewer
 * - WebRTC signaling relay (webrtc:offer, webrtc:answer, webrtc:ice)
 * - live floating emoji reactions (reaction)
 * - heartbeat ping/pong
 */
@Component
public class LiveSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(LiveSocketHandler.class);
    private static final Set<String> ALLOWED_EMOJIS = Set.of("❤️", "🔥", "👏", "😂", "🎉", "💎", "🚀");

    private final LiveRoomManager roomManager;
    private final MongoTemplate mongo;
    private final ObjectMapper mapper;

    public LiveSocketHandler(LiveRoomManager roomManager, MongoTemplate mongo, ObjectMapper mapper) {
        this.roomManager = roomManager;
        this.mongo = mongo;
        this.mapper = mapper;
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        try {
            JsonNode msg = mapper.readTree(message.getPayload());
            String type = msg.path("type").asText("");
            switch (type) {
                case "ping" -> roomManager.sendDirect(session, Map.of("type", "pong"));
                case "join" -> {
                    String streamId = msg.path("streamId").asText("");
                    String role = msg.path("role").asText("viewer");
                    String peerId = msg.path("peerId").asText("");
                    int viewers = roomManager.join(session, streamId, role, peerId);
                    updateViewerMetrics(streamId, viewers);
                }
                case "leave" -> {
                    String streamId = roomManager.leave(session);
                    if (streamId != null) updateViewerMetrics(streamId, roomManager.getViewerCount(streamId));
                }
                case "reaction" -> {
                    String streamId = roomManager.streamOf(session);
                    if (streamId == null) return;
                    String emoji = msg.path("emoji").asText("❤️");
                    if (!ALLOWED_EMOJIS.contains(emoji)) emoji = "❤️";
                    Map<String, Object> ev = new LinkedHashMap<>();
                    ev.put("type", "live:reaction");
                    ev.put("streamId", streamId);
                    ev.put("emoji", emoji);
                    ev.put("sender", msg.path("sender").asText("Khán giả"));
                    roomManager.broadcast(streamId, ev);
                }
                case "webrtc:offer" -> {
                    String streamId = roomManager.streamOf(session);
                    String targetId = msg.path("targetId").asText("");
                    if (streamId == null || targetId.isBlank()) return;
                    Map<String, Object> relay = new LinkedHashMap<>();
                    relay.put("type", "webrtc:offer");
                    relay.put("streamId", streamId);
                    relay.put("sdp", msg.get("sdp"));
                    roomManager.relayToViewer(streamId, targetId, relay);
                }
                case "webrtc:answer" -> {
                    String streamId = roomManager.streamOf(session);
                    String viewerId = roomManager.peerIdOf(session);
                    if (streamId == null || viewerId == null) return;
                    Map<String, Object> relay = new LinkedHashMap<>();
                    relay.put("type", "webrtc:answer");
                    relay.put("streamId", streamId);
                    relay.put("viewerId", viewerId);
                    relay.put("sdp", msg.get("sdp"));
                    roomManager.relayToBroadcaster(streamId, relay);
                }
                case "webrtc:ice" -> {
                    String streamId = roomManager.streamOf(session);
                    if (streamId == null) return;
                    String role = roomManager.roleOf(session);
                    Map<String, Object> relay = new LinkedHashMap<>();
                    relay.put("type", "webrtc:ice");
                    relay.put("streamId", streamId);
                    relay.put("candidate", msg.get("candidate"));
                    if ("broadcaster".equals(role)) {
                        String targetId = msg.path("targetId").asText("");
                        if (!targetId.isBlank()) roomManager.relayToViewer(streamId, targetId, relay);
                    } else {
                        relay.put("viewerId", roomManager.peerIdOf(session));
                        roomManager.relayToBroadcaster(streamId, relay);
                    }
                }
                default -> { /* ignore unknown frame */ }
            }
        } catch (Exception e) {
            log.debug("Live WS message error: {}", e.getMessage());
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String streamId = roomManager.leave(session);
        if (streamId != null) {
            updateViewerMetrics(streamId, roomManager.getViewerCount(streamId));
        }
    }

    private void updateViewerMetrics(String streamId, int currentViewers) {
        if (streamId == null || streamId.isBlank()) return;
        try {
            mongo.updateFirst(
                    Query.query(Criteria.where("id").is(streamId).and("status").is("LIVE")),
                    new Update().set("viewer_count", currentViewers).max("peak_viewers", currentViewers),
                    LiveStream.class);
        } catch (Exception e) {
            log.debug("Update live viewer metrics error: {}", e.getMessage());
        }
    }
}
