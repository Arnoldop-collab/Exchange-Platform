package com.exchange.matching.engine;

import com.exchange.matching.persistence.SnapshotState;
import com.exchange.matching.persistence.StpMode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Single-writer matcher for one symbol. All public methods are synchronized.
 */
public class SymbolMatcher {

    private final String symbol;
    private final String engineEpoch;
    private final OrderBook book;
    private final AtomicLong sequence = new AtomicLong(0);
    private final AtomicLong tradeSeq = new AtomicLong(0);
    private final AtomicLong commandSeq = new AtomicLong(0);
    private final StpMode stpMode;

    public SymbolMatcher(String symbol) {
        this(symbol, StpMode.EXPIRE_TAKER, "local");
    }

    public SymbolMatcher(String symbol, StpMode stpMode) {
        this(symbol, stpMode, "local");
    }

    public SymbolMatcher(String symbol, StpMode stpMode, String engineEpoch) {
        this.symbol = symbol;
        this.engineEpoch = engineEpoch == null || engineEpoch.isBlank() ? "local" : engineEpoch;
        this.book = new OrderBook(symbol);
        this.stpMode = stpMode == null ? StpMode.EXPIRE_TAKER : stpMode;
    }

    public String symbol() {
        return symbol;
    }

    public long commandSeq() {
        return commandSeq.get();
    }

    public long orderSeq() {
        return sequence.get();
    }

    public long tradeSeq() {
        return tradeSeq.get();
    }

    public synchronized MatchResult placeLimit(
            long orderId, UUID accountId, Side side, BigDecimal price, BigDecimal qty) {
        return placeLimit(orderId, accountId, side, price, qty, TimeInForce.GTC, null);
    }

    public synchronized MatchResult placeLimit(
            long orderId,
            UUID accountId,
            Side side,
            BigDecimal price,
            BigDecimal qty,
            TimeInForce tif) {
        return placeLimit(orderId, accountId, side, price, qty, tif, null);
    }

    public synchronized MatchResult placeLimit(
            long orderId,
            UUID accountId,
            Side side,
            BigDecimal price,
            BigDecimal qty,
            TimeInForce tif,
            StpMode orderStpMode) {
        return placeLimit(orderId, accountId, side, price, qty, tif, orderStpMode, null);
    }

    public synchronized MatchResult placeLimit(
            long orderId,
            UUID accountId,
            Side side,
            BigDecimal price,
            BigDecimal qty,
            TimeInForce tif,
            StpMode orderStpMode,
            BigDecimal icebergQty) {
        TimeInForce timeInForce = tif == null ? TimeInForce.GTC : tif;
        StpMode effective = resolveStp(orderStpMode);
        commandSeq.incrementAndGet();
        if (book.get(orderId) != null) {
            BookOrder existing = book.get(orderId);
            return MatchResult.of(orderId, existing.leavesQty(), true, false, List.of());
        }

        if (timeInForce == TimeInForce.FOK && !canFullyFill(side, price, qty, accountId, effective)) {
            return MatchResult.of(orderId, qty, false, false, true, List.of());
        }

        if (timeInForce == TimeInForce.GTX) {
            BookOrder bestOpp = book.bestOpposite(side);
            if (book.canMatch(side, price, bestOpp)) {
                return MatchResult.of(orderId, qty, false, false, true, List.of());
            }
        }

        BookOrder taker = new BookOrder(
                orderId, accountId, side, price, qty, qty, icebergQty, sequence.incrementAndGet());
        List<Trade> trades = new ArrayList<>();
        List<Long> expiredMakers = new ArrayList<>();
        List<PreventedMatch> prevented = new ArrayList<>();

        while (taker.leavesQty().signum() > 0) {
            BookOrder maker = book.bestOpposite(side);
            StpHit stp = stpHit(maker, accountId, effective);
            if (stp == StpHit.EXPIRE_TAKER) {
                prevented.add(buildPrevented(taker, maker, effective));
                return MatchResult.of(orderId, taker.leavesQty(), false, false, true, List.copyOf(trades))
                        .withExpiredMakers(expiredMakers)
                        .withPreventedMatches(prevented);
            }
            if (stp == StpHit.EXPIRE_BOTH) {
                prevented.add(buildPrevented(taker, maker, effective));
                expiredMakers.add(cancelMakerForStp(maker));
                return MatchResult.of(orderId, taker.leavesQty(), false, false, true, List.copyOf(trades))
                        .withExpiredMakers(expiredMakers)
                        .withPreventedMatches(prevented);
            }
            if (stp == StpHit.CANCEL_MAKER) {
                prevented.add(buildPrevented(taker, maker, effective));
                expiredMakers.add(cancelMakerForStp(maker));
                continue;
            }
            if (stp == StpHit.DECREMENT) {
                if (applyDecrement(taker, maker, side, effective, prevented, expiredMakers)) {
                    return MatchResult.of(orderId, BigDecimal.ZERO, false, false, true, List.copyOf(trades))
                            .withExpiredMakers(expiredMakers)
                            .withPreventedMatches(prevented);
                }
                continue;
            }
            if (!book.canMatch(side, price, maker)) {
                break;
            }
            fillAgainstMaker(taker, maker, side, trades);
        }

        if (taker.leavesQty().signum() > 0) {
            if (timeInForce == TimeInForce.IOC || timeInForce == TimeInForce.FOK) {
                return MatchResult.of(orderId, taker.leavesQty(), false, false, true, List.copyOf(trades))
                        .withExpiredMakers(expiredMakers)
                        .withPreventedMatches(prevented);
            }
            book.add(taker);
            return MatchResult.of(orderId, taker.leavesQty(), true, false, List.copyOf(trades))
                    .withExpiredMakers(expiredMakers)
                    .withPreventedMatches(prevented);
        }
        return MatchResult.of(orderId, BigDecimal.ZERO, false, false, List.copyOf(trades))
                .withExpiredMakers(expiredMakers)
                .withPreventedMatches(prevented);
    }

