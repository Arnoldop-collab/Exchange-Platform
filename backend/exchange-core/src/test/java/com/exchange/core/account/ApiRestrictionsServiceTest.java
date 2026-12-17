package com.exchange.core.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.exchange.core.identity.apikey.ApiKeyRecord;
import com.exchange.core.identity.apikey.ApiKeyService;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

class ApiRestrictionsServiceTest {

    @Test
    void jwtSessionDefaultsEnableSpotTrading() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), org.mockito.ArgumentMatchers.<ResultSetExtractor<OffsetDateTime>>any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(OffsetDateTime.parse("2026-01-01T00:00:00Z"));
        ApiRestrictionsService svc = new ApiRestrictionsService(jdbc, mock(ApiKeyService.class));
        Map<String, Object> m = svc.restrictions(UUID.randomUUID(), null);
        assertTrue((Boolean) m.get("enableReading"));
        assertTrue((Boolean) m.get("enableSpotAndMarginTrading"));
        assertFalse((Boolean) m.get("enableFutures"));
        assertFalse((Boolean) m.get("enableWithdrawals"));
        assertFalse((Boolean) m.get("ipRestrict"));
    }

    @Test
    void apiKeyReadOnlyDisablesTrading() {
        UUID userId = UUID.randomUUID();
        ApiKeyRecord key = new ApiKeyRecord(
                UUID.randomUUID(),
                userId,
                "ak",
                "sec",
                "lab",
                "READ",
                "ACTIVE",
                "127.0.0.1",
                OffsetDateTime.parse("2026-01-02T00:00:00Z"),
                null,
                null);
        ApiKeyService keys = mock(ApiKeyService.class);
        when(keys.findActiveByApiKey("ak")).thenReturn(key);
        ApiRestrictionsService svc = new ApiRestrictionsService(mock(JdbcTemplate.class), keys);
        Map<String, Object> m = svc.restrictions(userId, "ak");
        assertTrue((Boolean) m.get("enableReading"));
        assertFalse((Boolean) m.get("enableSpotAndMarginTrading"));
        assertTrue((Boolean) m.get("ipRestrict"));
        assertEquals(OffsetDateTime.parse("2026-01-02T00:00:00Z").toInstant().toEpochMilli(), m.get("createTime"));
    }
}
