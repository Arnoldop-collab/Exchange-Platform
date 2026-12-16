package com.exchange.core.order.domain;

import java.math.BigDecimal;

/** Binance Spot–style row from {@code GET /api/v3/order/amendments}. */
public record OrderAmendmentView(
        String symbol,
        long orderId,
        long executionId,
        String origClientOrderId,
        String newClientOrderId,
        BigDecimal origQty,
        BigDecimal newQty,
        long time) {}
