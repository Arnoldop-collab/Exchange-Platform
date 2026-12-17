package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.LedgerModels.LedgerTxResult;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

class WithdrawApplyServiceTest {

    @Test
    void toBinanceIdStripsDashes() {
        UUID id = UUID.fromString("7213fea8-e94b-4a55-93d5-07237e5a555b");
        assertEquals("7213fea8e94b4a5593d507237e5a555b", WithdrawApplyService.toBinanceId(id));
    }

    @Test
    void rejectsFundingWalletType() {
        WithdrawApplyService svc = new WithdrawApplyService(
                mock(JdbcTemplate.class), mock(LedgerService.class), mock(WithdrawAddressService.class));
        assertThrows(
                BusinessException.class,
                () -> svc.apply(
                        UUID.randomUUID(),
                        "USDT",
                        "LOCAL-USDT-x",
                        BigDecimal.ONE,
                        "LOCAL",
                        "",
                        "oid",
                        1));
    }

    @Test
    void rejectsWhenWhitelistMissing() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        WithdrawAddressService whitelist = mock(WithdrawAddressService.class);
        UUID accountId = UUID.randomUUID();
        when(whitelist.hasWhitelist(accountId, "USDT")).thenReturn(false);
        WithdrawApplyService svc = new WithdrawApplyService(jdbc, ledger, whitelist);
        assertThrows(
                BusinessException.class,
                () -> svc.apply(
                        accountId, "USDT", "LOCAL-USDT-x", BigDecimal.ONE, "LOCAL", "", "oid", 0));
    }

    @Test
    @SuppressWarnings("unchecked")
    void applyReturnsBinanceId() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LedgerService ledger = mock(LedgerService.class);
        WithdrawAddressService whitelist = mock(WithdrawAddressService.class);
        UUID accountId = UUID.randomUUID();
        UUID txId = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
        when(whitelist.hasWhitelist(accountId, "USDT")).thenReturn(true);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(accountId), eq("wd-1")))
                .thenReturn(null);
        when(ledger.simulateWithdraw(eq(accountId), eq("USDT"), eq(new BigDecimal("2")), eq("wd-1")))
                .thenReturn(new LedgerTxResult(txId, "wd-1", false));
        when(jdbc.update(anyString(), any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(1);

        WithdrawApplyService svc = new WithdrawApplyService(jdbc, ledger, whitelist);
        Map<String, Object> out =
                svc.apply(accountId, "USDT", "LOCAL-USDT-x", new BigDecimal("2"), "LOCAL", "", "wd-1", 0);
        assertEquals("aaaaaaaabbbbccccddddeeeeeeeeeeee", out.get("id"));
        verify(whitelist).assertWithdrawAllowed(accountId, "USDT", "LOCAL-USDT-x", "LOCAL", "");
    }
}
