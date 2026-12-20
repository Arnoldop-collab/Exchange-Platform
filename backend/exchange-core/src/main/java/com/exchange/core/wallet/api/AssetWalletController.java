package com.exchange.core.wallet.api;

import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.identity.security.UserPrincipal;
import com.exchange.core.wallet.AssetDividendService;
import com.exchange.core.wallet.AssetTransferService;
import com.exchange.core.wallet.AssetWalletService;
import com.exchange.core.wallet.CloudMiningLedgerService;
import com.exchange.core.wallet.ConvertTransferService;
import com.exchange.core.wallet.CustodyTransferService;
import com.exchange.core.wallet.DustService;
import com.exchange.core.wallet.WalletBalanceService;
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

/** Binance Spot asset wallet endpoints (tradeFee / assetDetail / dust / transfer / dividend). */
@RestController
@RequestMapping("/api/v1")
public class AssetWalletController {

    private final AssetWalletService assetWalletService;
    private final DustService dustService;
    private final AssetTransferService assetTransferService;
    private final AssetDividendService assetDividendService;
    private final CloudMiningLedgerService cloudMiningLedgerService;
    private final ConvertTransferService convertTransferService;
    private final CustodyTransferService custodyTransferService;
    private final WalletBalanceService walletBalanceService;
    private final JdbcTemplate jdbc;

    public AssetWalletController(
            AssetWalletService assetWalletService,
            DustService dustService,
            AssetTransferService assetTransferService,
            AssetDividendService assetDividendService,
            CloudMiningLedgerService cloudMiningLedgerService,
            ConvertTransferService convertTransferService,
            CustodyTransferService custodyTransferService,
            WalletBalanceService walletBalanceService,
            JdbcTemplate jdbc) {
        this.assetWalletService = assetWalletService;
        this.dustService = dustService;
        this.assetTransferService = assetTransferService;
        this.assetDividendService = assetDividendService;
        this.cloudMiningLedgerService = cloudMiningLedgerService;
        this.convertTransferService = convertTransferService;
        this.custodyTransferService = custodyTransferService;
        this.walletBalanceService = walletBalanceService;
        this.jdbc = jdbc;
    }

