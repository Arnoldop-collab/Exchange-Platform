package com.exchange.core.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.exchange.core.common.api.BusinessException;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SystemStatusServiceTest {

    @Test
    void defaultsNormal() {
        SystemStatusService svc = new SystemStatusService();
        Map<String, Object> cur = svc.current();
        assertEquals(0, cur.get("status"));
        assertEquals("normal", cur.get("msg"));
        assertTrue(svc.isNormal());
    }

    @Test
    void maintenanceToggle() {
        SystemStatusService svc = new SystemStatusService();
        Map<String, Object> m = svc.set(1, "system_maintenance");
        assertEquals(1, m.get("status"));
        assertFalse(svc.isNormal());
        svc.set(0, null);
        assertTrue(svc.isNormal());
        assertEquals("normal", svc.current().get("msg"));
    }

    @Test
    void rejectsInvalidStatus() {
        SystemStatusService svc = new SystemStatusService();
        assertThrows(BusinessException.class, () -> svc.set(2, "x"));
    }
}
