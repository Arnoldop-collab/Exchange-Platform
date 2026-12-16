package com.exchange.core.matching;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class MatchingClient {

    private final RestClient restClient;

    public MatchingClient(
            RestClient.Builder restClientBuilder,
            @Value("${exchange.matching.base-url:http://localhost:18092}") String baseUrl) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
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

    public record TradeDto(
            String tradeId,
            String symbol,
            BigDecimal price,
            BigDecimal qty,
            long makerOrderId,
            long takerOrderId,
            UUID makerAccountId,
            UUID takerAccountId,
            String takerSide,
            long sequenceId) {}

    public record PreventedMatchDto(
            long takerOrderId,
            long makerOrderId,
            UUID takerAccountId,
            UUID makerAccountId,
            BigDecimal price,
            BigDecimal takerPreventedQuantity,
            BigDecimal makerPreventedQuantity,
            String selfTradePreventionMode) {}

    public record MatchResultDto(
            long orderId,
            BigDecimal leavesQty,
            boolean resting,
            boolean canceled,
            boolean expired,
            List<TradeDto> trades,
            List<Long> expiredMakerOrderIds,
            List<PreventedMatchDto> preventedMatches) {}

    public MatchResultDto place(PlaceRequest request) {
        return restClient.post()
                .uri("/api/v1/matching/place")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(MatchResultDto.class);
    }

    public MatchResultDto cancel(CancelRequest request) {
        return restClient.post()
                .uri("/api/v1/matching/cancel")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(MatchResultDto.class);
    }

    public MatchResultDto amendReduce(AmendReduceRequest request) {
        return restClient.post()
                .uri("/api/v1/matching/amendReduce")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(MatchResultDto.class);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> book(String symbol, int limit) {
        return restClient.get()
                .uri("/api/v1/matching/books/{symbol}?limit={limit}", symbol.toUpperCase(), limit)
                .retrieve()
                .body(Map.class);
    }
}
