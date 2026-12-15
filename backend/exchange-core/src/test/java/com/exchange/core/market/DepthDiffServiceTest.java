package com.exchange.core.market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DepthDiffServiceTest {

    @Test
    void firstSnapshotEmitsAbsoluteLevels() {
        DepthDiffService svc = new DepthDiffService();
        Map<String, Object> snap = book(10L, List.of(List.of("100", "1")), List.of(List.of("101", "2")));
        Map<String, Object> upd = svc.nextUpdate("BTCUSDT", snap);
        assertEquals("depthUpdate", upd.get("e"));
        assertEquals(10L, ((Number) upd.get("U")).longValue());
        assertEquals(10L, ((Number) upd.get("u")).longValue());
        assertEquals(1, ((List<?>) upd.get("b")).size());
        assertEquals(1, ((List<?>) upd.get("a")).size());
    }

    @Test
    void secondSnapshotEmitsOnlyDeltasIncludingRemovals() {
        DepthDiffService svc = new DepthDiffService();
        svc.nextUpdate(
                "BTCUSDT", book(10L, List.of(List.of("100", "1"), List.of("99", "3")), List.of(List.of("101", "2"))));
        Map<String, Object> upd = svc.nextUpdate(
                "BTCUSDT", book(11L, List.of(List.of("100", "5")), List.of(List.of("101", "2"), List.of("102", "1"))));

        assertEquals(11L, ((Number) upd.get("U")).longValue());
        assertEquals(11L, ((Number) upd.get("u")).longValue());
        @SuppressWarnings("unchecked")
        List<List<String>> bids = (List<List<String>>) upd.get("b");
        @SuppressWarnings("unchecked")
        List<List<String>> asks = (List<List<String>>) upd.get("a");

        assertTrue(bids.stream().anyMatch(l -> l.get(0).equals("100") && l.get(1).equals("5")));
        assertTrue(bids.stream().anyMatch(l -> l.get(0).equals("99") && l.get(1).equals("0")));
        assertTrue(asks.stream().anyMatch(l -> l.get(0).equals("102") && l.get(1).equals("1")));
        assertTrue(asks.stream().noneMatch(l -> l.get(0).equals("101")));
    }

    @Test
    void applyUpdateRebuildsBook() {
        Map<String, Object> book = book(10L, List.of(List.of("100", "1"), List.of("99", "3")), List.of(List.of("101", "2")));
        Map<String, Object> upd = new HashMap<>();
        upd.put("u", 11L);
        upd.put("b", List.of(List.of("100", "5"), List.of("99", "0")));
        upd.put("a", List.of(List.of("102", "1")));
        Map<String, Object> next = DepthDiffService.applyUpdate(book, upd);
        assertEquals(11L, ((Number) next.get("lastUpdateId")).longValue());
        @SuppressWarnings("unchecked")
        List<List<String>> bids = (List<List<String>>) next.get("bids");
        assertEquals(1, bids.size());
        assertEquals("100", bids.get(0).get(0));
        assertEquals("5", bids.get(0).get(1));
    }

    private static Map<String, Object> book(long id, List<?> bids, List<?> asks) {
        Map<String, Object> m = new HashMap<>();
        m.put("lastUpdateId", id);
        m.put("bids", bids);
        m.put("asks", asks);
        return m;
    }
}
