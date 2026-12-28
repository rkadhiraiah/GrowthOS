package com.growthos.messaging.internal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MockWhatsAppAdapterTest {

    private final MockWhatsAppAdapter adapter = new MockWhatsAppAdapter();

    @Test
    void sendsMockMessageAndReturnsProviderId() {
        var res = adapter.sendMessage(new WhatsAppAdapter.SendCommand(
                "v22.0", "123", null, "+919876543210", "TEXT", "Hello", null, null, "k1"
        ));
        assertThat(res.success()).isTrue();
        assertThat(res.providerMessageId()).startsWith("wamid.mock.");
    }

    @Test
    void simulatesRetryableAndPermanentProviderFailures() {
        var retryable = adapter.sendMessage(new WhatsAppAdapter.SendCommand(
                "v22.0", "123", null, "+919876543210", "TEXT", "[SIMULATE_RETRYABLE_ERROR]", null, null, "k2"
        ));
        assertThat(retryable.success()).isFalse();
        assertThat(retryable.retryable()).isTrue();
        assertThat(retryable.errorCode()).isEqualTo("MOCK_503");

        var permanent = adapter.sendMessage(new WhatsAppAdapter.SendCommand(
                "v22.0", "123", null, "+919876543210", "TEXT", "[SIMULATE_PERMANENT_ERROR]", null, null, "k3"
        ));
        assertThat(permanent.success()).isFalse();
        assertThat(permanent.retryable()).isFalse();
        assertThat(permanent.errorCode()).isEqualTo("MOCK_400");
    }
}
