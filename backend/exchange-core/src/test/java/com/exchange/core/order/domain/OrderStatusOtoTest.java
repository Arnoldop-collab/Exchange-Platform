package com.exchange.core.order.domain;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class OrderStatusOtoTest {

    @Test
    void pendingNewTransitionsForOto() {
        assertTrue(OrderStatus.PENDING_NEW.isOpen());
        assertTrue(OrderStatus.PENDING_NEW.canTransitionTo(OrderStatus.NEW));
        assertTrue(OrderStatus.PENDING_NEW.canTransitionTo(OrderStatus.PENDING_TRIGGER));
        assertTrue(OrderStatus.PENDING_NEW.canTransitionTo(OrderStatus.CANCELED));
        assertFalse(OrderStatus.PENDING_NEW.canTransitionTo(OrderStatus.FILLED));
        assertTrue(OrderStatus.OPEN_SQL_IN.contains("PENDING_NEW"));
    }
}
