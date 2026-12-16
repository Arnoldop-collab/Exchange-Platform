package com.exchange.core.order.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.exchange.core.common.api.BusinessException;
import org.junit.jupiter.api.Test;

class OpenOrderTypeTest {

    @Test
    void blankMeansAbsent() {
        assertNull(OpenOrderType.normalizeOptional(null));
        assertNull(OpenOrderType.normalizeOptional("  "));
    }

    @Test
    void normalizesKnownTypes() {
        assertEquals("LIMIT_MAKER", OpenOrderType.normalizeOptional("limit_maker"));
        assertEquals("STOP_LOSS_LIMIT", OpenOrderType.normalizeOptional("STOP_LOSS_LIMIT"));
    }

    @Test
    void rejectsUnknown() {
        BusinessException ex =
                assertThrows(BusinessException.class, () -> OpenOrderType.normalizeOptional("TRAILING"));
        assertEquals("INVALID_TYPE", ex.getCode());
    }
}
