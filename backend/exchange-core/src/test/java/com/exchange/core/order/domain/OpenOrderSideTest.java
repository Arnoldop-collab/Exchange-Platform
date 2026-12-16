package com.exchange.core.order.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.exchange.core.common.api.BusinessException;
import org.junit.jupiter.api.Test;

class OpenOrderSideTest {

    @Test
    void blankMeansNoFilter() {
        assertNull(OpenOrderSide.normalizeOptional(null));
        assertNull(OpenOrderSide.normalizeOptional(""));
        assertNull(OpenOrderSide.normalizeOptional("  "));
    }

    @Test
    void acceptsBuySellCaseInsensitive() {
        assertEquals("BUY", OpenOrderSide.normalizeOptional("buy"));
        assertEquals("SELL", OpenOrderSide.normalizeOptional("Sell"));
    }

    @Test
    void rejectsUnknown() {
        BusinessException ex = assertThrows(BusinessException.class, () -> OpenOrderSide.normalizeOptional("BOTH"));
        assertEquals("INVALID_SIDE", ex.getCode());
    }
}
