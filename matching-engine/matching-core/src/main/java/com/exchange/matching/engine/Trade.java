package com.exchange.matching.engine;

import java.math.BigDecimal;
import java.util.UUID;

public record Trade(
        String tradeId,
        String symbol,
        BigDecimal price,
        BigDecimal qty,
        long makerOrderId,
        long takerOrderId,
        UUID makerAccountId,
        UUID takerAccountId,
        Side takerSide,
        long sequenceId) {}
