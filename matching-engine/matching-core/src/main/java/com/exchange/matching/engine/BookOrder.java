package com.exchange.matching.engine;

import java.math.BigDecimal;
import java.util.UUID;

public final class BookOrder {

    private final long orderId;
    private final UUID accountId;
    private final Side side;
    private final BigDecimal price;
    private final BigDecimal origQty;
    private BigDecimal leavesQty;
    private final long seq;

    public BookOrder(long orderId, UUID accountId, Side side, BigDecimal price, BigDecimal qty, long seq) {
        this(orderId, accountId, side, price, qty, qty, seq);
    }

    public BookOrder(
            long orderId,
            UUID accountId,
            Side side,
            BigDecimal price,
            BigDecimal origQty,
            BigDecimal leavesQty,
            long seq) {
        this.orderId = orderId;
        this.accountId = accountId;
        this.side = side;
        this.price = price;
        this.origQty = origQty;
        this.leavesQty = leavesQty;
        this.seq = seq;
    }

    public long orderId() {
        return orderId;
    }

    public UUID accountId() {
        return accountId;
    }

    public Side side() {
        return side;
    }

    public BigDecimal price() {
        return price;
    }

    public BigDecimal origQty() {
        return origQty;
    }

    public BigDecimal leavesQty() {
        return leavesQty;
    }

    public long seq() {
        return seq;
    }

    public void fill(BigDecimal qty) {
        if (qty.signum() <= 0 || qty.compareTo(leavesQty) > 0) {
            throw new IllegalArgumentException("invalid fill qty");
        }
        leavesQty = leavesQty.subtract(qty);
    }

    public boolean isFullyFilled() {
        return leavesQty.signum() == 0;
    }
}
