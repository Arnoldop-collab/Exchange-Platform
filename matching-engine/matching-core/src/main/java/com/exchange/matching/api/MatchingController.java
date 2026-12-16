package com.exchange.matching.api;

import com.exchange.matching.engine.MatchResult;
import com.exchange.matching.engine.MatchingEngine;
import com.exchange.matching.engine.Side;
import com.exchange.matching.engine.TimeInForce;
import com.exchange.matching.persistence.StpMode;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/matching")
public class MatchingController {

    private final MatchingEngine engine;

    public MatchingController(MatchingEngine engine) {
        this.engine = engine;
    }

    public record PlaceRequest(
            String symbol,
            long orderId,
            UUID accountId,
            String side,
            BigDecimal price,
            BigDecimal quantity,
            String tif,
            String type,
            BigDecimal quoteOrderQty,
            String selfTradePreventionMode,
            BigDecimal icebergQty) {
        public PlaceRequest(
                String symbol,
                long orderId,
                UUID accountId,
                String side,
                BigDecimal price,
                BigDecimal quantity,
                String tif,
                String type,
                BigDecimal quoteOrderQty,
                String selfTradePreventionMode) {
            this(
                    symbol,
                    orderId,
                    accountId,
                    side,
                    price,
                    quantity,
                    tif,
                    type,
                    quoteOrderQty,
                    selfTradePreventionMode,
                    null);
        }
    }

    public record CancelRequest(String symbol, long orderId) {}

    public record AmendReduceRequest(String symbol, long orderId, BigDecimal newLeavesQty) {}

    @PostMapping("/place")
    public MatchResult place(@RequestBody PlaceRequest request) {
        Side side = Side.valueOf(request.side().toUpperCase());
        String type = request.type() == null || request.type().isBlank() ? "LIMIT" : request.type().toUpperCase();
        StpMode orderStp = StpMode.parseOptional(request.selfTradePreventionMode());
        if ("MARKET".equals(type)) {
            if (request.quoteOrderQty() != null && request.quoteOrderQty().signum() > 0) {
                // quantity from OMS is origQty cap so executedQty never exceeds origQty.
                return engine.placeMarketByQuote(
                        request.symbol(),
                        request.orderId(),
                        request.accountId(),
                        side,
                        request.quoteOrderQty(),
                        request.quantity(),
                        orderStp);
            }
            return engine.placeMarket(
                    request.symbol(),
                    request.orderId(),
                    request.accountId(),
                    side,
                    request.quantity(),
                    orderStp);
        }
        return engine.placeLimit(
                request.symbol(),
                request.orderId(),
                request.accountId(),
                side,
                request.price(),
                request.quantity(),
                TimeInForce.parse(request.tif()),
                orderStp,
                request.icebergQty());
    }

    @PostMapping("/cancel")
    public MatchResult cancel(@RequestBody CancelRequest request) {
        return engine.cancel(request.symbol(), request.orderId());
    }

    /** Same-price qty decrease keeping time priority. */
    @PostMapping("/amendReduce")
    public MatchResult amendReduce(@RequestBody AmendReduceRequest request) {
        return engine.amendReduceKeepPriority(request.symbol(), request.orderId(), request.newLeavesQty());
    }

    @GetMapping("/books/{symbol}")
    public Map<String, Object> book(
            @PathVariable("symbol") String symbol, @RequestParam(name = "limit", defaultValue = "20") int limit) {
        var matcher = engine.matcher(symbol);
        var book = matcher.snapshotBook();
        return Map.of(
                "symbol", symbol.toUpperCase(),
                "lastUpdateId", matcher.commandSeq(),
                "bidLevels", book.bidLevels(),
                "askLevels", book.askLevels(),
                "bids", book.bidDepth(limit),
                "asks", book.askDepth(limit),
                "commandSeq", matcher.commandSeq(),
                "tradeSeq", matcher.tradeSeq());
    }

    @GetMapping("/persistence/status")
    public Map<String, Object> persistenceStatus() {
        return engine.persistenceStatus();
    }
}
