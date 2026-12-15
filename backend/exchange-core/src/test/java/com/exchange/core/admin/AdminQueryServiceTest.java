package com.exchange.core.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.exchange.core.common.api.BusinessException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

@ExtendWith(MockitoExtension.class)
class AdminQueryServiceTest {

    @Mock
    JdbcTemplate jdbc;

    @Test
    void cannotDisableSelf() {
        AdminQueryService svc = new AdminQueryService(jdbc);
        UUID id = UUID.randomUUID();
        BusinessException ex =
                assertThrows(BusinessException.class, () -> svc.updateUserStatus(id, id, "DISABLED"));
        assertEquals("CANNOT_DISABLE_SELF", ex.getCode());
    }

    @Test
    void updatesStatusAndAudits() {
        AdminQueryService svc = new AdminQueryService(jdbc);
        UUID actor = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        when(jdbc.update(anyString(), eq("DISABLED"), eq(target))).thenReturn(1);
        when(jdbc.update(anyString(), any(), any(), any(), any(), any())).thenReturn(1);
        var out = svc.updateUserStatus(actor, target, "DISABLED");
        assertEquals("DISABLED", out.get("status"));
        verify(jdbc).update(anyString(), eq("DISABLED"), eq(target));
    }
}
