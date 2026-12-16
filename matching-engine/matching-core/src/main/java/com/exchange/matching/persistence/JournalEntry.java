package com.exchange.matching.persistence;

import java.math.BigDecimal;
import java.util.UUID;

public record JournalEntry(
        int v,
        String type,
        String symbol,
        long commandSeq,
        long orderId,
        UUID accountId,
        String side,
        BigDecimal price,
        BigDecimal quantity,
        String tif,
        BigDecimal icebergQty) {

    public JournalEntry(
            int v,
            String type,
            String symbol,
            long commandSeq,
            long orderId,
            UUID accountId,
            String side,
            BigDecimal price,
            BigDecimal quantity,
            String tif) {
        this(v, type, symbol, commandSeq, orderId, accountId, side, price, quantity, tif, null);
    }

    public static JournalEntry place(
            String symbol,
            long commandSeq,
            long orderId,
            UUID accountId,
            String side,
            BigDecimal price,
            BigDecimal quantity) {
        return place(symbol, commandSeq, orderId, accountId, side, price, quantity, "GTC", null);
    }

    public static JournalEntry place(
            String symbol,
            long commandSeq,
            long orderId,
            UUID accountId,
            String side,
            BigDecimal price,
            BigDecimal quantity,
            String tif) {
        return place(symbol, commandSeq, orderId, accountId, side, price, quantity, tif, null);
    }

    public static JournalEntry place(
            String symbol,
            long commandSeq,
            long orderId,
            UUID accountId,
            String side,
            BigDecimal price,
            BigDecimal quantity,
            String tif,
            BigDecimal icebergQty) {
        return new JournalEntry(
                1,
                "PLACE",
                symbol,
                commandSeq,
                orderId,
                accountId,
                side,
                price,
                quantity,
                tif == null || tif.isBlank() ? "GTC" : tif.toUpperCase(),
                icebergQty);
    }

    public static JournalEntry placeMarket(
            String symbol,
            long commandSeq,
            long orderId,
            UUID accountId,
            String side,
            BigDecimal quantity) {
        return new JournalEntry(
                1, "PLACE_MARKET", symbol, commandSeq, orderId, accountId, side, null, quantity, "IOC", null);
    }

    /** quantity field stores quote budget for PLACE_MARKET_QUOTE. */
    public static JournalEntry placeMarketQuote(
            String symbol,
            long commandSeq,
            long orderId,
            UUID accountId,
            String side,
            BigDecimal quoteBudget) {
        return new JournalEntry(
                1, "PLACE_MARKET_QUOTE", symbol, commandSeq, orderId, accountId, side, null, quoteBudget, "IOC", null);
    }

    public static JournalEntry cancel(String symbol, long commandSeq, long orderId) {
        return new JournalEntry(1, "CANCEL", symbol, commandSeq, orderId, null, null, null, null, null, null);
    }

    /** quantity = new leaves after keep-priority reduce. */
    public static JournalEntry amendReduce(String symbol, long commandSeq, long orderId, BigDecimal newLeavesQty) {
        return new JournalEntry(
                1, "AMEND_REDUCE", symbol, commandSeq, orderId, null, null, null, newLeavesQty, null, null);
    }

    public String timeInForceOrGtc() {
        return tif == null || tif.isBlank() ? "GTC" : tif;
    }
}
