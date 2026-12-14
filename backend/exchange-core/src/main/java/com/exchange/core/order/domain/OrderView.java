package com.exchange.core.order.domain;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record OrderView(
        Long orderId,
        String clientOrderId,
        UUID accountId,
        String symbol,
        String side,
        String type,
        String tif,
        BigDecimal price,
        BigDecimal origQty,
        BigDecimal executedQty,
        BigDecimal cumQuote,
        String status,
        UUID reservationId,
        String mode,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {}
