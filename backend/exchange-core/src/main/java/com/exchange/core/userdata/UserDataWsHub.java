package com.exchange.core.userdata;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

/** Fan-out private user-data events by accountId. */
@Component
public class UserDataWsHub {

    private static final Logger log = LoggerFactory.getLogger(UserDataWsHub.class);

    private final ObjectMapper objectMapper;
    private final Map<UUID, Set<WebSocketSession>> byAccount = new ConcurrentHashMap<>();
    private final Map<String, UUID> sessionAccount = new ConcurrentHashMap<>();

    public UserDataWsHub(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void bind(WebSocketSession session, UUID accountId) {
        sessionAccount.put(session.getId(), accountId);
        byAccount.computeIfAbsent(accountId, id -> new CopyOnWriteArraySet<>()).add(session);
    }

    public void remove(WebSocketSession session) {
        UUID accountId = sessionAccount.remove(session.getId());
        if (accountId == null) {
            return;
        }
        Set<WebSocketSession> set = byAccount.get(accountId);
        if (set != null) {
            set.remove(session);
            if (set.isEmpty()) {
                byAccount.remove(accountId);
            }
        }
    }

    public void publish(UUID accountId, Object payload) {
        Set<WebSocketSession> set = byAccount.get(accountId);
        if (set == null || set.isEmpty()) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(payload);
            TextMessage message = new TextMessage(json);
            for (WebSocketSession session : set) {
                if (session.isOpen()) {
                    synchronized (session) {
                        session.sendMessage(message);
                    }
                }
            }
        } catch (IOException e) {
            log.warn("userData WS publish failed accountId={}", accountId, e);
        }
    }

    public boolean hasSubscribers(UUID accountId) {
        Set<WebSocketSession> set = byAccount.get(accountId);
        return set != null && !set.isEmpty();
    }
}
