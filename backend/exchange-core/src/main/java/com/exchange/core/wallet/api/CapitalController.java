package com.exchange.core.wallet.api;

import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.identity.security.UserPrincipal;
import com.exchange.core.wallet.AccountSnapshotService;
import com.exchange.core.wallet.CapitalConfigService;
import com.exchange.core.wallet.CapitalHistoryService;
import com.exchange.core.wallet.ConvertibleCoinsService;
import com.exchange.core.wallet.DepositCreditApplyService;
import com.exchange.core.wallet.SystemStatusService;
import com.exchange.core.wallet.WithdrawAddressService;
import com.exchange.core.wallet.WithdrawApplyService;
import com.exchange.core.wallet.WithdrawQuotaService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Binance Spot wallet capital + system status projections (LOCAL).
 */
@RestController
@RequestMapping("/api/v1")
public class CapitalController {

    private final CapitalHistoryService capitalHistoryService;
    private final SystemStatusService systemStatusService;
    private final CapitalConfigService capitalConfigService;
    private final AccountSnapshotService accountSnapshotService;
    private final WithdrawAddressService withdrawAddressService;
    private final WithdrawApplyService withdrawApplyService;
    private final WithdrawQuotaService withdrawQuotaService;
    private final DepositCreditApplyService depositCreditApplyService;
    private final ConvertibleCoinsService convertibleCoinsService;
    private final JdbcTemplate jdbc;

    public CapitalController(
            CapitalHistoryService capitalHistoryService,
            SystemStatusService systemStatusService,
            CapitalConfigService capitalConfigService,
            AccountSnapshotService accountSnapshotService,
            WithdrawAddressService withdrawAddressService,
            WithdrawApplyService withdrawApplyService,
            WithdrawQuotaService withdrawQuotaService,
            DepositCreditApplyService depositCreditApplyService,
            ConvertibleCoinsService convertibleCoinsService,
            JdbcTemplate jdbc) {
        this.capitalHistoryService = capitalHistoryService;
        this.systemStatusService = systemStatusService;
        this.capitalConfigService = capitalConfigService;
        this.accountSnapshotService = accountSnapshotService;
        this.withdrawAddressService = withdrawAddressService;
        this.withdrawApplyService = withdrawApplyService;
        this.withdrawQuotaService = withdrawQuotaService;
        this.depositCreditApplyService = depositCreditApplyService;
        this.convertibleCoinsService = convertibleCoinsService;
        this.jdbc = jdbc;
    }

    /** Binance Spot {@code GET /sapi/v1/system/status}. */
    @GetMapping({"/system/status", "/sapi/system/status"})
    public ApiResponse<Map<String, Object>> systemStatus() {
        return ApiResponse.ok(systemStatusService.current(), UUID.randomUUID().toString());
    }

