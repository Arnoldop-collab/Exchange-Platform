package com.exchange.core.wallet;

import com.exchange.core.common.api.BusinessException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Binance Spot {@code GET /sapi/v1/system/status} (LOCAL in-memory).
 *
 * <p>{@code status=0} normal; {@code status=1} system maintenance.
 */
@Service
public class SystemStatusService {

    private final AtomicInteger status = new AtomicInteger(0);
    private final AtomicReference<String> msg = new AtomicReference<>("normal");

    public Map<String, Object> current() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("status", status.get());
        out.put("msg", msg.get());
        return out;
    }

    /** LOCAL ops: set maintenance mode for smoke / ops drills. */
    public Map<String, Object> set(int statusCode, String message) {
        if (statusCode != 0 && statusCode != 1) {
            throw new BusinessException(
                    "INVALID_STATUS", "status must be 0 (normal) or 1 (maintenance)", HttpStatus.BAD_REQUEST);
        }
        status.set(statusCode);
        msg.set(message == null || message.isBlank() ? (statusCode == 0 ? "normal" : "system_maintenance") : message.trim());
        return current();
    }

    public boolean isNormal() {
        return status.get() == 0;
    }
}
