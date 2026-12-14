package com.exchange.core.ledger.api;

import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.ledger.LedgerModels.LedgerTxResult;
import com.exchange.core.ledger.LedgerModels.ReservationResult;
import com.exchange.core.ledger.service.LedgerService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Temporary internal endpoints for M2 verification of reserve/release/settle.
 * Later consumed by OMS/Clearing in-process; HTTP kept for integration demos.
 */
@RestController
@RequestMapping("/api/v1/ledger")
public class LedgerInternalController {

    private final LedgerService ledgerService;

    public LedgerInternalController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    public record ReserveRequest(
            @NotNull UUID accountId,
            @NotBlank String assetCode,
            @NotNull @DecimalMin("0.00000001") BigDecimal amount,
            @NotBlank String bizType,
            @NotBlank String bizId,
            @NotBlank String idempotencyKey) {}

    public record ReleaseRequest(@NotBlank String idempotencyKey) {}

    public record SettleBuyRequest(
            @NotNull UUID reservationId,
            @NotNull UUID buyerAccountId,
            @NotBlank String baseAsset,
            @NotBlank String quoteAsset,
            @NotNull @DecimalMin("0.00000001") BigDecimal baseQty,
            @NotNull @DecimalMin("0.00000001") BigDecimal quoteCost,
            BigDecimal feeQuote,
            @NotBlank String tradeId) {}

    @PostMapping("/reservations")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<ReservationResult> reserve(@Valid @RequestBody ReserveRequest request) {
        ReservationResult result = ledgerService.reserve(
                request.accountId(),
                request.assetCode().toUpperCase(),
                request.amount(),
                request.bizType(),
                request.bizId(),
                request.idempotencyKey());
        return ApiResponse.ok(result, UUID.randomUUID().toString());
    }

    @PostMapping("/reservations/{id}/release")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<LedgerTxResult> release(
            @PathVariable("id") UUID id, @Valid @RequestBody ReleaseRequest request) {
        return ApiResponse.ok(ledgerService.release(id, request.idempotencyKey()), UUID.randomUUID().toString());
    }

    @PostMapping("/settle/buy")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Map<String, Object>> settleBuy(@Valid @RequestBody SettleBuyRequest request) {
        LedgerTxResult tx = ledgerService.settleBuyFromReservation(
                request.reservationId(),
                request.buyerAccountId(),
                request.baseAsset().toUpperCase(),
                request.quoteAsset().toUpperCase(),
                request.baseQty(),
                request.quoteCost(),
                request.feeQuote(),
                request.tradeId());
        boolean balanced = tx.txId() != null && ledgerService.isTransactionBalanced(tx.txId());
        return ApiResponse.ok(
                Map.of("tx", tx, "balanced", balanced),
                UUID.randomUUID().toString());
    }
}
