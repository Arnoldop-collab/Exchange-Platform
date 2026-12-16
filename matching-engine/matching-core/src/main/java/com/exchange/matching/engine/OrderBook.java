package com.exchange.matching.engine;

import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

public class OrderBook {

    private final String symbol;
    private final NavigableMap<BigDecimal, Deque<BookOrder>> bids =
            new TreeMap<>(Comparator.reverseOrder());
    private final NavigableMap<BigDecimal, Deque<BookOrder>> asks = new TreeMap<>();
    private final Map<Long, BookOrder> index = new HashMap<>();

    public OrderBook(String symbol) {
        this.symbol = symbol;
    }

    public String symbol() {
        return symbol;
    }

    public void add(BookOrder order) {
        if (index.containsKey(order.orderId())) {
            throw new IllegalStateException("duplicate orderId " + order.orderId());
        }
        NavigableMap<BigDecimal, Deque<BookOrder>> book = order.side() == Side.BUY ? bids : asks;
        book.computeIfAbsent(order.price(), p -> new ArrayDeque<>()).addLast(order);
        index.put(order.orderId(), order);
    }

    public BookOrder remove(long orderId) {
        BookOrder order = index.remove(orderId);
        if (order == null) {
            return null;
        }
        NavigableMap<BigDecimal, Deque<BookOrder>> book = order.side() == Side.BUY ? bids : asks;
        Deque<BookOrder> queue = book.get(order.price());
        if (queue != null) {
            queue.removeIf(o -> o.orderId() == orderId);
            if (queue.isEmpty()) {
                book.remove(order.price());
            }
        }
        return order;
    }

    public BookOrder bestOpposite(Side takerSide) {
        NavigableMap<BigDecimal, Deque<BookOrder>> opposite = takerSide == Side.BUY ? asks : bids;
        while (!opposite.isEmpty()) {
            Map.Entry<BigDecimal, Deque<BookOrder>> best = opposite.firstEntry();
            Deque<BookOrder> queue = best.getValue();
            while (!queue.isEmpty() && queue.peekFirst().isFullyFilled()) {
                BookOrder dead = queue.pollFirst();
                index.remove(dead.orderId());
            }
            if (queue.isEmpty()) {
                opposite.remove(best.getKey());
                continue;
            }
            return queue.peekFirst();
        }
        return null;
    }

    public void consumeBestIfEmpty(Side takerSide) {
        NavigableMap<BigDecimal, Deque<BookOrder>> opposite = takerSide == Side.BUY ? asks : bids;
        if (opposite.isEmpty()) {
            return;
        }
        Map.Entry<BigDecimal, Deque<BookOrder>> best = opposite.firstEntry();
        Deque<BookOrder> queue = best.getValue();
        if (queue.isEmpty()) {
            opposite.remove(best.getKey());
            return;
        }
        BookOrder head = queue.peekFirst();
        if (head != null && head.isFullyFilled()) {
            queue.pollFirst();
            index.remove(head.orderId());
            if (queue.isEmpty()) {
                opposite.remove(best.getKey());
            }
        }
    }

    public boolean canMatch(Side takerSide, BigDecimal takerPrice, BookOrder maker) {
        if (maker == null) {
            return false;
        }
        if (takerSide == Side.BUY) {
            return takerPrice.compareTo(maker.price()) >= 0;
        }
        return takerPrice.compareTo(maker.price()) <= 0;
    }

    public int bidLevels() {
        return bids.size();
    }

    public int askLevels() {
        return asks.size();
    }

    /** Aggregated [price, qty] levels for market data depth (Binance-style). */
    public List<List<BigDecimal>> bidDepth(int limit) {
        return depthLevels(bids, limit);
    }

    public List<List<BigDecimal>> askDepth(int limit) {
        return depthLevels(asks, limit);
    }

    private static List<List<BigDecimal>> depthLevels(
            NavigableMap<BigDecimal, Deque<BookOrder>> side, int limit) {
        int capped = Math.min(Math.max(limit, 1), 500);
        List<List<BigDecimal>> levels = new ArrayList<>();
        for (Map.Entry<BigDecimal, Deque<BookOrder>> e : side.entrySet()) {
            BigDecimal qty = BigDecimal.ZERO;
            for (BookOrder o : e.getValue()) {
                qty = qty.add(o.visibleQty());
            }
            if (qty.signum() > 0) {
                levels.add(List.of(e.getKey(), qty));
            }
            if (levels.size() >= capped) {
                break;
            }
        }
        return List.copyOf(levels);
    }

    public BookOrder get(long orderId) {
        return index.get(orderId);
    }

    /**
     * Move an iceberg order to the back of its price level after a visible-slice refresh
     * (loses time priority within the level).
     */
    public void requeueToBack(BookOrder order, long newSeq) {
        if (order == null || !index.containsKey(order.orderId())) {
            return;
        }
        NavigableMap<BigDecimal, Deque<BookOrder>> book = order.side() == Side.BUY ? bids : asks;
        Deque<BookOrder> queue = book.get(order.price());
        if (queue == null) {
            return;
        }
        queue.removeIf(o -> o.orderId() == order.orderId());
        order.setSeq(newSeq);
        queue.addLast(order);
    }

    /** Opposing resting orders in price-time match order (does not mutate). */
    public List<BookOrder> opposingOrdersInMatchOrder(Side takerSide) {
        NavigableMap<BigDecimal, Deque<BookOrder>> opposite = takerSide == Side.BUY ? asks : bids;
        List<BookOrder> out = new ArrayList<>();
        for (Map.Entry<BigDecimal, Deque<BookOrder>> e : opposite.entrySet()) {
            for (BookOrder o : e.getValue()) {
                if (!o.isFullyFilled()) {
                    out.add(o);
                }
            }
        }
        return List.copyOf(out);
    }

    public List<BookOrder> restingOrders() {
        List<BookOrder> orders = new ArrayList<>(index.values());
        orders.sort(Comparator.comparingLong(BookOrder::seq));
        return List.copyOf(orders);
    }

    public void clear() {
        bids.clear();
        asks.clear();
        index.clear();
    }
}
