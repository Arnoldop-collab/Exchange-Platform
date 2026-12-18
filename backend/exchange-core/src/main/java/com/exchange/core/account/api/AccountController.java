package com.exchange.core.account.api;

import com.exchange.core.account.AccountInfoService;
import com.exchange.core.account.ApiRestrictionsService;
import com.exchange.core.account.ApiTradingStatusService;
import com.exchange.core.account.AccountSapiInfoService;
import com.exchange.core.account.AccountStatusService;
import com.exchange.core.account.BnbBurnService;
import com.exchange.core.account.FastWithdrawSwitchService;
import com.exchange.core.account.VipFeeService;
import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.identity.apikey.ApiKeyAuthenticationFilter;
import com.exchange.core.identity.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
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

/** Binance Spot–style account snapshot. */
@RestController
@RequestMapping("/api/v1")
public class AccountController {

    private final AccountInfoService accountInfoService;
    private final ApiTradingStatusService apiTradingStatusService;
    private final ApiRestrictionsService apiRestrictionsService;
    private final BnbBurnService bnbBurnService;
    private final FastWithdrawSwitchService fastWithdrawSwitchService;
    private final AccountSapiInfoService accountSapiInfoService;
    private final AccountStatusService accountStatusService;
    private final VipFeeService vipFeeService;
    private final JdbcTemplate jdbc;

    public AccountController(
            AccountInfoService accountInfoService,
            ApiTradingStatusService apiTradingStatusService,
            ApiRestrictionsService apiRestrictionsService,
            BnbBurnService bnbBurnService,
            FastWithdrawSwitchService fastWithdrawSwitchService,
            AccountSapiInfoService accountSapiInfoService,
            AccountStatusService accountStatusService,
            VipFeeService vipFeeService,
            JdbcTemplate jdbc) {
        this.accountInfoService = accountInfoService;
        this.apiTradingStatusService = apiTradingStatusService;
        this.apiRestrictionsService = apiRestrictionsService;
        this.bnbBurnService = bnbBurnService;
        this.fastWithdrawSwitchService = fastWithdrawSwitchService;
        this.accountSapiInfoService = accountSapiInfoService;
        this.accountStatusService = accountStatusService;
        this.vipFeeService = vipFeeService;
        this.jdbc = jdbc;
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

    /**
     * Binance Spot {@code GET /sapi/v1/account/apiTradingStatus}: API trading lock + risk indicators.
     */
    @GetMapping({"/account/apiTradingStatus", "/sapi/account/apiTradingStatus"})
    public ApiResponse<Map<String, Object>> apiTradingStatus(
            @AuthenticationPrincipal UserPrincipal principal) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(apiTradingStatusService.status(accountId), UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code GET /sapi/v1/account/apiRestrictions}: API key / session trading permissions.
     */
    @GetMapping({"/account/apiRestrictions", "/sapi/account/apiRestrictions"})
    public ApiResponse<Map<String, Object>> apiRestrictions(
            @AuthenticationPrincipal UserPrincipal principal, HttpServletRequest request) {
        String apiKey = request.getHeader(ApiKeyAuthenticationFilter.HDR_API_KEY);
        return ApiResponse.ok(
                apiRestrictionsService.restrictions(principal.userId(), apiKey),
                UUID.randomUUID().toString());
    }

    /** LOCAL ops: lock/unlock API trading for smoke / risk experiments. */
    @PostMapping("/account/apiTradingStatus")
    public ApiResponse<Map<String, Object>> setApiTradingStatus(
            @AuthenticationPrincipal UserPrincipal principal, @Valid @RequestBody TradingLockRequest request) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                apiTradingStatusService.setLocked(accountId, request.isLocked(), request.plannedRecoverTime()),
                UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code GET /sapi/v1/account/info}: VIP level and product enablement flags.
     */
    @GetMapping({"/account/info", "/sapi/account/info"})
    public ApiResponse<Map<String, Object>> accountInfo(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(accountSapiInfoService.info(principal.userId()), UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code GET /sapi/v1/account/status}: account status label ({@code Normal}/{@code Lock}).
     */
    @GetMapping({"/account/status", "/sapi/account/status"})
    public ApiResponse<Map<String, Object>> accountStatus(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(accountStatusService.status(principal.userId()), UUID.randomUUID().toString());
    }

    /** LOCAL ops: set Spot VIP level (affects commission / tradeFee projection). */
    @PostMapping({"/ops/account/vipLevel", "/account/vipLevel"})
    public ApiResponse<Map<String, Object>> setVipLevel(
            @AuthenticationPrincipal UserPrincipal principal, @RequestBody VipLevelRequest body) {
        if (body == null || body.vipLevel() == null) {
            throw new BusinessException("VIP_REQUIRED", "vipLevel is required", HttpStatus.BAD_REQUEST);
        }
        return ApiResponse.ok(
                vipFeeService.setVipLevel(principal.userId(), body.vipLevel()),
                UUID.randomUUID().toString());
    }

    public record VipLevelRequest(Integer vipLevel) {}

    /**
     * Binance Spot {@code POST /sapi/v1/account/enableFastWithdrawSwitch}.
     * LOCAL preference only — does not enable mainnet custody.
     */
    @PostMapping({
        "/account/enableFastWithdrawSwitch",
        "/sapi/account/enableFastWithdrawSwitch"
    })
    public ApiResponse<Map<String, Object>> enableFastWithdrawSwitch(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(
                fastWithdrawSwitchService.enable(principal.userId()), UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code POST /sapi/v1/account/disableFastWithdrawSwitch}.
     */
    @PostMapping({
        "/account/disableFastWithdrawSwitch",
        "/sapi/account/disableFastWithdrawSwitch"
    })
    public ApiResponse<Map<String, Object>> disableFastWithdrawSwitch(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(
                fastWithdrawSwitchService.disable(principal.userId()), UUID.randomUUID().toString());
    }

    /** LOCAL ops: read Fast Withdraw Switch preference for smoke. */
    @GetMapping({"/ops/account/fastWithdrawSwitch", "/account/fastWithdrawSwitch"})
    public ApiResponse<Map<String, Object>> fastWithdrawSwitchStatus(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(
                fastWithdrawSwitchService.status(principal.userId()), UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code GET /sapi/v1/bnbBurn}: Spot/margin BNB burn preference status.
     */
    @GetMapping({"/bnbBurn", "/sapi/bnbBurn"})
    public ApiResponse<Map<String, Object>> bnbBurnStatus(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(bnbBurnService.status(principal.userId()), UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code POST /sapi/v1/bnbBurn}: toggle Spot fee / interest BNB burn preference.
     * At least one of {@code spotBNBBurn} / {@code interestBNBBurn} is required.
     */
    @PostMapping({"/bnbBurn", "/sapi/bnbBurn"})
    public ApiResponse<Map<String, Object>> toggleBnbBurn(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Boolean spotBNBBurn,
            @RequestParam(required = false) Boolean interestBNBBurn) {
        return ApiResponse.ok(
                bnbBurnService.toggle(principal.userId(), spotBNBBurn, interestBNBBurn),
                UUID.randomUUID().toString());
    }

    public record TradingLockRequest(
            @NotNull Boolean isLocked, Long plannedRecoverTime) {}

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
