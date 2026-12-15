package com.exchange.core.order.domain;

/** Fired when an order reaches a terminal status that should cancel OCO siblings. */
public record OrderTerminalEvent(long orderId, String status, Long orderListId) {}
