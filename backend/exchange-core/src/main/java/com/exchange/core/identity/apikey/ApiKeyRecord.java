package com.exchange.core.identity.apikey;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public record ApiKeyRecord(
        UUID id,
        UUID userId,
        String apiKey,
        String apiSecret,
        String label,
        String permissions,
        String status,
        String ipAllowlist,
        OffsetDateTime createdAt,
        OffsetDateTime revokedAt,
        OffsetDateTime lastUsedAt) {

    public Set<String> permissionSet() {
        if (permissions == null || permissions.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(permissions.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(String::toUpperCase)
                .collect(Collectors.toUnmodifiableSet());
    }

    public boolean canTrade() {
        return permissionSet().contains("TRADE");
    }

    public boolean canRead() {
        return permissionSet().contains("READ") || canTrade();
    }
}
