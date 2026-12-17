package com.exchange.core.order.domain;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public enum OrderStatus {
    /**
     * OTO pending leg accepted; waiting for working order to fully fill (not on book).
     */
    PENDING_NEW,
    /** Conditional stop accepted; waiting for stopPrice (not on book). */
    PENDING_TRIGGER,
    NEW,
    PARTIALLY_FILLED,
    FILLED,
    CANCELED,
    REJECTED,
    EXPIRED,
    /** Binance Spot STP expiry (LOCAL maps STP EXPIRE_* and DECREMENT here). */
    EXPIRED_IN_MATCH;

    private static final Map<OrderStatus, Set<OrderStatus>> TRANSITIONS = Map.of(
            PENDING_NEW, EnumSet.of(PENDING_TRIGGER, NEW, CANCELED, EXPIRED, EXPIRED_IN_MATCH, REJECTED),
            PENDING_TRIGGER, EnumSet.of(NEW, CANCELED, EXPIRED, EXPIRED_IN_MATCH, REJECTED),
            NEW, EnumSet.of(PARTIALLY_FILLED, FILLED, CANCELED, EXPIRED, EXPIRED_IN_MATCH),
            PARTIALLY_FILLED, EnumSet.of(PARTIALLY_FILLED, FILLED, CANCELED, EXPIRED, EXPIRED_IN_MATCH),
            FILLED, EnumSet.noneOf(OrderStatus.class),
            CANCELED, EnumSet.noneOf(OrderStatus.class),
            REJECTED, EnumSet.noneOf(OrderStatus.class),
            EXPIRED, EnumSet.noneOf(OrderStatus.class),
            EXPIRED_IN_MATCH, EnumSet.noneOf(OrderStatus.class));

    public boolean canTransitionTo(OrderStatus target) {
        return TRANSITIONS.getOrDefault(this, Set.of()).contains(target);
    }

    public boolean isOpen() {
        return this == PENDING_NEW
                || this == PENDING_TRIGGER
                || this == NEW
                || this == PARTIALLY_FILLED;
    }

    /** SQL IN-list fragment for open OMS statuses (LOCAL). */
    public static final String OPEN_SQL_IN =
            "'PENDING_NEW', 'PENDING_TRIGGER', 'NEW', 'PARTIALLY_FILLED'";

    public boolean isTerminal() {
        return !isOpen();
    }
}
