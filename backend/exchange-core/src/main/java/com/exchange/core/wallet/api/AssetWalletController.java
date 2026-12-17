package com.exchange.core.wallet.api;

import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.identity.security.UserPrincipal;
import com.exchange.core.wallet.AssetWalletService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Binance Spot asset wallet endpoints (tradeFee / assetDetail). */
@RestController
@RequestMapping("/api/v1")
public class AssetWalletController {

    private final AssetWalletService assetWalletService;

    public AssetWalletController(AssetWalletService assetWalletService) {
        this.assetWalletService = assetWalletService;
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
}
