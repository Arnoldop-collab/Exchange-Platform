package com.exchange.core.clearing.api;

import com.exchange.core.clearing.PreventedMatchService;
import com.exchange.core.clearing.PreventedMatchService.Query;
import com.exchange.core.clearing.PreventedMatchView;
import com.exchange.core.clearing.TradeQueryService;
import com.exchange.core.clearing.TradeQueryService.MyTradesQuery;
import com.exchange.core.clearing.TradeView;
import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.identity.security.UserPrincipal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Account trade APIs styled after Binance Spot {@code GET /api/v3/myTrades}.
 */
@RestController
@RequestMapping("/api/v1")
public class TradeController {

    private final TradeQueryService tradeQueryService;
    private final PreventedMatchService preventedMatchService;
    private final JdbcTemplate jdbc;

    public TradeController(
            TradeQueryService tradeQueryService,
            PreventedMatchService preventedMatchService,
            JdbcTemplate jdbc) {
        this.tradeQueryService = tradeQueryService;
        this.preventedMatchService = preventedMatchService;
        this.jdbc = jdbc;
    }

    @GetMapping({"/myTrades", "/trades"})
    public ApiResponse<List<TradeView>> myTrades(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String symbol,
            @RequestParam(required = false) Long orderId,
            @RequestParam(required = false) Long startTime,
            @RequestParam(required = false) Long endTime,
            @RequestParam(required = false) Long fromId,
            @RequestParam(defaultValue = "500") int limit) {
        UUID accountId = requireSpotAccount(principal.userId());
        List<TradeView> trades = tradeQueryService.listMyTrades(
                accountId, new MyTradesQuery(symbol, orderId, startTime, endTime, fromId, limit));
        return ApiResponse.ok(trades, UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code GET /api/v3/myPreventedMatches}: STP self-trade prevention audit trail.
     */
    /**
     * Binance Spot {@code GET /api/v3/myAllocations}: SOR allocation fills.
     * LOCAL single-book SOR does not create cross-book allocations yet → empty list.
     */
    @GetMapping({"/myAllocations", "/allocations"})
    public ApiResponse<List<Map<String, Object>>> myAllocations(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String symbol,
            @RequestParam(required = false) Long startTime,
            @RequestParam(required = false) Long endTime,
            @RequestParam(required = false) Long fromAllocationId,
            @RequestParam(required = false) Long orderId,
            @RequestParam(defaultValue = "500") int limit) {
        requireSpotAccount(principal.userId());
        return ApiResponse.ok(List.of(), UUID.randomUUID().toString());
    }

    @GetMapping({"/myPreventedMatches", "/preventedMatches"})
    public ApiResponse<List<PreventedMatchView>> myPreventedMatches(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String symbol,
            @RequestParam(required = false) Long preventedMatchId,
            @RequestParam(required = false) Long startTime,
            @RequestParam(required = false) Long endTime,
            @RequestParam(required = false) Long fromId,
            @RequestParam(defaultValue = "500") int limit) {
        UUID accountId = requireSpotAccount(principal.userId());
        List<PreventedMatchView> rows = preventedMatchService.list(
                accountId, new Query(symbol, preventedMatchId, startTime, endTime, fromId, limit));
        return ApiResponse.ok(rows, UUID.randomUUID().toString());
    }

    @GetMapping("/orders/{orderId}/trades")
    public ApiResponse<Map<String, Object>> orderTrades(
            @AuthenticationPrincipal UserPrincipal principal, @PathVariable("orderId") long orderId) {
        UUID accountId = requireSpotAccount(principal.userId());
        List<TradeView> trades = tradeQueryService.listForOrder(accountId, orderId);
        return ApiResponse.ok(
                Map.of("accountId", accountId, "orderId", orderId, "trades", trades),
                UUID.randomUUID().toString());
    }

    private UUID requireSpotAccount(UUID userId) {
        UUID accountId = jdbc.query(
                "SELECT id FROM accounts WHERE user_id=? AND account_type='SPOT' AND mode='LOCAL' AND status='ACTIVE'",
                rs -> rs.next() ? (UUID) rs.getObject(1) : null,
                userId);
        if (accountId == null) {
            throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.NOT_FOUND);
        }
        return accountId;
    }
}
