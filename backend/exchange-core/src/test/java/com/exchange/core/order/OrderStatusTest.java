package com.exchange.core.order;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.exchange.core.order.domain.OrderStatus;
import org.junit.jupiter.api.Test;

class OrderStatusTest {

    @Test
    void newCanCancelOrFill() {
        assertTrue(OrderStatus.NEW.canTransitionTo(OrderStatus.CANCELED));
        assertTrue(OrderStatus.NEW.canTransitionTo(OrderStatus.FILLED));
        assertTrue(OrderStatus.NEW.canTransitionTo(OrderStatus.PARTIALLY_FILLED));
        assertFalse(OrderStatus.NEW.canTransitionTo(OrderStatus.REJECTED));
    }

    @Test
    void terminalCannotTransition() {
        assertFalse(OrderStatus.FILLED.canTransitionTo(OrderStatus.CANCELED));
        assertFalse(OrderStatus.CANCELED.canTransitionTo(OrderStatus.NEW));
        assertTrue(OrderStatus.FILLED.isTerminal());
        assertTrue(OrderStatus.NEW.isOpen());
    }

    @Test
    void stpCanExpireInMatch() {
        assertTrue(OrderStatus.NEW.canTransitionTo(OrderStatus.EXPIRED_IN_MATCH));
        assertTrue(OrderStatus.PARTIALLY_FILLED.canTransitionTo(OrderStatus.EXPIRED_IN_MATCH));
        assertTrue(OrderStatus.EXPIRED_IN_MATCH.isTerminal());
        assertFalse(OrderStatus.EXPIRED_IN_MATCH.isOpen());
    }
}