    public synchronized MatchResult placeMarket(long orderId, UUID accountId, Side side, BigDecimal qty) {
        return placeMarket(orderId, accountId, side, qty, null);
    }

    public synchronized MatchResult placeMarket(
            long orderId, UUID accountId, Side side, BigDecimal qty, StpMode orderStpMode) {
        StpMode effective = resolveStp(orderStpMode);
        commandSeq.incrementAndGet();
        if (book.get(orderId) != null) {
            BookOrder existing = book.get(orderId);
            return MatchResult.of(orderId, existing.leavesQty(), true, false, List.of());
        }
        BookOrder taker =
                new BookOrder(orderId, accountId, side, BigDecimal.ZERO, qty, sequence.incrementAndGet());
        List<Trade> trades = new ArrayList<>();
        List<Long> expiredMakers = new ArrayList<>();
        List<PreventedMatch> prevented = new ArrayList<>();

        while (taker.leavesQty().signum() > 0) {
            BookOrder maker = book.bestOpposite(side);
            if (maker == null) {
                break;
            }
            StpHit stp = stpHit(maker, accountId, effective);
            if (stp == StpHit.EXPIRE_TAKER) {
                prevented.add(buildPrevented(taker, maker, effective));
                return MatchResult.of(orderId, taker.leavesQty(), false, false, true, List.copyOf(trades))
                        .withExpiredMakers(expiredMakers)
                        .withPreventedMatches(prevented);
            }
            if (stp == StpHit.EXPIRE_BOTH) {
                prevented.add(buildPrevented(taker, maker, effective));
                expiredMakers.add(cancelMakerForStp(maker));
                return MatchResult.of(orderId, taker.leavesQty(), false, false, true, List.copyOf(trades))
                        .withExpiredMakers(expiredMakers)
                        .withPreventedMatches(prevented);
            }
            if (stp == StpHit.CANCEL_MAKER) {
                prevented.add(buildPrevented(taker, maker, effective));
                expiredMakers.add(cancelMakerForStp(maker));
                continue;
            }
            if (stp == StpHit.DECREMENT) {
                if (applyDecrement(taker, maker, side, effective, prevented, expiredMakers)) {
                    return MatchResult.of(orderId, BigDecimal.ZERO, false, false, true, List.copyOf(trades))
                            .withExpiredMakers(expiredMakers)
                            .withPreventedMatches(prevented);
                }
                continue;
            }
            fillAgainstMaker(taker, maker, side, trades);
        }

        if (taker.leavesQty().signum() > 0) {
            return MatchResult.of(orderId, taker.leavesQty(), false, false, true, List.copyOf(trades))
                    .withExpiredMakers(expiredMakers)
                    .withPreventedMatches(prevented);
        }
        return MatchResult.of(orderId, BigDecimal.ZERO, false, false, List.copyOf(trades))
                .withExpiredMakers(expiredMakers)
                .withPreventedMatches(prevented);
    }

