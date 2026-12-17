package com.exchange.matching.engine;

import java.math.BigDecimal;
import java.util.UUID;

public final class BookOrder {

    private final long orderId;
    private final UUID accountId;
    private final Side side;
    private final BigDecimal price;
    private BigDecimal origQty;
    private BigDecimal leavesQty;
    /** Null when not an iceberg order. */
    private final BigDecimal icebergQty;
    /** Visible quantity on the book (≤ leaves). */
    private BigDecimal visibleQty;
    private long seq;

    public BookOrder(long orderId, UUID accountId, Side side, BigDecimal price, BigDecimal qty, long seq) {
        this(orderId, accountId, side, price, qty, qty, null, seq);
    }

    public BookOrder(
            long orderId,
            UUID accountId,
            Side side,
            BigDecimal price,
            BigDecimal origQty,
            BigDecimal leavesQty,
            long seq) {
        this(orderId, accountId, side, price, origQty, leavesQty, null, seq);
    }

    public BookOrder(
            long orderId,
            UUID accountId,
            Side side,
            BigDecimal price,
            BigDecimal origQty,
            BigDecimal leavesQty,
            BigDecimal icebergQty,
            long seq) {
        this.orderId = orderId;
        this.accountId = accountId;
        this.side = side;
        this.price = price;
        this.origQty = origQty;
        this.leavesQty = leavesQty;
        this.icebergQty = icebergQty != null && icebergQty.signum() > 0 ? icebergQty : null;
        this.visibleQty = this.icebergQty == null
                ? leavesQty
                : leavesQty.min(this.icebergQty);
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

    public BigDecimal icebergQty() {
        return icebergQty;
    }

    public BigDecimal visibleQty() {
        return visibleQty;
    }

    public boolean isIceberg() {
        return icebergQty != null;
    }

    /**
     * Binance-style keep-priority reduce: shrink leaves/orig in place without changing {@code seq}
     * or queue position. Iceberg not supported.
     */
    public void reduceLeavesKeepPriority(BigDecimal newLeaves) {
        if (isIceberg()) {
            throw new IllegalArgumentException("keep-priority reduce not supported for iceberg");
        }
        if (newLeaves == null || newLeaves.signum() < 0) {
            throw new IllegalArgumentException("newLeaves must be >= 0");
        }
        if (newLeaves.compareTo(leavesQty) >= 0) {
            throw new IllegalArgumentException("newLeaves must be strictly less than current leaves");
        }
        BigDecimal delta = leavesQty.subtract(newLeaves);
        leavesQty = newLeaves;
        origQty = origQty.subtract(delta);
        visibleQty = leavesQty;
    }

    /** Qty available to match right now (iceberg shows only the visible slice). */
    public BigDecimal availableToMatch() {
        return isIceberg() ? visibleQty : leavesQty;
    }

    public long seq() {
        return seq;
    }

    public void setSeq(long seq) {
        this.seq = seq;
    }

    public void fill(BigDecimal qty) {
        if (qty.signum() <= 0 || qty.compareTo(leavesQty) > 0) {
            throw new IllegalArgumentException("invalid fill qty");
        }
        if (isIceberg() && qty.compareTo(visibleQty) > 0) {
            throw new IllegalArgumentException("fill exceeds visible iceberg qty");
        }
        leavesQty = leavesQty.subtract(qty);
        if (isIceberg()) {
            visibleQty = visibleQty.subtract(qty);
        } else {
            visibleQty = leavesQty;
        }
    }

    /**
     * STP {@code DECREMENT}: shrink available leaves by the prevented match size without a trade.
     * Does not change {@code origQty} or time priority.
     */
    public void applyStpDecrement(BigDecimal qty) {
        if (qty == null || qty.signum() <= 0) {
            throw new IllegalArgumentException("stp decrement qty must be positive");
        }
        if (qty.compareTo(leavesQty) > 0) {
            throw new IllegalArgumentException("stp decrement exceeds leaves");
        }
        if (isIceberg() && qty.compareTo(visibleQty) > 0) {
            throw new IllegalArgumentException("stp decrement exceeds visible iceberg qty");
        }
        leavesQty = leavesQty.subtract(qty);
        if (isIceberg()) {
            visibleQty = visibleQty.subtract(qty);
        } else {
            visibleQty = leavesQty;
        }
    }

    /**
     * After the visible slice is exhausted, show the next slice (min(icebergQty, leaves)).
     *
     * @return true if a refresh happened (caller should requeue for time priority)
     */
    public boolean refreshVisibleSlice() {
        if (!isIceberg() || visibleQty.signum() > 0 || leavesQty.signum() <= 0) {
            return false;
        }
        visibleQty = leavesQty.min(icebergQty);
        return true;
    }

    public boolean isFullyFilled() {
        return leavesQty.signum() == 0;
    }
}
