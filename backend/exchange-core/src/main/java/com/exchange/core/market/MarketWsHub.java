package com.exchange.core.market;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

@Component
public class MarketWsHub {

    private static final Logger log = LoggerFactory.getLogger(MarketWsHub.class);

    private final ObjectMapper objectMapper;
    private final Map<String, Set<WebSocketSession>> streams = new ConcurrentHashMap<>();

    public MarketWsHub(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void subscribe(WebSocketSession session, String stream) {
        streams.computeIfAbsent(stream.toLowerCase(), s -> new CopyOnWriteArraySet<>()).add(session);
    }

    public void unsubscribe(WebSocketSession session, String stream) {
        Set<WebSocketSession> set = streams.get(stream.toLowerCase());
        if (set != null) {
            set.remove(session);
        }
    }

    public void removeSession(WebSocketSession session) {
        for (Set<WebSocketSession> set : streams.values()) {
            set.remove(session);
        }
    }

    public void broadcast(String stream, Object payload) {
        Set<WebSocketSession> set = streams.get(stream.toLowerCase());
        if (set == null || set.isEmpty()) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(Map.of("stream", stream.toLowerCase(), "data", payload));
            TextMessage message = new TextMessage(json);
            for (WebSocketSession session : set) {
                if (session.isOpen()) {
                    synchronized (session) {
                        session.sendMessage(message);
                    }
                }
            }
        } catch (IOException e) {
            log.warn("WS broadcast failed stream={}", stream, e);
        }
    }
}
