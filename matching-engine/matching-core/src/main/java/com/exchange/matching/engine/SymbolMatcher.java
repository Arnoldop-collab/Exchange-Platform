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
        return placeLimit(orderId, accountId, side, price, qty, TimeInForce.GTC);
    }

    public synchronized MatchResult placeLimit(
            long orderId,
            UUID accountId,
            Side side,
            BigDecimal price,
            BigDecimal qty,
            TimeInForce tif) {
        TimeInForce timeInForce = tif == null ? TimeInForce.GTC : tif;
        commandSeq.incrementAndGet();
        if (book.get(orderId) != null) {
            BookOrder existing = book.get(orderId);
            return MatchResult.of(orderId, existing.leavesQty(), true, false, List.of());
        }

        if (timeInForce == TimeInForce.FOK && !canFullyFill(side, price, qty, accountId)) {
            // Fill-or-kill: no trades, expire entire quantity.
            return new MatchResult(orderId, qty, false, false, true, List.of());
        }

        // Post-only (GTX / LIMIT_MAKER): never take; expire if it would immediately match.
        if (timeInForce == TimeInForce.GTX) {
            BookOrder bestOpp = book.bestOpposite(side);
            if (book.canMatch(side, price, bestOpp)) {
                return new MatchResult(orderId, qty, false, false, true, List.of());
            }
        }

        BookOrder taker = new BookOrder(orderId, accountId, side, price, qty, sequence.incrementAndGet());
        List<Trade> trades = new ArrayList<>();

        while (taker.leavesQty().signum() > 0) {
            BookOrder maker = book.bestOpposite(side);
            if (maker != null
                    && maker.accountId().equals(accountId)
                    && stpMode == StpMode.EXPIRE_TAKER) {
                // Binance-style: expire remaining taker quantity instead of self-trading.
                return new MatchResult(orderId, taker.leavesQty(), false, false, true, List.copyOf(trades));
            }
            if (!book.canMatch(side, price, maker)) {
                break;
            }
            BigDecimal tradeQty = taker.leavesQty().min(maker.leavesQty());
            BigDecimal tradePrice = maker.price();
            taker.fill(tradeQty);
            maker.fill(tradeQty);
            long seq = tradeSeq.incrementAndGet();
            // Deterministic within engineEpoch; unique across wiped in-memory seq vs DB history.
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
            }
        }

        if (taker.leavesQty().signum() > 0) {
            if (timeInForce == TimeInForce.IOC || timeInForce == TimeInForce.FOK) {
                // IOC/FOK never rest; expire unfilled remainder (FOK should not reach here with leaves).
                return new MatchResult(
                        orderId, taker.leavesQty(), false, false, true, List.copyOf(trades));
            }
            // GTX that passed the post-only gate always rests as maker.
            book.add(taker);
            return MatchResult.of(orderId, taker.leavesQty(), true, false, List.copyOf(trades));
        }
        return MatchResult.of(orderId, BigDecimal.ZERO, false, false, List.copyOf(trades));
    }

    /**
     * MARKET: take liquidity at any opposing price; never rests; unfilled remainder expires (IOC-like).
     */
    public synchronized MatchResult placeMarket(long orderId, UUID accountId, Side side, BigDecimal qty) {
        commandSeq.incrementAndGet();
        if (book.get(orderId) != null) {
            BookOrder existing = book.get(orderId);
            return MatchResult.of(orderId, existing.leavesQty(), true, false, List.of());
        }
        // Placeholder price — market taker never rests on the book.
        BookOrder taker =
                new BookOrder(orderId, accountId, side, BigDecimal.ZERO, qty, sequence.incrementAndGet());
        List<Trade> trades = new ArrayList<>();

        while (taker.leavesQty().signum() > 0) {
            BookOrder maker = book.bestOpposite(side);
            if (maker == null) {
                break;
            }
            if (maker.accountId().equals(accountId) && stpMode == StpMode.EXPIRE_TAKER) {
                return new MatchResult(orderId, taker.leavesQty(), false, false, true, List.copyOf(trades));
            }
            BigDecimal tradeQty = taker.leavesQty().min(maker.leavesQty());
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
            }
        }

        if (taker.leavesQty().signum() > 0) {
            return new MatchResult(orderId, taker.leavesQty(), false, false, true, List.copyOf(trades));
        }
        return MatchResult.of(orderId, BigDecimal.ZERO, false, false, List.copyOf(trades));
    }

    /**
     * MARKET by quote budget (Binance {@code quoteOrderQty}):
     * BUY — spend up to {@code quoteBudget} against asks;
     * SELL — sell base to receive up to {@code quoteBudget} against bids.
     * Never rests. {@code leavesQty} is unmet quote remainder when expired.
     */
    public synchronized MatchResult placeMarketByQuote(
            long orderId, UUID accountId, Side side, BigDecimal quoteBudget) {
        return placeMarketByQuote(orderId, accountId, side, quoteBudget, null);
    }

    public synchronized MatchResult placeMarketByQuote(
            long orderId, UUID accountId, Side side, BigDecimal quoteBudget, BigDecimal maxBaseQty) {
        if (side != Side.BUY && side != Side.SELL) {
            throw new IllegalArgumentException("side must be BUY or SELL");
        }
        if (quoteBudget == null || quoteBudget.signum() <= 0) {
            throw new IllegalArgumentException("quoteBudget must be positive");
        }
        commandSeq.incrementAndGet();
        if (book.get(orderId) != null) {
            BookOrder existing = book.get(orderId);
            return MatchResult.of(orderId, existing.leavesQty(), true, false, List.of());
        }

        BigDecimal quoteLeft = quoteBudget;
        BigDecimal filledBase = BigDecimal.ZERO;
        List<Trade> trades = new ArrayList<>();

        while (quoteLeft.signum() > 0) {
            if (maxBaseQty != null && filledBase.compareTo(maxBaseQty) >= 0) {
                break;
            }
            BookOrder maker = book.bestOpposite(side);
            if (maker == null) {
                break;
            }
            if (maker.accountId().equals(accountId) && stpMode == StpMode.EXPIRE_TAKER) {
                return new MatchResult(orderId, quoteLeft, false, false, true, List.copyOf(trades));
            }
            BigDecimal tradePrice = maker.price();
            if (tradePrice.signum() <= 0) {
                break;
            }
            // Max base affordable with remaining quote (scale down, never overspend).
            BigDecimal maxByQuote = quoteLeft.divide(tradePrice, 18, java.math.RoundingMode.DOWN);
            if (maxByQuote.signum() <= 0) {
                break;
            }
            BigDecimal tradeQty = maxByQuote.min(maker.leavesQty());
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
            }
        }

        boolean expired = quoteLeft.signum() > 0;
        // leavesQty reports unspent quote remainder for OMS release semantics.
        return new MatchResult(orderId, expired ? quoteLeft : BigDecimal.ZERO, false, false, expired, List.copyOf(trades));
    }

    /**
     * Walk opposing book (respecting STP skip of own account) to see if {@code qty} can fully fill
     * at limit {@code price}.
     */
    boolean canFullyFill(Side side, BigDecimal price, BigDecimal qty, UUID takerAccountId) {
        BigDecimal need = qty;
        for (BookOrder maker : book.opposingOrdersInMatchOrder(side)) {
            if (need.signum() <= 0) {
                break;
            }
            if (takerAccountId.equals(maker.accountId()) && stpMode == StpMode.EXPIRE_TAKER) {
                continue;
            }
            if (!book.canMatch(side, price, maker)) {
                break;
            }
            need = need.subtract(maker.leavesQty().min(need));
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
            book.add(new BookOrder(
                    o.orderId(),
                    o.accountId(),
                    Side.valueOf(o.side()),
                    o.price(),
                    o.origQty(),
                    o.leavesQty(),
                    o.seq()));
        }
    }
}
