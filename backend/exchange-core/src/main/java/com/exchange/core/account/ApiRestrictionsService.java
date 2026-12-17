package com.exchange.core.account;

import com.exchange.core.identity.apikey.ApiKeyRecord;
import com.exchange.core.identity.apikey.ApiKeyService;
import com.exchange.core.identity.apikey.IpAllowlist;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Binance Spot {@code GET /sapi/v1/account/apiRestrictions} (LOCAL projection).
 *
 * <p>When authenticated via API key, permissions reflect that key; JWT sessions use account defaults.
 */
@Service
public class ApiRestrictionsService {

    private final JdbcTemplate jdbc;
    private final ApiKeyService apiKeyService;

    public ApiRestrictionsService(JdbcTemplate jdbc, ApiKeyService apiKeyService) {
        this.jdbc = jdbc;
        this.apiKeyService = apiKeyService;
    }

    public Map<String, Object> restrictions(UUID userId, String apiKeyHeader) {
        ApiKeyRecord key = null;
        if (apiKeyHeader != null && !apiKeyHeader.isBlank()) {
            key = apiKeyService.findActiveByApiKey(apiKeyHeader.trim());
            if (key != null && !key.userId().equals(userId)) {
                key = null;
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        boolean ipRestrict = key != null && key.ipAllowlist() != null && !key.ipAllowlist().isBlank();
        out.put("ipRestrict", ipRestrict);
        out.put("createTime", createTimeMs(userId, key));
        // Real withdraw remains disabled by project policy.
        out.put("enableWithdrawals", false);
        out.put("enableInternalTransfer", false);
        out.put("permitsUniversalTransfer", false);
        out.put("enableVanillaOptions", false);
        boolean reading = key == null || key.canRead();
        boolean trading = key == null || key.canTrade();
        out.put("enableReading", reading);
        out.put("enableFutures", false);
        out.put("enableMargin", false);
        out.put("enableSpotAndMarginTrading", trading);
        out.put("tradingAuthorityExpirationTime", 0);
        out.put("enablePortfolioMarginTrading", false);
        if (ipRestrict) {
            out.put("ipRestrictList", IpAllowlist.normalize(key.ipAllowlist()));
        }
        return out;
    }

    private long createTimeMs(UUID userId, ApiKeyRecord key) {
        if (key != null && key.createdAt() != null) {
            return key.createdAt().toInstant().toEpochMilli();
        }
        OffsetDateTime created = jdbc.query(
                "SELECT created_at FROM users WHERE id = ?",
                rs -> rs.next() ? rs.getObject("created_at", OffsetDateTime.class) : null,
                userId);
        return created == null ? System.currentTimeMillis() : created.toInstant().toEpochMilli();
    }
}
