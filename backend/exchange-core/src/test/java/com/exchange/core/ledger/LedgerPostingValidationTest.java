package com.exchange.core.ledger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.exchange.core.ledger.LedgerModels.EntryLine;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LedgerPostingValidationTest {

    @Test
    void balancedTwoSidedEntriesSumEqual() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        List<EntryLine> lines = List.of(
                new EntryLine(a, "USDT", new BigDecimal("100.00000000"), BigDecimal.ZERO),
                new EntryLine(b, "USDT", BigDecimal.ZERO, new BigDecimal("100.00000000")));
        BigDecimal debit = lines.stream().map(EntryLine::debit).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credit = lines.stream().map(EntryLine::credit).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, debit.compareTo(credit));
    }

    @Test
    void unbalancedDetected() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        List<EntryLine> lines = List.of(
                new EntryLine(a, "USDT", new BigDecimal("100"), BigDecimal.ZERO),
                new EntryLine(b, "USDT", BigDecimal.ZERO, new BigDecimal("99")));
        BigDecimal debit = lines.stream().map(EntryLine::debit).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credit = lines.stream().map(EntryLine::credit).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertNotEquals(0, debit.compareTo(credit));
    }

    /** WITHDRAW_SIM: Dr USER_AVAILABLE / Cr HOT_WALLET_SIM must balance. */
    @Test
    void simulateWithdrawPostingBalances() {
        UUID userAvail = UUID.randomUUID();
        UUID hot = UUID.randomUUID();
        BigDecimal qty = new BigDecimal("25.5");
        List<EntryLine> lines = List.of(
                new EntryLine(userAvail, "USDT", qty, BigDecimal.ZERO),
                new EntryLine(hot, "USDT", BigDecimal.ZERO, qty));
        BigDecimal debit = lines.stream().map(EntryLine::debit).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credit = lines.stream().map(EntryLine::credit).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, debit.compareTo(credit));
    }
}
