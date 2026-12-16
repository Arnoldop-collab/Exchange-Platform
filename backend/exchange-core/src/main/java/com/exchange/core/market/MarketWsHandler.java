package com.exchange.core.market;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * Binance-style combined stream control messages:
 * {"method":"SUBSCRIBE","params":["btcusdt@trade","btcusdt@ticker","btcusdt@bookTicker"],"id":1}
 */
@Component
public class MarketWsHandler extends TextWebSocketHandler {

    private final MarketWsHub hub;
    private final ObjectMapper objectMapper;

    public MarketWsHandler(MarketWsHub hub, ObjectMapper objectMapper) {
        this.hub = hub;
        this.objectMapper = objectMapper;
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        hub.removeSession(session);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String payload = message.getPayload().trim();
        if ("ping".equalsIgnoreCase(payload)) {
            session.sendMessage(new TextMessage("pong"));
            return;
        }
        JsonNode root = objectMapper.readTree(payload);
        String method = root.path("method").asText("");
        List<String> params = new ArrayList<>();
        if (root.path("params").isArray()) {
            root.path("params").forEach(n -> params.add(n.asText()));
        }
        if ("SUBSCRIBE".equalsIgnoreCase(method)) {
            for (String p : params) {
                hub.subscribe(session, normalize(p));
            }
            session.sendMessage(new TextMessage(objectMapper.writeValueAsString(
                    Map.of("result", (Object) null, "id", root.path("id").asInt(0)))));
        } else if ("UNSUBSCRIBE".equalsIgnoreCase(method)) {
            for (String p : params) {
                hub.unsubscribe(session, normalize(p));
            }
            session.sendMessage(new TextMessage(objectMapper.writeValueAsString(
                    Map.of("result", (Object) null, "id", root.path("id").asInt(0)))));
        }
    }

    private static String normalize(String stream) {
        // btcusdt@trade -> trade@BTCUSDT for internal hub keys used by MarketDataService
        String s = stream.trim();
        int at = s.indexOf('@');
        if (at > 0) {
            String symbol = s.substring(0, at).toUpperCase();
            String channel = s.substring(at + 1).toLowerCase();
            return channel + "@" + symbol;
        }
        return s.toLowerCase();
    }
}
