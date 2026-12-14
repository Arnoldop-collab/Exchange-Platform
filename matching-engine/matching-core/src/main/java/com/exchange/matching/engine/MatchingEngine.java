package com.exchange.matching.engine;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class MatchingEngine {

    private final Map<String, SymbolMatcher> matchers = new ConcurrentHashMap<>();

    public MatchResult placeLimit(
            String symbol, long orderId, UUID accountId, Side side, BigDecimal price, BigDecimal qty) {
        return matcher(symbol).placeLimit(orderId, accountId, side, price, qty);
    }

    public MatchResult cancel(String symbol, long orderId) {
        return matcher(symbol).cancel(orderId);
    }

    public SymbolMatcher matcher(String symbol) {
        return matchers.computeIfAbsent(symbol.toUpperCase(), SymbolMatcher::new);
    }
}
