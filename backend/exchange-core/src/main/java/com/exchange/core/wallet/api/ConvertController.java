package com.exchange.core.wallet.api;

import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.identity.security.UserPrincipal;
import com.exchange.core.wallet.ConvertService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Binance Spot Convert endpoints (LOCAL). */
@RestController
@RequestMapping("/api/v1")
public class ConvertController {

    private final ConvertService convertService;
    private final JdbcTemplate jdbc;

    public ConvertController(ConvertService convertService, JdbcTemplate jdbc) {
        this.convertService = convertService;
        this.jdbc = jdbc;
    }

    /** Binance Spot {@code POST /sapi/v1/convert/getQuote}. */
    @PostMapping({"/convert/getQuote", "/sapi/convert/getQuote"})
    public ApiResponse<Map<String, Object>> getQuote(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String fromAsset,
            @RequestParam(required = false) String toAsset,
            @RequestParam(required = false) BigDecimal fromAmount,
            @RequestParam(required = false) BigDecimal toAmount,
            @RequestParam(required = false) String validTime,
            @RequestParam(required = false) String walletType,
            @RequestBody(required = false) GetQuoteRequest body) {
        UUID accountId = requireSpotAccount(principal.userId());
        String from = fromAsset;
        String to = toAsset;
        BigDecimal fromAmt = fromAmount;
        BigDecimal toAmt = toAmount;
        String valid = validTime;
        String wallet = walletType;
        if (body != null) {
            if (from == null || from.isBlank()) {
                from = body.fromAsset();
            }
            if (to == null || to.isBlank()) {
                to = body.toAsset();
            }
            if (fromAmt == null) {
                fromAmt = body.fromAmount();
            }
            if (toAmt == null) {
                toAmt = body.toAmount();
            }
            if (valid == null || valid.isBlank()) {
                valid = body.validTime();
            }
            if (wallet == null || wallet.isBlank()) {
                wallet = body.walletType();
            }
        }
        return ApiResponse.ok(
                convertService.getQuote(
                        principal.userId(), accountId, from, to, fromAmt, toAmt, valid, wallet),
                UUID.randomUUID().toString());
    }

    /** Binance Spot {@code POST /sapi/v1/convert/acceptQuote}. */
    @PostMapping({"/convert/acceptQuote", "/sapi/convert/acceptQuote"})
    public ApiResponse<Map<String, Object>> acceptQuote(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String quoteId,
            @RequestBody(required = false) AcceptQuoteRequest body) {
        UUID accountId = requireSpotAccount(principal.userId());
        String id = quoteId;
        if ((id == null || id.isBlank()) && body != null) {
            id = body.quoteId();
        }
        return ApiResponse.ok(
                convertService.acceptQuote(principal.userId(), accountId, id),
                UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/convert/orderStatus}. */
    @GetMapping({"/convert/orderStatus", "/sapi/convert/orderStatus"})
    public ApiResponse<Map<String, Object>> orderStatus(
            @AuthenticationPrincipal UserPrincipal principal, @RequestParam Long orderId) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                convertService.orderStatus(accountId, orderId), UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/convert/exchangeInfo} — public pair limits. */
    @GetMapping({"/convert/exchangeInfo", "/sapi/convert/exchangeInfo"})
    public ApiResponse<List<Map<String, Object>>> exchangeInfo(
            @RequestParam(required = false) String fromAsset,
            @RequestParam(required = false) String toAsset) {
        return ApiResponse.ok(
                convertService.exchangeInfo(fromAsset, toAsset), UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/convert/assetInfo}. */
    @GetMapping({"/convert/assetInfo", "/sapi/convert/assetInfo"})
    public ApiResponse<List<Map<String, Object>>> assetInfo(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(convertService.assetInfo(), UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/convert/tradeFlow}. */
    @GetMapping({"/convert/tradeFlow", "/sapi/convert/tradeFlow"})
    public ApiResponse<Map<String, Object>> tradeFlow(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam Long startTime,
            @RequestParam Long endTime,
            @RequestParam(required = false) Integer limit) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                convertService.tradeFlow(accountId, startTime, endTime, limit),
                UUID.randomUUID().toString());
    }

    public record GetQuoteRequest(
            String fromAsset,
            String toAsset,
            BigDecimal fromAmount,
            BigDecimal toAmount,
            String validTime,
            String walletType) {}

    public record AcceptQuoteRequest(String quoteId) {}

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
