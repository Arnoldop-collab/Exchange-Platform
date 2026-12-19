package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.exchange.core.common.api.BusinessException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

class WithdrawAddressServiceTest {

    @Test
    void assertWithdrawAllowedSkipsWhenNoWhitelist() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID accountId = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(accountId), eq("USDT")))
                .thenReturn(0);
        WithdrawAddressService svc = new WithdrawAddressService(jdbc, mock(CapitalConfigService.class));
        assertDoesNotThrow(() -> svc.assertWithdrawAllowed(accountId, "USDT", null, null, null));
    }

    @Test
    void assertWithdrawAllowedRequiresAddressWhenWhitelisted() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID accountId = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(accountId), eq("USDT")))
                .thenReturn(1);
        WithdrawAddressService svc = new WithdrawAddressService(jdbc, mock(CapitalConfigService.class));
        assertThrows(
                BusinessException.class,
                () -> svc.assertWithdrawAllowed(accountId, "USDT", null, null, null));
    }

    @Test
    void addRejectsNonLocalNetwork() {
        WithdrawAddressService svc =
                new WithdrawAddressService(mock(JdbcTemplate.class), mock(CapitalConfigService.class));
        assertThrows(
                BusinessException.class,
                () -> svc.add(
                        UUID.randomUUID(),
                        "USDT",
                        "LOCAL-USDT-test",
                        "ETH",
                        "",
                        "label",
                        "",
                        "others"));
    }
}