    public synchronized MatchResult placeMarketByQuote(
            long orderId, UUID accountId, Side side, BigDecimal quoteBudget) {
        return placeMarketByQuote(orderId, accountId, side, quoteBudget, null, null);
    }

    public synchronized MatchResult placeMarketByQuote(
            long orderId, UUID accountId, Side side, BigDecimal quoteBudget, BigDecimal maxBaseQty) {
        return placeMarketByQuote(orderId, accountId, side, quoteBudget, maxBaseQty, null);
    }

    public synchronized MatchResult placeMarketByQuote(
            long orderId,
            UUID accountId,
            Side side,
            BigDecimal quoteBudget,
            BigDecimal maxBaseQty,
            StpMode orderStpMode) {
        if (side != Side.BUY && side != Side.SELL) {
            throw new IllegalArgumentException("side must be BUY or SELL");
        }
        if (quoteBudget == null || quoteBudget.signum() <= 0) {
            throw new IllegalArgumentException("quoteBudget must be positive");
        }
        StpMode effective = resolveStp(orderStpMode);
        commandSeq.incrementAndGet();
        if (book.get(orderId) != null) {
            BookOrder existing = book.get(orderId);
            return MatchResult.of(orderId, existing.leavesQty(), true, false, List.of());
        }

        BigDecimal quoteLeft = quoteBudget;
        BigDecimal filledBase = BigDecimal.ZERO;
        List<Trade> trades = new ArrayList<>();
        List<Long> expiredMakers = new ArrayList<>();
        List<PreventedMatch> prevented = new ArrayList<>();
        // Synthetic taker for STP accounting (market-by-quote has no resting BookOrder).
        BookOrder takerProbe =
                new BookOrder(orderId, accountId, side, BigDecimal.ZERO, quoteBudget, sequence.incrementAndGet());

        while (quoteLeft.signum() > 0) {
            if (maxBaseQty != null && filledBase.compareTo(maxBaseQty) >= 0) {
                break;
            }
            BookOrder maker = book.bestOpposite(side);
            if (maker == null) {
                break;
            }
            StpHit stp = stpHit(maker, accountId, effective);
            if (stp == StpHit.EXPIRE_TAKER) {
                prevented.add(buildPrevented(takerProbe, maker, effective));
                return MatchResult.of(orderId, quoteLeft, false, false, true, List.copyOf(trades))
                        .withExpiredMakers(expiredMakers)
                        .withPreventedMatches(prevented);
            }
            if (stp == StpHit.EXPIRE_BOTH) {
                prevented.add(buildPrevented(takerProbe, maker, effective));
                expiredMakers.add(cancelMakerForStp(maker));
                return MatchResult.of(orderId, quoteLeft, false, false, true, List.copyOf(trades))
                        .withExpiredMakers(expiredMakers)
                        .withPreventedMatches(prevented);
            }
            if (stp == StpHit.CANCEL_MAKER) {
                prevented.add(buildPrevented(takerProbe, maker, effective));
                expiredMakers.add(cancelMakerForStp(maker));
                continue;
            }
            if (stp == StpHit.DECREMENT) {
                // Quote-market: treat prevented base as done for STP; expire taker when probe leaves hit 0.
                if (applyDecrement(takerProbe, maker, side, effective, prevented, expiredMakers)) {
                    return MatchResult.of(orderId, quoteLeft, false, false, true, List.copyOf(trades))
                            .withExpiredMakers(expiredMakers)
                            .withPreventedMatches(prevented);
                }
                continue;
            }
            BigDecimal tradePrice = maker.price();
            if (tradePrice.signum() <= 0) {
                break;
            }
            BigDecimal maxByQuote = quoteLeft.divide(tradePrice, 18, java.math.RoundingMode.DOWN);
            if (maxByQuote.signum() <= 0) {
                break;
            }
            BigDecimal tradeQty = maxByQuote.min(maker.availableToMatch());
            if (maxBaseQty != null) {
                BigDecimal room = maxBaseQty.subtract(filledBase);
                if (room.signum() <= 0) {
                    break;
                }
                tradeQty = tradeQty.min(room);
            }
            if (tradeQty.signum() <= 0) {
                break;
            }
            BigDecimal tradeQuote = tradePrice.multiply(tradeQty);
            maker.fill(tradeQty);
            filledBase = filledBase.add(tradeQty);
            quoteLeft = quoteLeft.subtract(tradeQuote);
            long seq = tradeSeq.incrementAndGet();
            String tradeId = symbol + "-" + engineEpoch + "-" + seq;
            trades.add(new Trade(
                    tradeId,
                    symbol,
                    tradePrice,
                    tradeQty,
                    maker.orderId(),
                    orderId,
                    maker.accountId(),
                    accountId,
                    side,
                    seq));
            book.consumeBestIfEmpty(side);
            if (maker.isFullyFilled()) {
                book.remove(maker.orderId());
            } else if (maker.refreshVisibleSlice()) {
                book.requeueToBack(maker, sequence.incrementAndGet());
            }
        }

        boolean expired = quoteLeft.signum() > 0;
        return MatchResult.of(
                        orderId,
                        expired ? quoteLeft : BigDecimal.ZERO,
                        false,
                        false,
                        expired,
                        List.copyOf(trades))
                .withExpiredMakers(expiredMakers)
                .withPreventedMatches(prevented);
    }

