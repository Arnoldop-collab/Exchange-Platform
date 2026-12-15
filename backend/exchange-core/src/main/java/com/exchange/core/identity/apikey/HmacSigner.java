package com.exchange.core.identity.apikey;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Binance-inspired HMAC-SHA256 signing for LOCAL API keys. */
public final class HmacSigner {

    private HmacSigner() {}

    /**
     * Canonical payload:
     * {@code timestamp + "\\n" + METHOD + "\\n" + pathAndQuery + "\\n" + body}
     */
    public static String payload(String timestamp, String method, String pathAndQuery, String body) {
        return timestamp
                + "\n"
                + method.toUpperCase()
                + "\n"
                + pathAndQuery
                + "\n"
                + (body == null ? "" : body);
    }

    public static String signHex(String secret, String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] raw = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(raw);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC-SHA256 unavailable", e);
        }
    }

    public static boolean equalsConstantTime(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        byte[] left = a.getBytes(StandardCharsets.UTF_8);
        byte[] right = b.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(left, right);
    }
}