    /**
     * Binance Spot {@code GET /sapi/v1/asset/wallet/balance}.
     * LOCAL: Spot + Funding wallets; {@code balance} is quote-notional (BTC/USDT).
     */
    @GetMapping({"/asset/wallet/balance", "/sapi/asset/wallet/balance"})
    public ApiResponse<List<Map<String, Object>>> walletBalance(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String quoteAsset,
            @RequestParam(required = false) Boolean needBalanceDetail) {
        return ApiResponse.ok(
                walletBalanceService.balances(
                        principal.userId(), quoteAsset, Boolean.TRUE.equals(needBalanceDetail)),
                UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/asset/tradeFee}. */
    @GetMapping({"/asset/tradeFee", "/sapi/asset/tradeFee"})
    public ApiResponse<List<Map<String, Object>>> tradeFee(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String symbol) {
        return ApiResponse.ok(
                assetWalletService.tradeFee(principal.userId(), symbol), UUID.randomUUID().toString());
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
    public ApiResponse<Map<String, Object>> dustBtc(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String accountType) {
        String normalized = DustService.normalizeAccountType(accountType);
        UUID accountId = requireWalletAccount(principal.userId(), normalized);
        return ApiResponse.ok(dustService.dustBtc(accountId, normalized), UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code POST /sapi/v1/asset/dust}.
     * Accepts repeated {@code asset} query params and/or JSON body {@code {"asset":[...]}}.
     * Optional {@code accountType}=SPOT|FUNDING (MARGIN deferred).
     */
    @PostMapping({"/asset/dust", "/sapi/asset/dust"})
    public ApiResponse<Map<String, Object>> dust(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) List<String> asset,
            @RequestParam(required = false) String idempotencyKey,
            @RequestParam(required = false) String accountType,
            @RequestBody(required = false) DustRequest body) {
        List<String> assets = asset;
        String key = idempotencyKey;
        String type = accountType;
        if (body != null) {
            if ((assets == null || assets.isEmpty()) && body.asset() != null) {
                assets = body.asset();
            }
            if ((key == null || key.isBlank()) && body.idempotencyKey() != null) {
                key = body.idempotencyKey();
            }
            if ((type == null || type.isBlank()) && body.accountType() != null) {
                type = body.accountType();
            }
        }
        String normalized = DustService.normalizeAccountType(type);
        UUID accountId = requireWalletAccount(principal.userId(), normalized);
        return ApiResponse.ok(
                dustService.dustTransfer(accountId, assets, key, normalized),
                UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code POST /sapi/v1/asset/dust-convert/query-convertible-assets}.
     */
    @PostMapping({
        "/asset/dust-convert/query-convertible-assets",
        "/sapi/asset/dust-convert/query-convertible-assets"
    })
    public ApiResponse<Map<String, Object>> dustConvertQuery(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String targetAsset,
            @RequestParam(required = false) String accountType,
            @RequestBody(required = false) DustConvertQueryRequest body) {
        String target = targetAsset;
        String type = accountType;
        if (body != null) {
            if ((target == null || target.isBlank()) && body.targetAsset() != null) {
                target = body.targetAsset();
            }
            if ((type == null || type.isBlank()) && body.accountType() != null) {
                type = body.accountType();
            }
        }
        String normalized = DustService.normalizeAccountType(type);
        UUID accountId = requireWalletAccount(principal.userId(), normalized);
        return ApiResponse.ok(
                dustService.queryConvertibleAssets(accountId, target, normalized),
                UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code POST /sapi/v1/asset/dust-convert/convert}.
     * LOCAL: settles to BNB only (same ledger as {@code /asset/dust}).
     */
    @PostMapping({"/asset/dust-convert/convert", "/sapi/asset/dust-convert/convert"})
    public ApiResponse<Map<String, Object>> dustConvert(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String asset,
            @RequestParam(required = false) String accountType,
            @RequestParam(required = false) String clientId,
            @RequestParam(required = false) String targetAsset,
            @RequestBody(required = false) DustConvertRequest body) {
        String a = asset;
        String type = accountType;
        String cid = clientId;
        String target = targetAsset;
        if (body != null) {
            if ((a == null || a.isBlank()) && body.asset() != null) {
                a = body.asset();
            }
            if ((type == null || type.isBlank()) && body.accountType() != null) {
                type = body.accountType();
            }
            if ((cid == null || cid.isBlank()) && body.clientId() != null) {
                cid = body.clientId();
            }
            if ((target == null || target.isBlank()) && body.targetAsset() != null) {
                target = body.targetAsset();
            }
        }
        String normalized = DustService.normalizeAccountType(type);
        UUID accountId = requireWalletAccount(principal.userId(), normalized);
        return ApiResponse.ok(
                dustService.dustConvert(accountId, a, normalized, cid, target),
                UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/asset/dribblet}. */
    @GetMapping({"/asset/dribblet", "/sapi/asset/dribblet"})
    public ApiResponse<Map<String, Object>> dribblet(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long startTime,
            @RequestParam(required = false) Long endTime,
            @RequestParam(required = false) String accountType) {
        String normalized = DustService.normalizeAccountType(accountType);
        UUID accountId = requireWalletAccount(principal.userId(), normalized);
        return ApiResponse.ok(
                dustService.dribblet(accountId, startTime, endTime, normalized),
                UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code POST /sapi/v1/asset/transfer}.
     * LOCAL supports {@code MAIN_FUNDING} / {@code FUNDING_MAIN} only.
     */
    @PostMapping({"/asset/transfer", "/sapi/asset/transfer"})
    public ApiResponse<Map<String, Object>> transfer(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String asset,
            @RequestParam(required = false) BigDecimal amount,
            @RequestParam(required = false) String idempotencyKey,
            @RequestBody(required = false) TransferRequest body) {
        String t = type;
        String a = asset;
        BigDecimal amt = amount;
        String key = idempotencyKey;
        if (body != null) {
            if (t == null || t.isBlank()) {
                t = body.type();
            }
            if (a == null || a.isBlank()) {
                a = body.asset();
            }
            if (amt == null) {
                amt = body.amount();
            }
            if (key == null || key.isBlank()) {
                key = body.idempotencyKey();
            }
        }
        return ApiResponse.ok(
                assetTransferService.transfer(principal.userId(), t, a, amt, key),
                UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/asset/transfer}. */
    @GetMapping({"/asset/transfer", "/sapi/asset/transfer"})
    public ApiResponse<Map<String, Object>> transferHistory(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam String type,
            @RequestParam(required = false) Long startTime,
            @RequestParam(required = false) Long endTime,
            @RequestParam(required = false) Integer current,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(
                assetTransferService.transferHistory(
                        principal.userId(), type, startTime, endTime, current, size),
                UUID.randomUUID().toString());
    }

    /** Binance Spot {@code POST /sapi/v1/asset/get-funding-asset}. */
    @PostMapping({
        "/asset/get-funding-asset",
        "/sapi/asset/get-funding-asset",
        "/asset/getFundingAsset",
        "/sapi/asset/getFundingAsset"
    })
    public ApiResponse<List<Map<String, Object>>> getFundingAsset(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String asset,
            @RequestParam(required = false) Boolean needBtcValuation,
            @RequestBody(required = false) GetFundingAssetRequest body) {
        String filter = asset;
        boolean valuation = Boolean.TRUE.equals(needBtcValuation);
        if (body != null) {
            if ((filter == null || filter.isBlank()) && body.asset() != null) {
                filter = body.asset();
            }
            if (needBtcValuation == null && body.needBtcValuation() != null) {
                valuation = Boolean.TRUE.equals(body.needBtcValuation());
            }
        }
        return ApiResponse.ok(
                assetTransferService.getFundingAsset(principal.userId(), filter, valuation),
                UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/asset/assetDividend}. */
    @GetMapping({"/asset/assetDividend", "/sapi/asset/assetDividend"})
    public ApiResponse<Map<String, Object>> assetDividend(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String asset,
            @RequestParam(required = false) Long startTime,
            @RequestParam(required = false) Long endTime,
            @RequestParam(required = false) Integer limit) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                assetDividendService.list(accountId, asset, startTime, endTime, limit),
                UUID.randomUUID().toString());
    }

    /**
     * LOCAL ops: credit/clawback asset dividend on caller's SPOT account.
     * Not a mainnet airdrop custody path.
     */
    @PostMapping({"/ops/asset/dividend", "/ops/asset/assetDividend"})
    public ApiResponse<Map<String, Object>> opsDividend(
            @AuthenticationPrincipal UserPrincipal principal, @RequestBody DividendRequest body) {
        if (body == null) {
            throw new BusinessException("BODY_REQUIRED", "request body required", HttpStatus.BAD_REQUEST);
        }
        UUID accountId = requireSpotAccount(principal.userId());
        int direction = body.direction() == null ? 1 : body.direction();
        return ApiResponse.ok(
                assetDividendService.apply(
                        principal.userId(),
                        accountId,
                        body.asset(),
                        body.amount(),
                        direction,
                        body.enInfo(),
                        body.idempotencyKey()),
                UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code GET /sapi/v1/asset/ledger-transfer/cloud-mining/queryByPage}.
     * {@code endTime} exclusive; returns SUCCESS payment(248)/refund(249) only.
     */
    @GetMapping({
        "/asset/ledger-transfer/cloud-mining/queryByPage",
        "/sapi/asset/ledger-transfer/cloud-mining/queryByPage"
    })
    public ApiResponse<Map<String, Object>> cloudMiningQuery(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam Long startTime,
            @RequestParam Long endTime,
            @RequestParam(required = false) Long tranId,
            @RequestParam(required = false) String clientTranId,
            @RequestParam(required = false) String asset,
            @RequestParam(required = false) Integer current,
            @RequestParam(required = false) Integer size) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                cloudMiningLedgerService.queryByPage(
                        accountId, startTime, endTime, tranId, clientTranId, asset, current, size),
                UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code POST /sapi/v1/asset/convert-transfer}.
     * LOCAL: USDT↔USDC 1:1; {@code clientTranId} min length 20 (idempotent).
     */
    @PostMapping({"/asset/convert-transfer", "/sapi/asset/convert-transfer"})
    public ApiResponse<Map<String, Object>> convertTransfer(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String clientTranId,
            @RequestParam(required = false) String asset,
            @RequestParam(required = false) BigDecimal amount,
            @RequestParam(required = false) String targetAsset,
            @RequestParam(required = false) String accountType,
            @RequestBody(required = false) ConvertTransferRequest body) {
        String client = clientTranId;
        String from = asset;
        BigDecimal amt = amount;
        String to = targetAsset;
        String acct = accountType;
        if (body != null) {
            if (client == null || client.isBlank()) {
                client = body.clientTranId();
            }
            if (from == null || from.isBlank()) {
                from = body.asset();
            }
            if (amt == null) {
                amt = body.amount();
            }
            if (to == null || to.isBlank()) {
                to = body.targetAsset();
            }
            if (acct == null || acct.isBlank()) {
                acct = body.accountType();
            }
        }
        return ApiResponse.ok(
                convertTransferService.convertTransfer(
                        principal.userId(), client, from, amt, to, acct),
                UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /sapi/v1/asset/convert-transfer/queryByPage}. */
    @GetMapping({
        "/asset/convert-transfer/queryByPage",
        "/sapi/asset/convert-transfer/queryByPage"
    })
    public ApiResponse<Map<String, Object>> convertTransferQuery(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long tranId,
            @RequestParam(required = false) String asset,
            @RequestParam Long startTime,
            @RequestParam Long endTime,
            @RequestParam(required = false) String accountType,
            @RequestParam(required = false) Integer current,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(
                convertTransferService.queryByPage(
                        principal.userId(), tranId, asset, startTime, endTime, accountType, current, size),
                UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code GET /sapi/v1/asset/custody/transfer-history}.
     * Master-style delegation history; {@code email} required.
     */
    @GetMapping({"/asset/custody/transfer-history", "/sapi/asset/custody/transfer-history"})
    public ApiResponse<Map<String, Object>> custodyTransferHistory(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam String email,
            @RequestParam Long startTime,
            @RequestParam Long endTime,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String asset,
            @RequestParam(required = false) Integer current,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(
                custodyTransferService.transferHistory(
                        principal.userId(), email, startTime, endTime, type, asset, current, size),
                UUID.randomUUID().toString());
    }

    /** LOCAL ops: seed custody Delegate/Undelegate (ledger sim). */
    @PostMapping({"/ops/asset/custody/transfer", "/ops/asset/custody/transfer-history"})
    public ApiResponse<Map<String, Object>> opsCustodyTransfer(
            @AuthenticationPrincipal UserPrincipal principal, @RequestBody CustodyTransferRequest body) {
        if (body == null) {
            throw new BusinessException("BODY_REQUIRED", "request body required", HttpStatus.BAD_REQUEST);
        }
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                custodyTransferService.apply(
                        principal.userId(),
                        accountId,
                        body.email(),
                        body.type(),
                        body.asset(),
                        body.amount(),
                        body.clientTranId()),
                UUID.randomUUID().toString());
    }

    /** LOCAL ops: seed Cloud-Mining payment(248) or refund(249). */
    @PostMapping({
        "/ops/asset/ledger-transfer/cloud-mining",
        "/ops/asset/cloud-mining"
    })
    public ApiResponse<Map<String, Object>> opsCloudMining(
            @AuthenticationPrincipal UserPrincipal principal, @RequestBody CloudMiningRequest body) {
        if (body == null) {
            throw new BusinessException("BODY_REQUIRED", "request body required", HttpStatus.BAD_REQUEST);
        }
        if (body.type() == null) {
            throw new BusinessException("TYPE_REQUIRED", "type is required", HttpStatus.BAD_REQUEST);
        }
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                cloudMiningLedgerService.apply(
                        principal.userId(),
                        accountId,
                        body.asset(),
                        body.amount(),
                        body.type(),
                        body.clientTranId()),
                UUID.randomUUID().toString());
    }

    public record DustRequest(List<String> asset, String idempotencyKey, String accountType) {}

    public record DustConvertQueryRequest(String targetAsset, String accountType) {}

    public record DustConvertRequest(String asset, String accountType, String clientId, String targetAsset) {}

    public record GetUserAssetRequest(String asset, Boolean needBtcValuation) {}

    public record TransferRequest(String type, String asset, BigDecimal amount, String idempotencyKey) {}

    public record GetFundingAssetRequest(String asset, Boolean needBtcValuation) {}

    public record DividendRequest(
            String asset, BigDecimal amount, Integer direction, String enInfo, String idempotencyKey) {}

    public record CloudMiningRequest(String asset, BigDecimal amount, Integer type, String clientTranId) {}

    public record ConvertTransferRequest(
            String clientTranId, String asset, BigDecimal amount, String targetAsset, String accountType) {}

    public record CustodyTransferRequest(
            String email, String type, String asset, BigDecimal amount, String clientTranId) {}

    private UUID requireSpotAccount(UUID userId) {
        return requireWalletAccount(userId, "SPOT");
    }

    private UUID requireWalletAccount(UUID userId, String accountType) {
        UUID accountId = jdbc.query(
                """
                SELECT id FROM accounts
                WHERE user_id = ? AND account_type = ? AND mode = 'LOCAL' AND status = 'ACTIVE'
                """,
                rs -> rs.next() ? (UUID) rs.getObject(1) : null,
                userId,
                accountType);
        if (accountId == null) {
            throw new BusinessException(
                    "ACCOUNT_MISSING", accountType + " account missing", HttpStatus.NOT_FOUND);
        }
        return accountId;
    }
}
