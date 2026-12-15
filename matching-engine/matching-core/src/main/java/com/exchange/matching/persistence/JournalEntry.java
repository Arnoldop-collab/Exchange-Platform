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
        String tif) {

    public static JournalEntry place(
            String symbol,
            long commandSeq,
            long orderId,
            UUID accountId,
            String side,
            BigDecimal price,
            BigDecimal quantity) {
        return place(symbol, commandSeq, orderId, accountId, side, price, quantity, "GTC");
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
                tif == null || tif.isBlank() ? "GTC" : tif.toUpperCase());
    }

    public static JournalEntry placeMarket(
            String symbol,
            long commandSeq,
            long orderId,
            UUID accountId,
            String side,
            BigDecimal quantity) {
        return new JournalEntry(
                1, "PLACE_MARKET", symbol, commandSeq, orderId, accountId, side, null, quantity, "IOC");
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
                1, "PLACE_MARKET_QUOTE", symbol, commandSeq, orderId, accountId, side, null, quoteBudget, "IOC");
    }

    public static JournalEntry cancel(String symbol, long commandSeq, long orderId) {
        return new JournalEntry(1, "CANCEL", symbol, commandSeq, orderId, null, null, null, null, null);
    }

    public String timeInForceOrGtc() {
        return tif == null || tif.isBlank() ? "GTC" : tif;
    }
}
