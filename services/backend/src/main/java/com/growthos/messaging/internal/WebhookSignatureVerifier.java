package com.growthos.messaging.internal;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Constant-time HMAC-SHA256 verifier for Meta X-Hub-Signature-256 headers.
 */
final class WebhookSignatureVerifier {

    private static final String PREFIX = "sha256=";

    private WebhookSignatureVerifier() {
    }

    static boolean verifyHmacSha256(byte[] rawBody, String signatureHeader, String appSecret) {
        if (rawBody == null || signatureHeader == null || appSecret == null || appSecret.isBlank()) {
            return false;
        }
        String trimmed = signatureHeader.trim();
        if (!trimmed.startsWith(PREFIX)) {
            return false;
        }
        String expectedHex = computeSignatureHex(rawBody, appSecret);
        String providedHex = trimmed.substring(PREFIX.length()).toLowerCase();
        return MessageDigest.isEqual(
                expectedHex.getBytes(StandardCharsets.UTF_8),
                providedHex.getBytes(StandardCharsets.UTF_8)
        );
    }

    static String computeSignatureHex(byte[] rawBody, String appSecret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(appSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(rawBody);
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("HMAC-SHA256 calculation failed.", ex);
        }
    }

    static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8)
        );
    }
}
