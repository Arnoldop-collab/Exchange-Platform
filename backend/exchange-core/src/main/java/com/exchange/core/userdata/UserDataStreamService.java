package com.exchange.core.userdata;

import com.exchange.core.common.api.BusinessException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * LOCAL listenKey registry (Binance Spot userDataStream style). In-memory TTL; not durable across restarts.
 */
@Service
public class UserDataStreamService {

    public static final Duration TTL = Duration.ofMinutes(60);

    public record ListenKeyRecord(String listenKey, UUID userId, UUID accountId, Instant expiresAt) {
        boolean expired(Instant now) {
            return !expiresAt.isAfter(now);
        }
    }

    private final Map<String, ListenKeyRecord> keys = new ConcurrentHashMap<>();

    public ListenKeyRecord create(UUID userId, UUID accountId) {
        purgeExpired();
        String listenKey = UUID.randomUUID().toString().replace("-", "");
        ListenKeyRecord rec = new ListenKeyRecord(listenKey, userId, accountId, Instant.now().plus(TTL));
        keys.put(listenKey, rec);
        return rec;
    }

    public ListenKeyRecord keepalive(UUID userId, String listenKey) {
        ListenKeyRecord rec = requireOwned(userId, listenKey);
        ListenKeyRecord refreshed = new ListenKeyRecord(rec.listenKey(), rec.userId(), rec.accountId(), Instant.now().plus(TTL));
        keys.put(listenKey, refreshed);
        return refreshed;
    }

    public void close(UUID userId, String listenKey) {
        ListenKeyRecord rec = keys.get(listenKey);
        if (rec == null || rec.expired(Instant.now())) {
            keys.remove(listenKey);
            return;
        }
        if (!rec.userId().equals(userId)) {
            throw new BusinessException("LISTENKEY_FORBIDDEN", "listenKey does not belong to user", HttpStatus.FORBIDDEN);
        }
        keys.remove(listenKey);
    }

    public ListenKeyRecord requireValid(String listenKey) {
        purgeExpired();
        ListenKeyRecord rec = keys.get(listenKey);
        if (rec == null || rec.expired(Instant.now())) {
            keys.remove(listenKey);
            throw new BusinessException("LISTENKEY_INVALID", "listenKey invalid or expired", HttpStatus.UNAUTHORIZED);
        }
        return rec;
    }

    private ListenKeyRecord requireOwned(UUID userId, String listenKey) {
        ListenKeyRecord rec = requireValid(listenKey);
        if (!rec.userId().equals(userId)) {
            throw new BusinessException("LISTENKEY_FORBIDDEN", "listenKey does not belong to user", HttpStatus.FORBIDDEN);
        }
        return rec;
    }

    private void purgeExpired() {
        Instant now = Instant.now();
        keys.entrySet().removeIf(e -> e.getValue().expired(now));
    }
}
