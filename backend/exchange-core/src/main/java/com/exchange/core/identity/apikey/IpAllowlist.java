package com.exchange.core.identity.apikey;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Exact-IP allowlist (LOCAL). Empty allowlist = unrestricted (Binance default when unset).
 */
public final class IpAllowlist {

    private IpAllowlist() {}

    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        Set<String> ips = parse(raw);
        return String.join(",", ips);
    }

    public static Set<String> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(IpAllowlist::canonical)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public static boolean allows(String allowlistRaw, String clientIp) {
        Set<String> allowed = parse(allowlistRaw);
        if (allowed.isEmpty()) {
            return true;
        }
        if (clientIp == null || clientIp.isBlank()) {
            return false;
        }
        String canonicalClient = canonical(clientIp.trim());
        return allowed.contains(canonicalClient);
    }

    /** Strip IPv6 zone id; map IPv4-mapped IPv6 to IPv4; lowercase hex. */
    static String canonical(String ip) {
        String s = ip.trim();
        int zone = s.indexOf('%');
        if (zone > 0) {
            s = s.substring(0, zone);
        }
        if (s.startsWith("::ffff:")) {
            s = s.substring("::ffff:".length());
        }
        if (s.contains(":")) {
            return s.toLowerCase(Locale.ROOT);
        }
        return s;
    }
}
