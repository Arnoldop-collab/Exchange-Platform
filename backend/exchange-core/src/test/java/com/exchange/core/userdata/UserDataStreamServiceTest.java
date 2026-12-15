package com.exchange.core.userdata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.userdata.UserDataStreamService.ListenKeyRecord;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UserDataStreamServiceTest {

    private final UserDataStreamService service = new UserDataStreamService();

    @Test
    void createKeepaliveAndClose() {
        UUID userId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        ListenKeyRecord created = service.create(userId, accountId);
        ListenKeyRecord valid = service.requireValid(created.listenKey());
        assertEquals(accountId, valid.accountId());

        ListenKeyRecord kept = service.keepalive(userId, created.listenKey());
        assertEquals(created.listenKey(), kept.listenKey());

        service.close(userId, created.listenKey());
        BusinessException ex = assertThrows(BusinessException.class, () -> service.requireValid(created.listenKey()));
        assertEquals("LISTENKEY_INVALID", ex.getCode());
    }

    @Test
    void foreignUserCannotKeepalive() {
        UUID owner = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        ListenKeyRecord created = service.create(owner, UUID.randomUUID());
        BusinessException ex =
                assertThrows(BusinessException.class, () -> service.keepalive(other, created.listenKey()));
        assertEquals("LISTENKEY_FORBIDDEN", ex.getCode());
    }
}
