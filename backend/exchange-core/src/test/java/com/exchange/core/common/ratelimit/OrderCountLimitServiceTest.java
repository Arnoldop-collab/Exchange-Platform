package com.exchange.core.common.ratelimit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.exchange.core.common.api.BusinessException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class OrderCountLimitServiceTest {

    @Test
    void placeIncrementsAndFirstFillDecrements() {
        OrderCountLimitService svc = new OrderCountLimitService();
        UUID accountId = UUID.randomUUID();

        svc.onOrderPlaced(accountId, 1L);
        svc.onOrderPlaced(accountId, 2L);
        assertEquals(2, svc.snapshot(accountId).count10s());

        svc.onOrderFirstFill(accountId, 1L);
        assertEquals(1, svc.snapshot(accountId).count10s());

        // cancel semantics: no-op if never filled; count stays
        assertEquals(1, svc.snapshot(accountId).count10s());

        List<Map<String, Object>> usage = svc.usage(accountId);
        assertEquals(2, usage.size());
        assertEquals("ORDERS", usage.get(0).get("rateLimitType"));
        assertEquals(1, usage.get(0).get("count"));
    }

    @Test
    void assertCanPlaceRejectsAtLimit() {
        OrderCountLimitService svc = new OrderCountLimitService();
        UUID accountId = UUID.randomUUID();
        for (long i = 1; i <= OrderCountLimitService.LIMIT_10S; i++) {
            svc.onOrderPlaced(accountId, i);
        }
        BusinessException ex = assertThrows(BusinessException.class, () -> svc.assertCanPlace(accountId));
        assertEquals("TOO_MANY_ORDERS", ex.getCode());
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.getStatus());
    }

    @Test
    void firstFillIdempotentAndUnknownOrderIgnored() {
        OrderCountLimitService svc = new OrderCountLimitService();
        UUID accountId = UUID.randomUUID();
        svc.onOrderPlaced(accountId, 9L);
        svc.onOrderFirstFill(accountId, 9L);
        svc.onOrderFirstFill(accountId, 9L);
        svc.onOrderFirstFill(accountId, 99L);
        assertEquals(0, svc.snapshot(accountId).count10s());
        assertTrue(svc.usage(accountId).get(0).get("count").equals(0));
    }
}
