package com.growthos.agent.internal;

import com.growthos.shared.crypto.SecretCipher;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Deterministic canonical JSON serialization, SHA-256 hashing (for immutable approval bindings),
 * and sensitive field redaction for agent logs/audit/storage.
 */
final class AgentJsonUtil {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "password", "token", "accesstoken", "appsecret", "secret", "apikey",
            "authorization", "cookie", "creditcard", "cvv", "ssn", "aadhaar"
    );
    private static final Pattern BEARER_PATTERN = Pattern.compile("(?i)(bearer\\s+)[a-z0-9._\\-]{8,}");
    private static final Pattern KEY_VALUE_SECRET = Pattern.compile("(?i)(api[_-]?key|password|secret|token)\\s*[:=]\\s*\\S+");

    private AgentJsonUtil() {}

    static String toJson(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to serialize agent payload.", ex);
        }
    }

    static String canonicalHash(Map<String, Object> args) {
        Map<String, Object> sorted = canonicalizeMap(args == null ? Map.of() : args);
        return SecretCipher.sha256Hex(toJson(sorted));
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> canonicalizeMap(Map<String, Object> input) {
        TreeMap<String, Object> sorted = new TreeMap<>();
        for (Map.Entry<String, Object> entry : input.entrySet()) {
            Object val = entry.getValue();
            if (val instanceof Map<?, ?> nested) {
                sorted.put(entry.getKey(), canonicalizeMap((Map<String, Object>) nested));
            } else if (val instanceof List<?> list) {
                List<Object> cleanList = new ArrayList<>();
                for (Object item : list) {
                    if (item instanceof Map<?, ?> m) {
                        cleanList.add(canonicalizeMap((Map<String, Object>) m));
                    } else {
                        cleanList.add(item);
                    }
                }
                sorted.put(entry.getKey(), cleanList);
            } else {
                sorted.put(entry.getKey(), val);
            }
        }
        return sorted;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> redactMap(Map<String, Object> input) {
        if (input == null) return Map.of();
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : input.entrySet()) {
            String keyNorm = entry.getKey().toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
            if (SENSITIVE_KEYS.contains(keyNorm)) {
                out.put(entry.getKey(), "[REDACTED]");
            } else if (entry.getValue() instanceof Map<?, ?> nested) {
                out.put(entry.getKey(), redactMap((Map<String, Object>) nested));
            } else if (entry.getValue() instanceof String s) {
                out.put(entry.getKey(), redactText(s));
            } else {
                out.put(entry.getKey(), entry.getValue());
            }
        }
        return out;
    }

    static String redactText(String text) {
        if (text == null) return null;
        String step1 = BEARER_PATTERN.matcher(text).replaceAll("$1[REDACTED]");
        return KEY_VALUE_SECRET.matcher(step1).replaceAll("$1=[REDACTED]");
    }
}
