package com.exchange.core.identity.mfa;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Generates Binance-style one-time MFA recovery codes (LOCAL plaintext shown once). */
public final class MfaBackupCodes {

    private static final char[] ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private MfaBackupCodes() {}

    /** @return list of {@code XXXX-XXXX} codes */
    public static List<String> generate(int count) {
        int n = Math.min(Math.max(count, 1), 20);
        List<String> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            out.add(one());
        }
        return List.copyOf(out);
    }

    public static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().toUpperCase(Locale.ROOT).replace("-", "").replace(" ", "");
    }

    /** Canonical display form with hyphen after 4 chars when length is 8. */
    public static String display(String normalized) {
        String n = normalize(normalized);
        if (n.length() == 8) {
            return n.substring(0, 4) + "-" + n.substring(4);
        }
        return n;
    }

    private static String one() {
        char[] buf = new char[8];
        for (int i = 0; i < buf.length; i++) {
            buf[i] = ALPHABET[RANDOM.nextInt(ALPHABET.length)];
        }
        return display(new String(buf));
    }
}
