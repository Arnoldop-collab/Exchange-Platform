package com.exchange.core.clearing;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/** Binance Spot {@code GET /api/v3/myPreventedMatches} row. */
public record PreventedMatchView(
        @JsonProperty("preventedMatchId") long preventedMatchId,
        String symbol,
        @JsonProperty("takerOrderId") long takerOrderId,
        @JsonProperty("makerOrderId") long makerOrderId,
        @JsonProperty("tradeGroupId") long tradeGroupId,
        @JsonProperty("selfTradePreventionMode") String selfTradePreventionMode,
        String price,
        @JsonProperty("takerPreventedQuantity") String takerPreventedQuantity,
        @JsonProperty("makerPreventedQuantity") String makerPreventedQuantity,
        @JsonProperty("transactTime") long transactTime) {

    public static String plain(BigDecimal v) {
        return v == null ? null : v.stripTrailingZeros().toPlainString();
    }
}
