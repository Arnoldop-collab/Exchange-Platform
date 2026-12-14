package com.exchange.core.clearing;

import java.math.BigDecimal;

/**
 * Account trade projection aligned with Binance Spot {@code GET /api/v3/myTrades} fields.
 * Extra internal ids are omitted from the public shape; use {@code tradeId} for engine correlation.
 */
public record TradeView(
        String symbol,
        long id,
        String tradeId,
        long orderId,
        long orderListId,
        BigDecimal price,
        BigDecimal qty,
        BigDecimal quoteQty,
        BigDecimal commission,
        String commissionAsset,
        long time,
        boolean isBuyer,
        boolean isMaker,
        boolean isBestMatch) {}
