package com.exchange.core.wallet.api;

import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.identity.security.UserPrincipal;
import com.exchange.core.wallet.SubAccountService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Binance Spot sub-account LOCAL slice: virtual create + capital deposit sub* APIs.
 */
@RestController
@RequestMapping("/api/v1")
public class SubAccountController {

    private final SubAccountService subAccountService;

    public SubAccountController(SubAccountService subAccountService) {
        this.subAccountService = subAccountService;
    }

    /** Binance Spot {@code POST /sapi/v1/sub-account/virtualSubAccount}. */
    @PostMapping({"/sub-account/virtualSubAccount", "/sapi/sub-account/virtualSubAccount"})
    public ApiResponse<Map<String, Object>> createVirtual(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String subAccountString,
            @RequestBody(required = false) VirtualSubRequest body) {
        String s = subAccountString;
        if ((s == null || s.isBlank()) && body != null) {
            s = body.subAccountString();
        }
        return ApiResponse.ok(
                subAccountService.createVirtual(principal.userId(), s), UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/sub-account/list}. */
    @GetMapping({"/sub-account/list", "/sapi/sub-account/list"})
    public ApiResponse<Map<String, Object>> list(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String isFreeze,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer limit) {
        return ApiResponse.ok(
                subAccountService.list(principal.userId(), email, isFreeze, page, limit),
                UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/sub-account/status}. */
    @GetMapping({"/sub-account/status", "/sapi/sub-account/status"})
    public ApiResponse<List<Map<String, Object>>> status(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String email) {
        return ApiResponse.ok(
                subAccountService.status(principal.userId(), email), UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code GET /sapi/v3/sub-account/assets} — numeric free/locked/freeze/withdrawing.
     */
    @GetMapping({
        "/sub-account/assets",
        "/sapi/sub-account/assets",
        "/sapi/v3/sub-account/assets"
    })
    public ApiResponse<Map<String, Object>> assetsV3(
            @AuthenticationPrincipal UserPrincipal principal, @RequestParam String email) {
        return ApiResponse.ok(
                subAccountService.assets(principal.userId(), email, false),
                UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code GET /sapi/v4/sub-account/assets} — string amounts.
     */
    @GetMapping({"/sapi/v4/sub-account/assets"})
    public ApiResponse<Map<String, Object>> assetsV4(
            @AuthenticationPrincipal UserPrincipal principal, @RequestParam String email) {
        return ApiResponse.ok(
                subAccountService.assets(principal.userId(), email, true),
                UUID.randomUUID().toString());
    }

    /**
     * LOCAL ops: freeze/unfreeze virtual sub-account.
     * Maps to {@code sub_accounts.status} DISABLED/ACTIVE (list {@code isFreeze}).
     */
    @PostMapping({"/ops/sub-account/freeze", "/ops/sub-account/setFreeze"})
    public ApiResponse<Map<String, Object>> setFreeze(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) Boolean freeze,
            @RequestBody(required = false) FreezeRequest body) {
        String em = email;
        Boolean fr = freeze;
        if (body != null) {
            if (em == null || em.isBlank()) {
                em = body.email();
            }
            if (fr == null) {
                fr = body.freeze();
            }
        }
        return ApiResponse.ok(
                subAccountService.setFreeze(principal.userId(), em, fr), UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/sub-account/spotSummary}. */
    @GetMapping({"/sub-account/spotSummary", "/sapi/sub-account/spotSummary"})
    public ApiResponse<Map<String, Object>> spotSummary(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(
                subAccountService.spotSummary(principal.userId(), email, page, size),
                UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code POST /sapi/v1/sub-account/universalTransfer}.
     * LOCAL: SPOT↔SPOT only (master↔sub / sub↔sub).
     */
    @PostMapping({"/sub-account/universalTransfer", "/sapi/sub-account/universalTransfer"})
    public ApiResponse<Map<String, Object>> universalTransfer(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String fromEmail,
            @RequestParam(required = false) String toEmail,
            @RequestParam(required = false) String fromAccountType,
            @RequestParam(required = false) String toAccountType,
            @RequestParam(required = false) String asset,
            @RequestParam(required = false) BigDecimal amount,
            @RequestParam(required = false) String clientTranId,
            @RequestBody(required = false) UniversalTransferRequest body) {
        String from = fromEmail;
        String to = toEmail;
        String fromType = fromAccountType;
        String toType = toAccountType;
        String a = asset;
        BigDecimal amt = amount;
        String client = clientTranId;
        if (body != null) {
            if (from == null || from.isBlank()) {
                from = body.fromEmail();
            }
            if (to == null || to.isBlank()) {
                to = body.toEmail();
            }
            if (fromType == null || fromType.isBlank()) {
                fromType = body.fromAccountType();
            }
            if (toType == null || toType.isBlank()) {
                toType = body.toAccountType();
            }
            if (a == null || a.isBlank()) {
                a = body.asset();
            }
            if (amt == null) {
                amt = body.amount();
            }
            if (client == null || client.isBlank()) {
                client = body.clientTranId();
            }
        }
        return ApiResponse.ok(
                subAccountService.universalTransfer(
                        principal.userId(), from, to, fromType, toType, a, amt, client),
                UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/sub-account/sub/transfer/history}. */
    @GetMapping({
        "/sub-account/sub/transfer/history",
        "/sapi/sub-account/sub/transfer/history"
    })
    public ApiResponse<List<Map<String, Object>>> transferHistory(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String fromEmail,
            @RequestParam(required = false) String toEmail,
            @RequestParam(required = false) Long startTime,
            @RequestParam(required = false) Long endTime,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer limit) {
        return ApiResponse.ok(
                subAccountService.transferHistory(
                        principal.userId(), fromEmail, toEmail, startTime, endTime, page, limit),
                UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/capital/deposit/subAddress}. */
    @GetMapping({
        "/capital/deposit/subAddress",
        "/sapi/capital/deposit/subAddress"
    })
    public ApiResponse<Map<String, Object>> depositSubAddress(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String subAccountEmail,
            @RequestParam String coin,
            @RequestParam(required = false) String network) {
        String em = firstNonBlank(email, subAccountEmail);
        return ApiResponse.ok(
                subAccountService.depositSubAddress(principal.userId(), em, coin, network),
                UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/capital/deposit/subHisrec}. */
    @GetMapping({"/capital/deposit/subHisrec", "/sapi/capital/deposit/subHisrec"})
    public ApiResponse<List<Map<String, Object>>> depositSubHistory(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String subAccountEmail,
            @RequestParam(required = false) String coin,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Long startTime,
            @RequestParam(required = false) Long endTime,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) Integer offset) {
        String em = firstNonBlank(email, subAccountEmail);
        return ApiResponse.ok(
                subAccountService.depositSubHistory(
                        principal.userId(), em, coin, status, startTime, endTime, limit, offset),
                UUID.randomUUID().toString());
    }

    /** LOCAL ops: credit virtual sub Spot for smoke/hisrec. */
    @PostMapping({"/ops/sub-account/deposit", "/ops/capital/deposit/sub"})
    public ApiResponse<Map<String, Object>> opsSubDeposit(
            @AuthenticationPrincipal UserPrincipal principal, @RequestBody SubDepositRequest body) {
        if (body == null) {
            throw new BusinessException("BODY_REQUIRED", "request body required", HttpStatus.BAD_REQUEST);
        }
        return ApiResponse.ok(
                subAccountService.opsDeposit(
                        principal.userId(), body.email(), body.asset(), body.amount(), body.idempotencyKey()),
                UUID.randomUUID().toString());
    }

    public record VirtualSubRequest(String subAccountString) {}

    public record SubDepositRequest(String email, String asset, BigDecimal amount, String idempotencyKey) {}

    public record UniversalTransferRequest(
            String fromEmail,
            String toEmail,
            String fromAccountType,
            String toAccountType,
            String asset,
            BigDecimal amount,
            String clientTranId) {}

    public record FreezeRequest(String email, Boolean freeze) {}

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) {
            return a;
        }
        return b;
    }
}
