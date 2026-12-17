package com.exchange.core.order.domain;

import com.fasterxml.jackson.annotation.JsonGetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Order projection with Binance Spot-compatible JSON field names
 * ({@code timeInForce}, {@code cummulativeQuoteQty}, {@code transactTime}).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record OrderView(
        @JsonProperty("orderId") Long orderId,
        String clientOrderId,
        @JsonIgnore UUID accountId,
        String symbol,
        String side,
        String type,
        @JsonIgnore String tif,
        BigDecimal price,
        @JsonProperty("stopPrice") BigDecimal stopPrice,
        @JsonProperty("trailingDelta") Long trailingDelta,
        @JsonProperty("icebergQty") BigDecimal icebergQty,
        @JsonProperty("goodTillDate") Long goodTillDate,
        BigDecimal origQty,
        BigDecimal executedQty,
        @JsonProperty("preventedQuantity") BigDecimal preventedQty,
        @JsonIgnore BigDecimal cumQuote,
        String status,
        @JsonIgnore UUID reservationId,
        @JsonIgnore String mode,
        @JsonIgnore Long orderListIdRaw,
        @JsonIgnore OffsetDateTime createdAt,
        @JsonIgnore OffsetDateTime updatedAt,
        @JsonIgnore Boolean usedSor,
        @JsonIgnore String workingFloor) {

    @JsonGetter("timeInForce")
    public String timeInForce() {
        return tif;
    }

    @JsonGetter("cummulativeQuoteQty")
    public BigDecimal cummulativeQuoteQty() {
        return cumQuote;
    }

    @JsonGetter("transactTime")
    public Long transactTime() {
        return createdAt == null ? null : createdAt.toInstant().toEpochMilli();
    }

    @JsonGetter("updateTime")
    public Long updateTime() {
        return updatedAt == null ? null : updatedAt.toInstant().toEpochMilli();
    }

    @JsonGetter("orderListId")
    public long orderListId() {
        return orderListIdRaw == null ? -1L : orderListIdRaw;
    }

    /** Binance: present only when order used SOR. */
    @JsonGetter("usedSor")
    public Boolean usedSorJson() {
        return Boolean.TRUE.equals(usedSor) ? Boolean.TRUE : null;
    }

    /** Binance: SOR or EXCHANGE; present when usedSor. */
    @JsonGetter("workingFloor")
    public String workingFloorJson() {
        return Boolean.TRUE.equals(usedSor) ? (workingFloor == null ? "EXCHANGE" : workingFloor) : null;
    }
}
