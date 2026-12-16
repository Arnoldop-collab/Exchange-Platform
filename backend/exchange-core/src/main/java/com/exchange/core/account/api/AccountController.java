package com.exchange.core.account.api;

import com.exchange.core.account.AccountInfoService;
import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.identity.security.UserPrincipal;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Binance Spot–style account snapshot. */
@RestController
@RequestMapping("/api/v1")
public class AccountController {

    private final AccountInfoService accountInfoService;

    public AccountController(AccountInfoService accountInfoService) {
        this.accountInfoService = accountInfoService;
    }

    @GetMapping("/account")
    public ApiResponse<Map<String, Object>> account(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "false") boolean omitZeroBalances) {
        return ApiResponse.ok(
                accountInfoService.account(principal.userId(), omitZeroBalances),
                UUID.randomUUID().toString());
    }

    /** Binance Spot–style per-symbol commission rates (USER_DATA). */
    @GetMapping("/account/commission")
    public ApiResponse<Map<String, Object>> commission(
            @AuthenticationPrincipal UserPrincipal principal, @RequestParam String symbol) {
        return ApiResponse.ok(
                accountInfoService.commission(principal.userId(), symbol),
                UUID.randomUUID().toString());
    }
}
