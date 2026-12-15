package com.exchange.core.userdata;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.userdata.UserDataStreamService.ListenKeyRecord;
import java.net.URI;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * Private user stream: {@code /ws/v1/userData?listenKey=...}
 * Control: text {@code ping} → {@code pong}.
 */
@Component
public class UserDataWsHandler extends TextWebSocketHandler {

    private final UserDataStreamService streamService;
    private final UserDataWsHub hub;

    public UserDataWsHandler(UserDataStreamService streamService, UserDataWsHub hub) {
        this.streamService = streamService;
        this.hub = hub;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String listenKey = extractListenKey(session.getUri());
        if (listenKey == null || listenKey.isBlank()) {
            session.close(CloseStatus.NOT_ACCEPTABLE.withReason("listenKey required"));
            return;
        }
        try {
            ListenKeyRecord rec = streamService.requireValid(listenKey);
            hub.bind(session, rec.accountId());
            session.sendMessage(new TextMessage("{\"e\":\"listenKeyAccepted\"}"));
        } catch (BusinessException ex) {
            session.close(CloseStatus.NOT_ACCEPTABLE.withReason(ex.getCode()));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        hub.remove(session);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String payload = message.getPayload().trim();
        if ("ping".equalsIgnoreCase(payload)) {
            session.sendMessage(new TextMessage("pong"));
        }
    }

    private static String extractListenKey(URI uri) {
        if (uri == null || uri.getQuery() == null) {
            return null;
        }
        for (String part : uri.getQuery().split("&")) {
            int eq = part.indexOf('=');
            if (eq > 0 && "listenKey".equals(part.substring(0, eq))) {
                return part.substring(eq + 1);
            }
        }
        return null;
    }
}