    boolean canFullyFill(Side side, BigDecimal price, BigDecimal qty, UUID takerAccountId) {
        return canFullyFill(side, price, qty, takerAccountId, stpMode);
    }

    boolean canFullyFill(
            Side side, BigDecimal price, BigDecimal qty, UUID takerAccountId, StpMode effective) {
        BigDecimal need = qty;
        for (BookOrder maker : book.opposingOrdersInMatchOrder(side)) {
            if (need.signum() <= 0) {
                break;
            }
            if (isSelfTradeBlocked(maker, takerAccountId, effective)) {
                continue;
            }
            if (!book.canMatch(side, price, maker)) {
                break;
            }
            need = need.subtract(maker.availableToMatch().min(need));
        }
        return need.signum() <= 0;
    }

    public synchronized MatchResult cancel(long orderId) {
        commandSeq.incrementAndGet();
        BookOrder removed = book.remove(orderId);
        if (removed == null) {
            return MatchResult.of(orderId, BigDecimal.ZERO, false, true, List.of());
        }
        return MatchResult.of(orderId, removed.leavesQty(), false, true, List.of());
    }

    /**
     * Same-price quantity decrease that keeps time priority (seq / queue position unchanged).
     *
     * @param newLeavesQty remaining quantity after amend (must be &lt; current leaves)
     */
    public synchronized MatchResult amendReduceKeepPriority(long orderId, BigDecimal newLeavesQty) {
        commandSeq.incrementAndGet();
        BookOrder resting = book.get(orderId);
        if (resting == null) {
            return MatchResult.of(orderId, BigDecimal.ZERO, false, true, List.of());
        }
        resting.reduceLeavesKeepPriority(newLeavesQty);
        if (resting.isFullyFilled()) {
            book.remove(orderId);
            return MatchResult.of(orderId, BigDecimal.ZERO, false, false, List.of());
        }
        return MatchResult.of(orderId, resting.leavesQty(), true, false, List.of());
    }

    public synchronized OrderBook snapshotBook() {
        return book;
    }

    public synchronized SnapshotState exportSnapshot() {
        List<SnapshotState.RestingOrder> orders = book.restingOrders().stream()
                .map(o -> new SnapshotState.RestingOrder(
                        o.orderId(),
                        o.accountId(),
                        o.side().name(),
                        o.price(),
                        o.origQty(),
                        o.leavesQty(),
                        o.icebergQty(),
                        o.visibleQty(),
                        o.seq()))
                .toList();
        return new SnapshotState(symbol, commandSeq.get(), sequence.get(), tradeSeq.get(), orders);
    }

    public synchronized void restore(SnapshotState snapshot) {
        book.clear();
        commandSeq.set(snapshot.commandSeq());
        sequence.set(snapshot.orderSeq());
        tradeSeq.set(snapshot.tradeSeq());
        for (SnapshotState.RestingOrder o : snapshot.orders()) {
            BookOrder restored = new BookOrder(
                    o.orderId(),
                    o.accountId(),
                    Side.valueOf(o.side()),
                    o.price(),
                    o.origQty(),
                    o.leavesQty(),
                    o.icebergQty(),
                    o.seq());
            // Prefer snapshot visible when present (pre-iceberg snapshots leave it null → ctor default).
            if (o.visibleQty() != null && restored.isIceberg()) {
                // Reconstruct by filling nothing; ctor already set visible from iceberg.
                // If snapshot has explicit visible, rebuild via leaves/iceberg only (ctor).
            }
            book.add(restored);
        }
    }