    /** LOCAL ops: toggle maintenance for drills. */
    @PostMapping("/system/status")
    public ApiResponse<Map<String, Object>> setSystemStatus(@RequestBody Map<String, Object> body) {
        int status = body.get("status") instanceof Number n ? n.intValue() : 0;
        String msg = body.get("msg") == null ? null : String.valueOf(body.get("msg"));
        return ApiResponse.ok(systemStatusService.set(status, msg), UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code POST /sapi/v1/capital/deposit/credit-apply}:
     * one-click credit for expired/wrong/waiting-confirm LOCAL arrivals.
     */
    @PostMapping({"/capital/deposit/credit-apply", "/sapi/capital/deposit/credit-apply"})
    public ApiResponse<Map<String, Object>> depositCreditApply(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long depositId,
            @RequestParam(required = false) String txId,
            @RequestBody(required = false) DepositCreditApplyRequest body) {
        UUID accountId = requireSpotAccount(principal.userId());
        Long id = depositId;
        String tx = txId;
        if (body != null) {
            if (id == null) {
                id = body.depositId();
            }
            if (tx == null || tx.isBlank()) {
                tx = body.txId();
            }
        }
        return ApiResponse.ok(
                depositCreditApplyService.creditApply(principal.userId(), accountId, id, tx),
                UUID.randomUUID().toString());
    }

    /** LOCAL ops: seed a deposit arrival (status 0/2/6/7/8; default 8). */
    @PostMapping({"/ops/capital/deposit/arrival", "/capital/deposit/arrival"})
    public ApiResponse<Map<String, Object>> seedDepositArrival(
            @AuthenticationPrincipal UserPrincipal principal, @RequestBody DepositArrivalRequest body) {
        if (body == null) {
            throw new BusinessException("BODY_REQUIRED", "request body required", HttpStatus.BAD_REQUEST);
        }
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                depositCreditApplyService.seedArrival(
                        principal.userId(),
                        accountId,
                        body.coin(),
                        body.amount(),
                        body.txId(),
                        body.status(),
                        body.address(),
                        body.addressTag()),
                UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/capital/deposit/hisrec}. */
    @GetMapping({"/capital/deposit/hisrec", "/capital/deposit/history", "/sapi/capital/deposit/hisrec"})
    public ApiResponse<List<Map<String, Object>>> depositHistory(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String coin,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Long startTime,
            @RequestParam(required = false) Long endTime,
            @RequestParam(defaultValue = "0") int offset,
            @RequestParam(defaultValue = "500") int limit,
            @RequestParam(defaultValue = "false") boolean includeSource,
            @RequestParam(required = false) String txId) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                capitalHistoryService.depositHistory(
                        accountId, coin, status, startTime, endTime, offset, limit, includeSource, txId),
                UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/capital/withdraw/quota}. */
    @GetMapping({"/capital/withdraw/quota", "/sapi/capital/withdraw/quota"})
    public ApiResponse<Map<String, Object>> withdrawQuota(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(withdrawQuotaService.quota(principal.userId()), UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/capital/withdraw/history}. */
    @GetMapping({"/capital/withdraw/history", "/sapi/capital/withdraw/history"})
    public ApiResponse<List<Map<String, Object>>> withdrawHistory(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String coin,
            @RequestParam(required = false) String withdrawOrderId,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Long startTime,
            @RequestParam(required = false) Long endTime,
            @RequestParam(defaultValue = "0") int offset,
            @RequestParam(defaultValue = "500") int limit,
            @RequestParam(required = false) String idList) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                capitalHistoryService.withdrawHistory(
                        accountId, coin, withdrawOrderId, status, startTime, endTime, offset, limit, idList),
                UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/capital/contract/convertible-coins}. */
    @GetMapping({
        "/capital/contract/convertible-coins",
        "/sapi/capital/contract/convertible-coins"
    })
    public ApiResponse<Map<String, Object>> convertibleCoins(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(
                convertibleCoinsService.query(principal.userId()), UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code POST /sapi/v1/capital/contract/convertible-coins}.
     * Switch auto-conversion for USDC/TUSD/USDP (preference only).
     */
    @PostMapping({
        "/capital/contract/convertible-coins",
        "/sapi/capital/contract/convertible-coins"
    })
    public ApiResponse<Map<String, Object>> switchConvertibleCoin(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String coin,
            @RequestParam(required = false) Boolean enable,
            @RequestBody(required = false) ConvertibleCoinRequest body) {
        String c = coin;
        Boolean en = enable;
        if (body != null) {
            if (c == null || c.isBlank()) {
                c = body.coin();
            }
            if (en == null) {
                en = body.enable();
            }
        }
        return ApiResponse.ok(
                convertibleCoinsService.switchCoin(principal.userId(), c, en),
                UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/capital/config/getall}. */
    @GetMapping({"/capital/config/getall", "/sapi/capital/config/getall"})
    public ApiResponse<List<Map<String, Object>>> capitalConfig(
            @AuthenticationPrincipal UserPrincipal principal) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(capitalConfigService.configGetAll(accountId), UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code GET /sapi/v1/capital/deposit/address}.
     * Optional {@code amount} required on Binance for LIGHTNING (LOCAL rejects LIGHTNING).
     */
    @GetMapping({"/capital/deposit/address", "/sapi/capital/deposit/address"})
    public ApiResponse<Map<String, Object>> depositAddress(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam String coin,
            @RequestParam(required = false) String network,
            @RequestParam(required = false) BigDecimal amount) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                capitalConfigService.depositAddress(accountId, coin, network, amount),
                UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code GET /sapi/v1/capital/deposit/address/list}.
     * {@code coin} required; LOCAL {@code ensure=true} synthesizes that coin's address.
     */
    @GetMapping({"/capital/deposit/address/list", "/sapi/capital/deposit/address/list"})
    public ApiResponse<List<Map<String, Object>>> depositAddressList(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String coin,
            @RequestParam(required = false) String network,
            @RequestParam(defaultValue = "false") boolean ensure) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                capitalConfigService.depositAddressList(accountId, coin, network, ensure),
                UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/accountSnapshot} (LOCAL: live SPOT balances). */
    @GetMapping({"/accountSnapshot", "/sapi/accountSnapshot"})
    public ApiResponse<Map<String, Object>> accountSnapshot(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam String type,
            @RequestParam(required = false) Long startTime,
            @RequestParam(required = false) Long endTime,
            @RequestParam(required = false) Integer limit) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                accountSnapshotService.snapshot(accountId, type, startTime, endTime, limit),
                UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code POST /sapi/v1/capital/withdraw/apply} (LOCAL).
     * Requires whitelist; LOCAL network only; never mainnet signing.
     */
    @PostMapping({"/capital/withdraw/apply", "/sapi/capital/withdraw/apply"})
    public ApiResponse<Map<String, Object>> withdrawApply(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String coin,
            @RequestParam(required = false) String address,
            @RequestParam(required = false) BigDecimal amount,
            @RequestParam(required = false) String network,
            @RequestParam(required = false) String addressTag,
            @RequestParam(required = false) String withdrawOrderId,
            @RequestParam(required = false) Integer walletType,
            @RequestParam(required = false) Boolean pendingTopUp,
            @RequestBody(required = false) WithdrawApplyRequest body) {
        UUID accountId = requireSpotAccount(principal.userId());
        String c = coin;
        String addr = address;
        BigDecimal amt = amount;
        String net = network;
        String tag = addressTag;
        String orderId = withdrawOrderId;
        Integer wallet = walletType;
        Boolean pending = pendingTopUp;
        if (body != null) {
            if (c == null || c.isBlank()) {
                c = body.coin();
            }
            if (addr == null || addr.isBlank()) {
                addr = body.address();
            }
            if (amt == null) {
                amt = body.amount();
            }
            if (net == null || net.isBlank()) {
                net = body.network();
            }
            if (tag == null || tag.isBlank()) {
                tag = body.addressTag();
            }
            if (orderId == null || orderId.isBlank()) {
                orderId = body.withdrawOrderId();
            }
            if (wallet == null) {
                wallet = body.walletType();
            }
            if (pending == null) {
                pending = body.pendingTopUp();
            }
        }
        return ApiResponse.ok(
                withdrawApplyService.apply(
                        principal.userId(),
                        accountId,
                        c,
                        addr,
                        amt,
                        net,
                        tag,
                        orderId,
                        wallet,
                        Boolean.TRUE.equals(pending)),
                UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code POST /sapi/v1/capital/withdraw/cancel}: cancel Pending Top-Up (status 7).
     */
    @PostMapping({"/capital/withdraw/cancel", "/sapi/capital/withdraw/cancel"})
    public ApiResponse<Map<String, Object>> withdrawCancel(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String id,
            @RequestBody(required = false) WithdrawCancelRequest body) {
        String wid = id;
        if ((wid == null || wid.isBlank()) && body != null) {
            wid = body.id();
        }
        return ApiResponse.ok(
                withdrawApplyService.cancel(principal.userId(), wid), UUID.randomUUID().toString());
    }

    /**
     * LOCAL ops: update network depositEnable / withdrawEnable / busy / withdrawTag for maintenance drills.
     */
    @PostMapping({"/ops/capital/network/flags", "/capital/network/flags"})
    public ApiResponse<Map<String, Object>> updateNetworkFlags(
            @AuthenticationPrincipal UserPrincipal principal, @RequestBody NetworkFlagsRequest body) {
        if (body == null) {
            throw new BusinessException("BODY_REQUIRED", "request body required", HttpStatus.BAD_REQUEST);
        }
        return ApiResponse.ok(
                capitalConfigService.updateNetworkFlags(
                        body.coin(),
                        body.depositEnable(),
                        body.withdrawEnable(),
                        body.busy(),
                        body.withdrawTag()),
                UUID.randomUUID().toString());
    }

    /** LOCAL ops: update networkList contractAddress / contractAddressUrl. */
    @PostMapping({"/ops/capital/network/contract", "/capital/network/contract"})
    public ApiResponse<Map<String, Object>> updateNetworkContract(
            @AuthenticationPrincipal UserPrincipal principal, @RequestBody NetworkContractRequest body) {
        if (body == null) {
            throw new BusinessException("BODY_REQUIRED", "request body required", HttpStatus.BAD_REQUEST);
        }
        return ApiResponse.ok(
                capitalConfigService.updateNetworkContract(
                        body.coin(), body.contractAddress(), body.contractAddressUrl()),
                UUID.randomUUID().toString());
    }

    /** LOCAL ops: update networkList specialTips / specialWithdrawTips. */
    @PostMapping({"/ops/capital/network/tips", "/capital/network/tips"})
    public ApiResponse<Map<String, Object>> updateNetworkTips(
            @AuthenticationPrincipal UserPrincipal principal, @RequestBody NetworkTipsRequest body) {
        if (body == null) {
            throw new BusinessException("BODY_REQUIRED", "request body required", HttpStatus.BAD_REQUEST);
        }
        return ApiResponse.ok(
                capitalConfigService.updateNetworkTips(
                        body.coin(), body.specialTips(), body.specialWithdrawTips()),
                UUID.randomUUID().toString());
    }

    /** LOCAL ops: update networkList name display label. */
    @PostMapping({"/ops/capital/network/name", "/capital/network/name"})
    public ApiResponse<Map<String, Object>> updateNetworkName(
            @AuthenticationPrincipal UserPrincipal principal, @RequestBody NetworkNameRequest body) {
        if (body == null) {
            throw new BusinessException("BODY_REQUIRED", "request body required", HttpStatus.BAD_REQUEST);
        }
        return ApiResponse.ok(
                capitalConfigService.updateNetworkName(body.coin(), body.networkName()),
                UUID.randomUUID().toString());
    }

    /** LOCAL ops: set coin isLegalMoney on getall. */
    @PostMapping({"/ops/capital/asset/legal-money", "/capital/asset/legal-money"})
    public ApiResponse<Map<String, Object>> updateAssetLegalMoney(
            @AuthenticationPrincipal UserPrincipal principal, @RequestBody LegalMoneyRequest body) {
        if (body == null) {
            throw new BusinessException("BODY_REQUIRED", "request body required", HttpStatus.BAD_REQUEST);
        }
        return ApiResponse.ok(
                capitalConfigService.updateAssetLegalMoney(body.coin(), body.isLegalMoney()),
                UUID.randomUUID().toString());
    }

    /** LOCAL ops: complete Pending Top-Up withdraw (status 7 → 6). */
    @PostMapping({"/ops/capital/withdraw/complete", "/capital/withdraw/complete"})
    public ApiResponse<Map<String, Object>> withdrawComplete(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String id,
            @RequestBody(required = false) WithdrawCancelRequest body) {
        String wid = id;
        if ((wid == null || wid.isBlank()) && body != null) {
            wid = body.id();
        }
        return ApiResponse.ok(
                withdrawApplyService.complete(principal.userId(), wid), UUID.randomUUID().toString());
    }

    /** LOCAL ops: reject Pending Top-Up withdraw (status 7 → 3) with fund reverse. */
    @PostMapping({"/ops/capital/withdraw/reject", "/capital/withdraw/reject"})
    public ApiResponse<Map<String, Object>> withdrawReject(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String id,
            @RequestBody(required = false) WithdrawCancelRequest body) {
        String wid = id;
        if ((wid == null || wid.isBlank()) && body != null) {
            wid = body.id();
        }
        return ApiResponse.ok(
                withdrawApplyService.reject(principal.userId(), wid), UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/capital/withdraw/address/list}. */
    @GetMapping({"/capital/withdraw/address/list", "/sapi/capital/withdraw/address/list"})
    public ApiResponse<List<Map<String, Object>>> withdrawAddressList(
            @AuthenticationPrincipal UserPrincipal principal) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(withdrawAddressService.list(accountId), UUID.randomUUID().toString());
    }

    /** LOCAL ops: add withdraw address to whitelist (LOCAL network only). */
    @PostMapping({"/ops/capital/withdraw/address", "/capital/withdraw/address"})
    public ApiResponse<Map<String, Object>> addWithdrawAddress(
            @AuthenticationPrincipal UserPrincipal principal, @RequestBody WithdrawAddressRequest body) {
        if (body == null) {
            throw new BusinessException("BODY_REQUIRED", "request body required", HttpStatus.BAD_REQUEST);
        }
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                withdrawAddressService.add(
                        accountId,
                        body.coin(),
                        body.address(),
                        body.network(),
                        body.addressTag(),
                        body.name(),
                        body.origin(),
                        body.originType()),
                UUID.randomUUID().toString());
    }

    /** LOCAL ops: remove withdraw address from whitelist. */
    @DeleteMapping({"/ops/capital/withdraw/address", "/capital/withdraw/address"})
    public ApiResponse<Map<String, Object>> removeWithdrawAddress(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam String coin,
            @RequestParam String address,
            @RequestParam(required = false) String network,
            @RequestParam(required = false) String addressTag) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                withdrawAddressService.remove(accountId, coin, address, network, addressTag),
                UUID.randomUUID().toString());
    }

    public record WithdrawAddressRequest(
            String coin,
            String address,
            String network,
            String addressTag,
            String name,
            String origin,
            String originType) {}

    public record WithdrawApplyRequest(
            String coin,
            String address,
            BigDecimal amount,
            String network,
            String addressTag,
            String withdrawOrderId,
            Integer walletType,
            Boolean pendingTopUp) {}

    public record WithdrawCancelRequest(String id) {}

    public record NetworkFlagsRequest(
            String coin,
            Boolean depositEnable,
            Boolean withdrawEnable,
            Boolean busy,
            Boolean withdrawTag) {}

    public record NetworkContractRequest(String coin, String contractAddress, String contractAddressUrl) {}

    public record NetworkTipsRequest(String coin, String specialTips, String specialWithdrawTips) {}

    public record NetworkNameRequest(String coin, String networkName) {}

    public record LegalMoneyRequest(String coin, Boolean isLegalMoney) {}

    public record DepositCreditApplyRequest(Long depositId, String txId) {}

    public record ConvertibleCoinRequest(String coin, Boolean enable) {}

    public record DepositArrivalRequest(
            String coin,
            BigDecimal amount,
            String txId,
            Integer status,
            String address,
            String addressTag) {}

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
