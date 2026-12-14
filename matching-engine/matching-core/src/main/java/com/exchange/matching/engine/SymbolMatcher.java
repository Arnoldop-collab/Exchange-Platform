package com.exchange.matching.engine;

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
    private final OrderBook book;
    private final AtomicLong sequence = new AtomicLong(0);
    private final AtomicLong tradeSeq = new AtomicLong(0);

    public SymbolMatcher(String symbol) {
        this.symbol = symbol;
        this.book = new OrderBook(symbol);
    }

    public synchronized MatchResult placeLimit(
            long orderId, UUID accountId, Side side, BigDecimal price, BigDecimal qty) {
        if (book.get(orderId) != null) {
            BookOrder existing = book.get(orderId);
            return new MatchResult(orderId, existing.leavesQty(), true, false, List.of());
        }

        BookOrder taker = new BookOrder(orderId, accountId, side, price, qty, sequence.incrementAndGet());
        List<Trade> trades = new ArrayList<>();

        while (taker.leavesQty().signum() > 0) {
            BookOrder maker = book.bestOpposite(side);
            if (!book.canMatch(side, price, maker)) {
                break;
            }
            BigDecimal tradeQty = taker.leavesQty().min(maker.leavesQty());
            BigDecimal tradePrice = maker.price(); // passive price
            taker.fill(tradeQty);
            maker.fill(tradeQty);
            long seq = tradeSeq.incrementAndGet();
            trades.add(new Trade(
                    symbol + "-" + seq,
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

        boolean resting = false;
        if (taker.leavesQty().signum() > 0) {
            book.add(taker);
            resting = true;
        }
        return new MatchResult(orderId, taker.leavesQty(), resting, false, List.copyOf(trades));
    }

    public synchronized MatchResult cancel(long orderId) {
        BookOrder removed = book.remove(orderId);
        if (removed == null) {
            return new MatchResult(orderId, BigDecimal.ZERO, false, true, List.of());
        }
        return new MatchResult(orderId, removed.leavesQty(), false, true, List.of());
    }

    public synchronized OrderBook snapshotBook() {
        return book;
    }
}