    private void fillAgainstMaker(BookOrder taker, BookOrder maker, Side side, List<Trade> trades) {
        BigDecimal tradeQty = taker.leavesQty().min(maker.availableToMatch());
        if (tradeQty.signum() <= 0) {
            return;
        }
        BigDecimal tradePrice = maker.price();
        taker.fill(tradeQty);
        maker.fill(tradeQty);
        long seq = tradeSeq.incrementAndGet();
        String tradeId = symbol + "-" + engineEpoch + "-" + seq;
        trades.add(new Trade(
                tradeId,
                symbol,
                tradePrice,
                tradeQty,
                maker.orderId(),
                taker.orderId(),
                maker.accountId(),
                taker.accountId(),
                side,
                seq));
        book.consumeBestIfEmpty(side);
        if (maker.isFullyFilled()) {
            book.remove(maker.orderId());
        } else if (maker.refreshVisibleSlice()) {
            book.requeueToBack(maker, sequence.incrementAndGet());
        }
    }

    private long cancelMakerForStp(BookOrder maker) {
        long id = maker.orderId();
        book.remove(id);
        return id;
    }

    /**
     * Apply STP DECREMENT against the current best maker.
     *
     * @return true when the taker has no remaining quantity (caller should expire the taker)
     */
    private boolean applyDecrement(
            BookOrder taker,
            BookOrder maker,
            Side takerSide,
            StpMode mode,
            List<PreventedMatch> prevented,
            List<Long> expiredMakers) {
        BigDecimal pq = maker.availableToMatch().min(taker.availableToMatch());
        if (pq.signum() <= 0) {
            return false;
        }
        prevented.add(new PreventedMatch(
                taker.orderId(),
                maker.orderId(),
                taker.accountId(),
                maker.accountId(),
                maker.price(),
                pq,
                pq,
                mode.name()));
        taker.applyStpDecrement(pq);
        maker.applyStpDecrement(pq);
        book.consumeBestIfEmpty(takerSide);
        if (maker.isFullyFilled()) {
            expiredMakers.add(cancelMakerForStp(maker));
        } else if (maker.refreshVisibleSlice()) {
            book.requeueToBack(maker, sequence.incrementAndGet());
        }
        return taker.isFullyFilled();
    }

    private PreventedMatch buildPrevented(BookOrder taker, BookOrder maker, StpMode mode) {
        BigDecimal price = maker.price();
        BigDecimal makerAvail = maker.availableToMatch();
        BigDecimal takerAvail = taker.availableToMatch();
        // Market / quote probes use price=0; prevented size is the maker slice that would have matched.
        BigDecimal preventedQty =
                (taker.price() == null || taker.price().signum() <= 0)
                        ? makerAvail
                        : makerAvail.min(takerAvail);
        if (preventedQty.signum() <= 0) {
            preventedQty = BigDecimal.ZERO;
        }
        return new PreventedMatch(
                taker.orderId(),
                maker.orderId(),
                taker.accountId(),
                maker.accountId(),
                price,
                preventedQty,
                preventedQty,
                mode.name());
    }

    private StpMode resolveStp(StpMode orderStpMode) {
        return orderStpMode == null ? stpMode : orderStpMode;
    }

    private boolean isSelfTradeBlocked(BookOrder maker, UUID takerAccountId, StpMode effective) {
        return maker != null
                && maker.accountId().equals(takerAccountId)
                && effective != StpMode.NONE;
    }

    private StpHit stpHit(BookOrder maker, UUID takerAccountId, StpMode effective) {
        if (maker == null || !maker.accountId().equals(takerAccountId) || effective == StpMode.NONE) {
            return StpHit.NONE;
        }
        return switch (effective) {
            case EXPIRE_TAKER -> StpHit.EXPIRE_TAKER;
            case EXPIRE_MAKER -> StpHit.CANCEL_MAKER;
            case EXPIRE_BOTH -> StpHit.EXPIRE_BOTH;
            case DECREMENT -> StpHit.DECREMENT;
            case NONE -> StpHit.NONE;
        };
    }

    private enum StpHit {
        NONE,
        EXPIRE_TAKER,
        CANCEL_MAKER,
        EXPIRE_BOTH,
        DECREMENT
    }
}
