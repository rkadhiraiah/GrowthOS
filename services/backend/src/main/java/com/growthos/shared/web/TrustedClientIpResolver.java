package com.growthos.shared.web;

import jakarta.servlet.http.HttpServletRequest;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Resolves the canonical client IP address for rate limiting without trusting
 * client-supplied forwarding headers.
 *
 * <p>Security model:
 * <ul>
 *   <li>By default (no {@code trusted-proxies} configured), returns {@code request.getRemoteAddr()}.</li>
 *   <li>Never trusts private RFC1918/loopback ranges automatically; every trusted proxy IP or CIDR
 *       must be explicitly configured.</li>
 *   <li>Reads {@code X-Forwarded-For} only when the immediate TCP peer matches an explicitly
 *       configured trusted proxy AND exactly one {@code X-Forwarded-For} header containing a single
 *       valid numeric IPv4/IPv6 literal is present. Multi-value, duplicate-header, hostname, or
 *       malformed values are ignored and fall back to {@code remoteAddr}.</li>
 *   <li>Ignores {@code Forwarded} and {@code X-Real-IP} headers completely.</li>
 * </ul>
 */
public final class TrustedClientIpResolver {

    private static final Pattern STRICT_IPV4 = Pattern.compile(
            "^(0|[1-9]\\d{0,2})\\.(0|[1-9]\\d{0,2})\\.(0|[1-9]\\d{0,2})\\.(0|[1-9]\\d{0,2})$"
    );
    private static final Pattern STRICT_IPV6_CHARS = Pattern.compile("^[0-9a-fA-F:.]+$");

    private final List<CidrRange> trustedProxies;

    public TrustedClientIpResolver(String trustedProxiesCsv) {
        this.trustedProxies = parseTrustedProxies(trustedProxiesCsv);
    }

    public String resolve(HttpServletRequest request) {
        String rawRemote = request.getRemoteAddr();
        if (rawRemote == null || rawRemote.isBlank()) {
            return "unknown";
        }
        InetAddress remoteAddr = parseNumericIp(rawRemote.trim());
        if (remoteAddr == null) {
            return "unknown";
        }
        String canonicalRemote = remoteAddr.getHostAddress();

        if (trustedProxies.isEmpty() || !isTrustedProxy(remoteAddr)) {
            return canonicalRemote;
        }

        String singleForwarded = extractSingleHeaderValue(request, "X-Forwarded-For");
        if (singleForwarded == null || singleForwarded.isBlank()) {
            return canonicalRemote;
        }

        String candidate = singleForwarded.trim();
        if (candidate.indexOf(',') >= 0) {
            return canonicalRemote;
        }

        InetAddress forwardedAddr = parseNumericIp(candidate);
        return forwardedAddr == null ? canonicalRemote : forwardedAddr.getHostAddress();
    }

    boolean isTrustedProxy(InetAddress address) {
        for (CidrRange range : trustedProxies) {
            if (range.matches(address)) {
                return true;
            }
        }
        return false;
    }

    private static String extractSingleHeaderValue(HttpServletRequest request, String name) {
        Enumeration<String> headers = request.getHeaders(name);
        if (headers == null || !headers.hasMoreElements()) {
            return null;
        }
        String first = headers.nextElement();
        if (headers.hasMoreElements()) {
            // Multiple X-Forwarded-For header lines indicate ambiguity or spoofing attempt.
            return null;
        }
        return first;
    }

    private static List<CidrRange> parseTrustedProxies(String csv) {
        List<CidrRange> result = new ArrayList<>();
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        for (String token : csv.split(",")) {
            String trimmed = token.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            result.add(CidrRange.parse(trimmed));
        }
        return List.copyOf(result);
    }

    static InetAddress parseNumericIp(String value) {
        if (value == null || value.isEmpty() || value.length() > 45) {
            return null;
        }
        if (value.indexOf(':') < 0) {
            if (!STRICT_IPV4.matcher(value).matches()) {
                return null;
            }
            String[] octets = value.split("\\.");
            byte[] bytes = new byte[4];
            for (int i = 0; i < 4; i++) {
                int part = Integer.parseInt(octets[i]);
                if (part < 0 || part > 255) {
                    return null;
                }
                bytes[i] = (byte) part;
            }
            try {
                return InetAddress.getByAddress(bytes);
            } catch (UnknownHostException e) {
                return null;
            }
        }
        if (!STRICT_IPV6_CHARS.matcher(value).matches()) {
            return null;
        }
        int lastColon = value.lastIndexOf(':');
        if (value.indexOf('.') >= 0) {
            // Validate embedded IPv4 suffix (e.g., ::ffff:203.0.113.1) strictly.
            String ipv4Tail = value.substring(lastColon + 1);
            if (!STRICT_IPV4.matcher(ipv4Tail).matches()) {
                return null;
            }
            for (String octet : ipv4Tail.split("\\.")) {
                if (Integer.parseInt(octet) > 255) {
                    return null;
                }
            }
        }
        try {
            // Safe from DNS lookups because STRICT_IPV6_CHARS guarantees numeric IPv6 characters only.
            return InetAddress.getByName(value);
        } catch (UnknownHostException e) {
            return null;
        }
    }

    private record CidrRange(byte[] networkBytes, int prefixLength) {

        static CidrRange parse(String spec) {
            String ipPart = spec;
            int slash = spec.indexOf('/');
            Integer explicitPrefix = null;
            if (slash >= 0) {
                if (spec.indexOf('/', slash + 1) >= 0) {
                    throw new IllegalArgumentException("Invalid trusted proxy CIDR: " + spec);
                }
                ipPart = spec.substring(0, slash).trim();
                try {
                    explicitPrefix = Integer.parseInt(spec.substring(slash + 1).trim());
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("Invalid trusted proxy prefix length: " + spec, e);
                }
            }
            InetAddress addr = parseNumericIp(ipPart);
            if (addr == null) {
                throw new IllegalArgumentException("Invalid trusted proxy IP address: " + spec);
            }
            byte[] bytes = addr.getAddress();
            int maxBits = bytes.length * 8;
            int prefix = explicitPrefix == null ? maxBits : explicitPrefix;
            if (prefix < 0 || prefix > maxBits) {
                throw new IllegalArgumentException("Trusted proxy CIDR prefix out of range: " + spec);
            }
            return new CidrRange(bytes, prefix);
        }

        boolean matches(InetAddress candidate) {
            byte[] candidateBytes = candidate.getAddress();
            if (candidateBytes.length != networkBytes.length) {
                return false;
            }
            int fullBytes = prefixLength / 8;
            int remainingBits = prefixLength % 8;
            for (int i = 0; i < fullBytes; i++) {
                if (candidateBytes[i] != networkBytes[i]) {
                    return false;
                }
            }
            if (remainingBits > 0) {
                int mask = (0xFF << (8 - remainingBits)) & 0xFF;
                return (candidateBytes[fullBytes] & mask) == (networkBytes[fullBytes] & mask);
            }
            return true;
        }
    }
}
