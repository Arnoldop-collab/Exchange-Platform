package com.exchange.core.wallet.api;

import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.identity.security.UserPrincipal;
import com.exchange.core.ledger.LedgerModels.LedgerTxResult;
import com.exchange.core.ledger.service.LedgerService;
import com.exchange.core.wallet.CapitalConfigService;
import com.exchange.core.wallet.WithdrawAddressService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/wallet")
public class WalletController {

    private final LedgerService ledgerService;
    private final WithdrawAddressService withdrawAddressService;
    private final CapitalConfigService capitalConfigService;
    private final JdbcTemplate jdbc;

    public WalletController(
            LedgerService ledgerService,
            WithdrawAddressService withdrawAddressService,
            CapitalConfigService capitalConfigService,
            JdbcTemplate jdbc) {
        this.ledgerService = ledgerService;
        this.withdrawAddressService = withdrawAddressService;
        this.capitalConfigService = capitalConfigService;
        this.jdbc = jdbc;
    }

    public record SimulateDepositRequest(
            @NotBlank String assetCode,
            @NotNull @DecimalMin(value = "0.00000001") BigDecimal amount,
            @NotBlank String idempotencyKey) {}

    @PostMapping("/deposits/simulate")
    public ApiResponse<Map<String, Object>> simulateDeposit(
            @AuthenticationPrincipal UserPrincipal principal, @Valid @RequestBody SimulateDepositRequest request) {
        UUID accountId = requireSpotAccount(principal.userId());
        String asset = request.assetCode().toUpperCase();
        capitalConfigService.assertDepositAllowed(asset);
        capitalConfigService.assertAboveDepositDust(asset, request.amount());
        LedgerTxResult tx =
                ledgerService.simulateDeposit(accountId, asset, request.amount(), request.idempotencyKey());
        return ApiResponse.ok(
                Map.of(
                        "txId", tx.txId(),
                        "reused", tx.reused(),
                        "idempotencyKey", tx.idempotencyKey(),
                        "accountId", accountId,
                        "assetCode", asset,
                        "amount", request.amount()),
                UUID.randomUUID().toString());
    }

    public record SimulateWithdrawRequest(
            @NotBlank String assetCode,
            @NotNull @DecimalMin(value = "0.00000001") BigDecimal amount,
            @NotBlank String idempotencyKey,
            String address,
            String network,
            String addressTag) {}

    /** LOCAL simulate withdraw only (no mainnet signing / custody transfer). */
    @PostMapping("/withdrawals/simulate")
    public ApiResponse<Map<String, Object>> simulateWithdraw(
            @AuthenticationPrincipal UserPrincipal principal, @Valid @RequestBody SimulateWithdrawRequest request) {
        UUID accountId = requireSpotAccount(principal.userId());
        String asset = request.assetCode().toUpperCase();
        capitalConfigService.assertWithdrawAmount(asset, request.amount());
        capitalConfigService.assertAddressTag(asset, request.addressTag());
        capitalConfigService.assertAddressFormat(asset, request.address(), request.addressTag());
        // When whitelist exists for the asset, address must match a whiteStatus entry.
        withdrawAddressService.assertWithdrawAllowed(
                accountId, asset, request.address(), request.network(), request.addressTag());
        LedgerTxResult tx =
                ledgerService.simulateWithdraw(accountId, asset, request.amount(), request.idempotencyKey());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("txId", tx.txId());
        body.put("reused", tx.reused());
        body.put("idempotencyKey", tx.idempotencyKey());
        body.put("accountId", accountId);
        body.put("assetCode", asset);
        body.put("amount", request.amount());
        body.put("mode", "LOCAL_SIM");
        if (request.address() != null && !request.address().isBlank()) {
            body.put("address", request.address().trim());
        }
        return ApiResponse.ok(body, UUID.randomUUID().toString());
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
