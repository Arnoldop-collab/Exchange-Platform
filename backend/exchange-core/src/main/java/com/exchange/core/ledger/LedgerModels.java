package com.exchange.core.ledger;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class LedgerModels {

    private LedgerModels() {}

    public record BalanceView(String assetCode, BigDecimal available, BigDecimal frozen) {}

    public record ReservationResult(UUID reservationId, String assetCode, BigDecimal amount, boolean reused) {}

    public record LedgerTxResult(UUID txId, String idempotencyKey, boolean reused) {}

    public record EntryLine(UUID ledgerAccountId, String assetCode, BigDecimal debit, BigDecimal credit) {}

    public record PostingRequest(
            String bizType,
            String bizId,
            String idempotencyKey,
            String memo,
            List<EntryLine> entries) {}
}
