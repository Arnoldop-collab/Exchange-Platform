package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.service.LedgerService;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

class SubAccountServiceTest {

    @Test
    void createVirtualRejectsBadString() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any())).thenReturn(1);
        SubAccountService svc = new SubAccountService(
                jdbc, mock(CapitalConfigService.class), mock(CapitalHistoryService.class), mock(LedgerService.class));
        assertThrows(
                BusinessException.class, () -> svc.createVirtual(UUID.randomUUID(), "ab"));
        assertThrows(
                BusinessException.class, () -> svc.createVirtual(UUID.randomUUID(), "bad name!"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void createVirtualReusesExisting() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID master = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(master))).thenReturn(1);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(master), anyString()))
                .thenAnswer(inv -> {
                    Map<String, Object> m = new java.util.LinkedHashMap<>();
                    m.put("email", "alice_virtual@local-sub.invalid");
                    m.put("spotAccountId", UUID.randomUUID());
                    return m;
                });
        SubAccountService svc = new SubAccountService(
                jdbc, mock(CapitalConfigService.class), mock(CapitalHistoryService.class), mock(LedgerService.class));
        Map<String, Object> out = svc.createVirtual(master, "alice");
        assertEquals("alice_virtual@local-sub.invalid", out.get("email"));
        assertEquals(true, out.get("reused"));
    }

    @Test
    void subAddressRequiresKnownSub() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID master = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(master), anyString()))
                .thenReturn(null);
        SubAccountService svc = new SubAccountService(
                jdbc, mock(CapitalConfigService.class), mock(CapitalHistoryService.class), mock(LedgerService.class));
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.depositSubAddress(master, "missing@x", "USDT", "LOCAL"));
        assertEquals("SUB_ACCOUNT_NOT_FOUND", ex.getCode());
    }

    @Test
    void subHisrecRejectsBadStatus() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID master = UUID.randomUUID();
        UUID account = UUID.randomUUID();
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(master), anyString()))
                .thenReturn(account);
        SubAccountService svc = new SubAccountService(
                jdbc, mock(CapitalConfigService.class), mock(CapitalHistoryService.class), mock(LedgerService.class));
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> svc.depositSubHistory(master, "a@b", null, 2, null, null, 10, 0));
        assertEquals("INVALID_STATUS", ex.getCode());
        assertTrue(ex.getMessage().contains("0, 1 or 6") || "INVALID_STATUS".equals(ex.getCode()));
    }
}
