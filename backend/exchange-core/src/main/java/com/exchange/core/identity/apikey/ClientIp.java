package com.exchange.core.identity.apikey;

import jakarta.servlet.http.HttpServletRequest;

/** Resolve client IP; prefer first X-Forwarded-For hop when present (LOCAL/dev proxy). */
public final class ClientIp {

    private ClientIp() {}

    public static String from(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            String first = xff.split(",")[0].trim();
            if (!first.isEmpty()) {
                return IpAllowlist.canonical(first);
            }
        }
        String remote = request.getRemoteAddr();
        return remote == null ? "" : IpAllowlist.canonical(remote);
    }
}
