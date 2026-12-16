package com.exchange.matching.engine;

import java.math.BigDecimal;
import java.util.UUID;

/** One self-trade prevention event (Binance Spot myPreventedMatches semantics). */
public record PreventedMatch(
        long takerOrderId,
        long makerOrderId,
        UUID takerAccountId,
        UUID makerAccountId,
        BigDecimal price,
        BigDecimal takerPreventedQuantity,
        BigDecimal makerPreventedQuantity,
        String selfTradePreventionMode) {}
