package com.exchange.matching.engine;

import java.math.BigDecimal;
import java.util.List;

public record MatchResult(
        long orderId,
        BigDecimal leavesQty,
        boolean resting,
        boolean canceled,
        List<Trade> trades) {}
