package com.growthos.messaging.internal;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class WebhookSignatureVerifierTest {

    @Test
    void verifiesValidHmacSha256Signature() {
        byte[] body = "{\"object\":\"whatsapp_business_account\"}".getBytes(StandardCharsets.UTF_8);
        String secret = "test-app-secret-value";
        String sig = "sha256=" + WebhookSignatureVerifier.computeSignatureHex(body, secret);

        assertThat(WebhookSignatureVerifier.verifyHmacSha256(body, sig, secret)).isTrue();
    }

    @Test
    void rejectsTamperedBodyWrongSecretAndMissingPrefix() {
        byte[] original = "{\"body\":\"hello\"}".getBytes(StandardCharsets.UTF_8);
        byte[] tampered = "{\"body\":\"hacked\"}".getBytes(StandardCharsets.UTF_8);
        String secret = "secret-one";
        String sig = "sha256=" + WebhookSignatureVerifier.computeSignatureHex(original, secret);

        assertThat(WebhookSignatureVerifier.verifyHmacSha256(tampered, sig, secret)).isFalse();
        assertThat(WebhookSignatureVerifier.verifyHmacSha256(original, sig, "wrong-secret")).isFalse();
        assertThat(WebhookSignatureVerifier.verifyHmacSha256(original, sig.replace("sha256=", ""), secret)).isFalse();
        assertThat(WebhookSignatureVerifier.verifyHmacSha256(original, null, secret)).isFalse();
    }
}
