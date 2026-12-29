package com.growthos.shared.web;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TrustedClientIpResolverTest {

    @Test
    void defaultsToRemoteAddrAndIgnoresAllForwardingHeadersWhenUnconfigured() {
        TrustedClientIpResolver resolver = new TrustedClientIpResolver("");
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("198.51.100.50");
        req.addHeader("X-Forwarded-For", "203.0.113.10");
        req.addHeader("X-Real-IP", "203.0.113.11");
        req.addHeader("Forwarded", "for=203.0.113.12");

        assertThat(resolver.resolve(req)).isEqualTo("198.51.100.50");
    }

    @Test
    void doesNotAutomaticallyTrustPrivateNetworkPeers() {
        TrustedClientIpResolver resolver = new TrustedClientIpResolver("172.28.0.10");
        for (String privateIp : new String[]{"10.0.0.5", "172.16.0.5", "192.168.1.5", "127.0.0.1"}) {
            MockHttpServletRequest req = new MockHttpServletRequest();
            req.setRemoteAddr(privateIp);
            req.addHeader("X-Forwarded-For", "203.0.113.99");
            assertThat(resolver.resolve(req)).isEqualTo(privateIp);
        }
    }

    @Test
    void acceptsSingleValidatedClientIpOnlyFromExplicitlyTrustedProxy() {
        TrustedClientIpResolver resolver = new TrustedClientIpResolver("172.28.0.10, fd00::1/128");

        MockHttpServletRequest clientA = new MockHttpServletRequest();
        clientA.setRemoteAddr("172.28.0.10");
        clientA.addHeader("X-Forwarded-For", "203.0.113.10");

        MockHttpServletRequest clientB = new MockHttpServletRequest();
        clientB.setRemoteAddr("172.28.0.10");
        clientB.addHeader("X-Forwarded-For", "203.0.113.20");

        MockHttpServletRequest ipv6Client = new MockHttpServletRequest();
        ipv6Client.setRemoteAddr("fd00::1");
        ipv6Client.addHeader("X-Forwarded-For", "2001:0db8:0000:0000::1");

        assertThat(resolver.resolve(clientA)).isEqualTo("203.0.113.10");
        assertThat(resolver.resolve(clientB)).isEqualTo("203.0.113.20");
        assertThat(resolver.resolve(ipv6Client)).isEqualTo("2001:db8:0:0:0:0:0:1");
    }

    @Test
    void canonicalizesIpv4MappedIpv6AddressesToPreventBucketSplitting() {
        TrustedClientIpResolver resolver = new TrustedClientIpResolver("172.28.0.10");
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("172.28.0.10");
        req.addHeader("X-Forwarded-For", "::ffff:203.0.113.10");

        assertThat(resolver.resolve(req)).isEqualTo("203.0.113.10");
    }

    @Test
    void rejectsMalformedMultiValueOrDuplicateForwardedHeaders() {
        TrustedClientIpResolver resolver = new TrustedClientIpResolver("172.28.0.10");
        String[] invalidValues = {
                "203.0.113.1, 198.51.100.2",
                "evil.example.com",
                "999.0.0.1",
                "010.0.0.1",
                "203.0.113.1:8080",
                "not-an-ip",
                "   "
        };
        for (String bad : invalidValues) {
            MockHttpServletRequest req = new MockHttpServletRequest();
            req.setRemoteAddr("172.28.0.10");
            req.addHeader("X-Forwarded-For", bad);
            assertThat(resolver.resolve(req)).isEqualTo("172.28.0.10");
        }

        // Duplicate X-Forwarded-For header lines must fall back to proxy peer IP
        MockHttpServletRequest dupReq = new MockHttpServletRequest();
        dupReq.setRemoteAddr("172.28.0.10");
        dupReq.addHeader("X-Forwarded-For", "203.0.113.1");
        dupReq.addHeader("X-Forwarded-For", "203.0.113.2");
        assertThat(resolver.resolve(dupReq)).isEqualTo("172.28.0.10");

        // X-Real-IP and Forwarded alone are ignored even from trusted proxy
        MockHttpServletRequest altHeaderReq = new MockHttpServletRequest();
        altHeaderReq.setRemoteAddr("172.28.0.10");
        altHeaderReq.addHeader("X-Real-IP", "203.0.113.30");
        altHeaderReq.addHeader("Forwarded", "for=203.0.113.31");
        assertThat(resolver.resolve(altHeaderReq)).isEqualTo("172.28.0.10");
    }

    @Test
    void supportsCidrMatchingAndFailsFastOnInvalidTrustedProxyConfig() {
        TrustedClientIpResolver cidr = new TrustedClientIpResolver("172.28.0.0/30");
        MockHttpServletRequest allowed = new MockHttpServletRequest();
        allowed.setRemoteAddr("172.28.0.2");
        allowed.addHeader("X-Forwarded-For", "203.0.113.5");
        assertThat(cidr.resolve(allowed)).isEqualTo("203.0.113.5");

        MockHttpServletRequest outside = new MockHttpServletRequest();
        outside.setRemoteAddr("172.28.0.10");
        outside.addHeader("X-Forwarded-For", "203.0.113.5");
        assertThat(cidr.resolve(outside)).isEqualTo("172.28.0.10");

        assertThatThrownBy(() -> new TrustedClientIpResolver("not-a-proxy"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TrustedClientIpResolver("172.28.0.10/33"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
