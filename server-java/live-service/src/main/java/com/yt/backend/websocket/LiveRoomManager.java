package com.yt.backend.websocket;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages live rooms, real-time viewer presence, chat fan-out, live reactions,
 * and WebRTC signaling (1-to-many broadcaster <-> viewers).
 */
@Component
public class LiveRoomManager {

    private static final Logger log = LoggerFactory.getLogger(LiveRoomManager.class);
    private static final String ATTR_STREAM_ID = "liveStreamId";
    private static final String ATTR_ROLE = "liveRole";
    private static final String ATTR_PEER_ID = "livePeerId";

    public static final class LiveRoom {
        volatile WebSocketSession broadcaster;
        volatile String broadcasterPeerId;
        final Map<String, WebSocketSession> viewers = new ConcurrentHashMap<>();
        final Set<WebSocketSession> allSessions = ConcurrentHashMap.newKeySet();

        public int viewerCount() {
            return viewers.size();
        }

        public boolean hasBroadcaster() {
            return broadcaster != null && broadcaster.isOpen();
        }
    }

    private final ObjectMapper mapper;
    private final Map<String, LiveRoom> rooms = new ConcurrentHashMap<>();

    public LiveRoomManager(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public int getViewerCount(String streamId) {
        LiveRoom room = rooms.get(streamId);
        return room == null ? 0 : room.viewerCount();
    }

    public boolean isBroadcasterOnline(String streamId) {
        LiveRoom room = rooms.get(streamId);
        return room != null && room.hasBroadcaster();
    }

    public int join(WebSocketSession session, String streamId, String role, String peerId) {
        if (streamId == null || streamId.isBlank()) return 0;
        leave(session);

        String resolvedPeerId = (peerId != null && !peerId.isBlank()) ? peerId : session.getId();
        boolean isBroadcaster = "broadcaster".equalsIgnoreCase(role);

        session.getAttributes().put(ATTR_STREAM_ID, streamId);
        session.getAttributes().put(ATTR_ROLE, isBroadcaster ? "broadcaster" : "viewer");
        session.getAttributes().put(ATTR_PEER_ID, resolvedPeerId);

        LiveRoom room = rooms.computeIfAbsent(streamId, k -> new LiveRoom());
        room.allSessions.add(session);

        if (isBroadcaster) {
            room.broadcaster = session;
            room.broadcasterPeerId = resolvedPeerId;
            broadcast(streamId, Map.of("type", "broadcaster:ready", "streamId", streamId));
            // Trigger offers for already waiting viewers
            for (String viewerId : room.viewers.keySet()) {
                sendDirect(session, Map.of("type", "webrtc:watcher", "viewerId", viewerId, "streamId", streamId));
            }
        } else {
            room.viewers.put(resolvedPeerId, session);
            if (room.hasBroadcaster()) {
                sendDirect(room.broadcaster, Map.of(
                        "type", "webrtc:watcher",
                        "viewerId", resolvedPeerId,
                        "streamId", streamId));
            }
            sendDirect(session, Map.of(
                    "type", "live:joined",
                    "streamId", streamId,
                    "peerId", resolvedPeerId,
                    "viewerCount", room.viewerCount(),
                    "broadcasterOnline", room.hasBroadcaster()));
        }

        broadcastViewerCount(streamId, room.viewerCount());
        return room.viewerCount();
    }

    public String leave(WebSocketSession session) {
        String streamId = (String) session.getAttributes().remove(ATTR_STREAM_ID);
        String role = (String) session.getAttributes().remove(ATTR_ROLE);
        String peerId = (String) session.getAttributes().remove(ATTR_PEER_ID);
        if (streamId == null) return null;

        LiveRoom room = rooms.get(streamId);
        if (room == null) return streamId;

        room.allSessions.remove(session);
        if ("broadcaster".equals(role) && room.broadcaster == session) {
            room.broadcaster = null;
            room.broadcasterPeerId = null;
            broadcast(streamId, Map.of("type", "broadcaster:offline", "streamId", streamId));
        } else if (peerId != null) {
            room.viewers.remove(peerId);
            if (room.hasBroadcaster()) {
                sendDirect(room.broadcaster, Map.of("type", "webrtc:disconnect", "viewerId", peerId));
            }
        }

        if (room.allSessions.isEmpty()) {
            rooms.remove(streamId, room);
        } else {
            broadcastViewerCount(streamId, room.viewerCount());
        }
        return streamId;
    }

    public void relayToViewer(String streamId, String targetViewerId, Map<String, Object> payload) {
        LiveRoom room = rooms.get(streamId);
        if (room == null || targetViewerId == null) return;
        WebSocketSession viewer = room.viewers.get(targetViewerId);
        if (viewer != null) sendDirect(viewer, payload);
    }

    public void relayToBroadcaster(String streamId, Map<String, Object> payload) {
        LiveRoom room = rooms.get(streamId);
        if (room == null || !room.hasBroadcaster()) return;
        sendDirect(room.broadcaster, payload);
    }

    public void broadcastViewerCount(String streamId, int count) {
        Map<String, Object> msg = new LinkedHashMap<>();
        msg.put("type", "viewer:count");
        msg.put("streamId", streamId);
        msg.put("viewerCount", count);
        broadcast(streamId, msg);
    }

    public void broadcast(String streamId, Object payload) {
        LiveRoom room = rooms.get(streamId);
        if (room == null || room.allSessions.isEmpty()) return;
        TextMessage text = encode(payload);
        if (text == null) return;
        for (WebSocketSession s : room.allSessions) {
            sendText(s, text);
        }
    }

    public String streamOf(WebSocketSession session) {
        return (String) session.getAttributes().get(ATTR_STREAM_ID);
    }

    public String peerIdOf(WebSocketSession session) {
        return (String) session.getAttributes().get(ATTR_PEER_ID);
    }

    public String roleOf(WebSocketSession session) {
        return (String) session.getAttributes().get(ATTR_ROLE);
    }

    public void sendDirect(WebSocketSession session, Object payload) {
        TextMessage text = encode(payload);
        if (text != null) sendText(session, text);
    }

    private TextMessage encode(Object payload) {
        try {
            return new TextMessage(mapper.writeValueAsString(payload));
        } catch (JsonProcessingException e) {
            log.error("Live WS encode error", e);
            return null;
        }
    }

    private void sendText(WebSocketSession session, TextMessage text) {
        if (session == null || !session.isOpen()) return;
        try {
            synchronized (session) {
                session.sendMessage(text);
            }
        } catch (IOException e) {
            log.debug("Live WS send failed: {}", e.getMessage());
        }
    }
}
