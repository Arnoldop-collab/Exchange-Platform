package com.exchange.matching.engine;

import java.math.BigDecimal;
import java.util.List;

public record MatchResult(
        long orderId,
        BigDecimal leavesQty,
        boolean resting,
        boolean canceled,
        boolean expired,
        List<Trade> trades,
        List<Long> expiredMakerOrderIds,
        List<PreventedMatch> preventedMatches) {

    public static MatchResult of(
            long orderId, BigDecimal leavesQty, boolean resting, boolean canceled, List<Trade> trades) {
        return new MatchResult(orderId, leavesQty, resting, canceled, false, trades, List.of(), List.of());
    }

    public static MatchResult of(
            long orderId,
            BigDecimal leavesQty,
            boolean resting,
            boolean canceled,
            boolean expired,
            List<Trade> trades) {
        return new MatchResult(orderId, leavesQty, resting, canceled, expired, trades, List.of(), List.of());
    }

    public MatchResult withExpiredMakers(List<Long> makers) {
        return new MatchResult(
                orderId,
                leavesQty,
                resting,
                canceled,
                expired,
                trades,
                makers == null ? List.of() : List.copyOf(makers),
                preventedMatches == null ? List.of() : preventedMatches);
    }

    public MatchResult withPreventedMatches(List<PreventedMatch> matches) {
        return new MatchResult(
                orderId,
                leavesQty,
                resting,
                canceled,
                expired,
                trades,
                expiredMakerOrderIds == null ? List.of() : expiredMakerOrderIds,
                matches == null ? List.of() : List.copyOf(matches));
    }
}
