package com.exchange.core.wallet.api;

import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.identity.security.UserPrincipal;
import com.exchange.core.ledger.LedgerModels.LedgerTxResult;
import com.exchange.core.ledger.service.LedgerService;
import com.exchange.core.wallet.CapitalConfigService;
import com.exchange.core.wallet.api.WalletController.SimulateWithdrawRequest;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Binance-catalog alias {@code POST /api/v1/withdrawals/simulate}. */
@RestController
@RequestMapping("/api/v1/withdrawals")
public class WithdrawalsController {

    private final LedgerService ledgerService;
    private final CapitalConfigService capitalConfigService;
    private final JdbcTemplate jdbc;

    public WithdrawalsController(
            LedgerService ledgerService, CapitalConfigService capitalConfigService, JdbcTemplate jdbc) {
        this.ledgerService = ledgerService;
        this.capitalConfigService = capitalConfigService;
        this.jdbc = jdbc;
    }

    @PostMapping("/simulate")
    public ApiResponse<Map<String, Object>> simulate(
            @AuthenticationPrincipal UserPrincipal principal, @Valid @RequestBody SimulateWithdrawRequest request) {
        UUID accountId = jdbc.query(
                "SELECT id FROM accounts WHERE user_id=? AND account_type='SPOT' AND mode='LOCAL' AND status='ACTIVE'",
                rs -> rs.next() ? (UUID) rs.getObject(1) : null,
                principal.userId());
        if (accountId == null) {
            throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.NOT_FOUND);
        }
        String asset = request.assetCode().toUpperCase();
        capitalConfigService.assertWithdrawAmount(asset, request.amount());
        capitalConfigService.assertAddressTag(asset, request.addressTag());
        capitalConfigService.assertAddressFormat(asset, request.address(), request.addressTag());
        LedgerTxResult tx = ledgerService.simulateWithdraw(
                accountId, asset, request.amount(), request.idempotencyKey());
        return ApiResponse.ok(
                Map.of(
                        "txId", tx.txId(),
                        "reused", tx.reused(),
                        "idempotencyKey", tx.idempotencyKey(),
                        "accountId", accountId,
                        "assetCode", request.assetCode().toUpperCase(),
                        "amount", request.amount(),
                        "mode", "LOCAL_SIM"),
                UUID.randomUUID().toString());
    }
}
