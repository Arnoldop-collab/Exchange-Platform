package com.exchange.core.order.domain;

/**
 * Binance Spot–style cancelReplace response slice.
 * cancelResult / newOrderResult: SUCCESS | FAILURE | NOT_ATTEMPTED
 */
public record CancelReplaceView(
        String cancelResult,
        OrderView cancelResponse,
        String newOrderResult,
        OrderView newOrderResponse) {}
