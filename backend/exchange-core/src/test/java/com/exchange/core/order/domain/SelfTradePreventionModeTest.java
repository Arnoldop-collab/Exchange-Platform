package com.exchange.core.order.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.exchange.core.common.api.BusinessException;
import org.junit.jupiter.api.Test;

class SelfTradePreventionModeTest {

    @Test
    void blankMeansEngineDefault() {
        assertNull(SelfTradePreventionMode.normalizeOptional(null));
        assertNull(SelfTradePreventionMode.normalizeOptional(" "));
    }

    @Test
    void normalizes() {
        assertEquals("EXPIRE_MAKER", SelfTradePreventionMode.normalizeOptional("expire_maker"));
        assertEquals("DECREMENT", SelfTradePreventionMode.normalizeOptional("decrement"));
    }

    @Test
    void rejectsUnknown() {
        BusinessException ex =
                assertThrows(
                        BusinessException.class,
                        () -> SelfTradePreventionMode.normalizeOptional("EXPIRE_ALL"));
        assertEquals("INVALID_STP_MODE", ex.getCode());
    }
}
