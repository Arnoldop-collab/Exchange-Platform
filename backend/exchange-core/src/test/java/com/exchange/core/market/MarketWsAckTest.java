package com.exchange.core.market;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Guards Binance-style WS ACK serialization ({@code result: null}). */
class MarketWsAckTest {

    @Test
    void ackAllowsNullResult() throws Exception {
        Map<String, Object> ack = new LinkedHashMap<>();
        ack.put("result", null);
        ack.put("id", 1);
        String json = new ObjectMapper().writeValueAsString(ack);
        assertTrue(json.contains("\"result\":null"));
        assertTrue(json.contains("\"id\":1"));
    }
}
