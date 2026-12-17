package com.exchange.core.wallet.api;

import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.identity.security.UserPrincipal;
import com.exchange.core.wallet.AssetWalletService;
import com.exchange.core.wallet.DustService;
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

/** Binance Spot asset wallet endpoints (tradeFee / assetDetail / dust). */
@RestController
@RequestMapping("/api/v1")
public class AssetWalletController {

    private final AssetWalletService assetWalletService;
    private final DustService dustService;
    private final JdbcTemplate jdbc;

    public AssetWalletController(
            AssetWalletService assetWalletService, DustService dustService, JdbcTemplate jdbc) {
        this.assetWalletService = assetWalletService;
        this.dustService = dustService;
        this.jdbc = jdbc;
    }

    /** Binance Spot {@code GET /sapi/v1/asset/tradeFee}. */
    @GetMapping({"/asset/tradeFee", "/sapi/asset/tradeFee"})
    public ApiResponse<List<Map<String, Object>>> tradeFee(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String symbol) {
        return ApiResponse.ok(assetWalletService.tradeFee(symbol), UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/asset/assetDetail}. */
    @GetMapping({"/asset/assetDetail", "/sapi/asset/assetDetail"})
    public ApiResponse<Map<String, Object>> assetDetail(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String asset) {
        return ApiResponse.ok(assetWalletService.assetDetail(asset), UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code POST /sapi/v3/asset/getUserAsset}.
     * Query params and/or JSON body: {@code asset}, {@code needBtcValuation}.
     */
    @PostMapping({
        "/asset/getUserAsset",
        "/sapi/asset/getUserAsset",
        "/sapi/v3/asset/getUserAsset"
    })
    public ApiResponse<List<Map<String, Object>>> getUserAsset(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String asset,
            @RequestParam(required = false) Boolean needBtcValuation,
            @RequestBody(required = false) GetUserAssetRequest body) {
        UUID accountId = requireSpotAccount(principal.userId());
        String assetFilter = asset;
        boolean valuation = Boolean.TRUE.equals(needBtcValuation);
        if (body != null) {
            if ((assetFilter == null || assetFilter.isBlank()) && body.asset() != null) {
                assetFilter = body.asset();
            }
            if (needBtcValuation == null && body.needBtcValuation() != null) {
                valuation = Boolean.TRUE.equals(body.needBtcValuation());
            }
        }
        return ApiResponse.ok(
                assetWalletService.getUserAsset(accountId, assetFilter, valuation),
                UUID.randomUUID().toString());
    }

    /** Binance Spot {@code POST /sapi/v1/asset/dust-btc} — convertible dust preview. */
    @PostMapping({"/asset/dust-btc", "/sapi/asset/dust-btc"})
    public ApiResponse<Map<String, Object>> dustBtc(@AuthenticationPrincipal UserPrincipal principal) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(dustService.dustBtc(accountId), UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code POST /sapi/v1/asset/dust}.
     * Accepts repeated {@code asset} query params and/or JSON body {@code {"asset":[...]}}.
     */
    @PostMapping({"/asset/dust", "/sapi/asset/dust"})
    public ApiResponse<Map<String, Object>> dust(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) List<String> asset,
            @RequestParam(required = false) String idempotencyKey,
            @RequestBody(required = false) DustRequest body) {
        UUID accountId = requireSpotAccount(principal.userId());
        List<String> assets = asset;
        String key = idempotencyKey;
        if (body != null) {
            if ((assets == null || assets.isEmpty()) && body.asset() != null) {
                assets = body.asset();
            }
            if ((key == null || key.isBlank()) && body.idempotencyKey() != null) {
                key = body.idempotencyKey();
            }
        }
        return ApiResponse.ok(dustService.dustTransfer(accountId, assets, key), UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/asset/dribblet}. */
    @GetMapping({"/asset/dribblet", "/sapi/asset/dribblet"})
    public ApiResponse<Map<String, Object>> dribblet(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long startTime,
            @RequestParam(required = false) Long endTime) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                dustService.dribblet(accountId, startTime, endTime), UUID.randomUUID().toString());
    }

    public record DustRequest(List<String> asset, String idempotencyKey) {}

    public record GetUserAssetRequest(String asset, Boolean needBtcValuation) {}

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
