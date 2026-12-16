package com.exchange.matching.persistence;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record SnapshotState(
        String symbol,
        long commandSeq,
        long orderSeq,
        long tradeSeq,
        List<RestingOrder> orders) {

    public record RestingOrder(
            long orderId,
            UUID accountId,
            String side,
            BigDecimal price,
            BigDecimal origQty,
            BigDecimal leavesQty,
            BigDecimal icebergQty,
            BigDecimal visibleQty,
            long seq) {
        /** Pre-iceberg snapshot compatibility. */
        public RestingOrder(
                long orderId,
                UUID accountId,
                String side,
                BigDecimal price,
                BigDecimal origQty,
                BigDecimal leavesQty,
                long seq) {
            this(orderId, accountId, side, price, origQty, leavesQty, null, null, seq);
        }
    }
}
