package com.growthos.campaign.internal;

import com.growthos.shared.crypto.SecretCipher;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Deterministic canonical JSON + SHA-256 snapshot hasher for campaign approvals.
 * Lives inside campaign.internal to keep Spring Modulith boundaries strictly acyclic.
 */
final class CampaignCanonicalHasher {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private CampaignCanonicalHasher() {}

    static String sha256OfSnapshot(Map<String, Object> snapshot) {
        try {
            Object normalized = normalize(snapshot);
            String json = MAPPER.writeValueAsString(normalized);
            return SecretCipher.sha256Hex(json);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to hash campaign approval snapshot.", ex);
        }
    }

    static String renderTemplate(String bodyTemplate, Map<String, Object> params) {
        String rendered = bodyTemplate == null ? "" : bodyTemplate;
        if (params == null || params.isEmpty()) {
            return rendered;
        }
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            String key = entry.getKey();
            String val = entry.getValue() == null ? "" : String.valueOf(entry.getValue());
            rendered = rendered.replace("{{" + key + "}}", val);
        }
        return rendered;
    }

    private static Object normalize(Object value) {
        if (value instanceof Map<?, ?> map) {
            TreeMap<String, Object> sorted = new TreeMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                sorted.put(String.valueOf(entry.getKey()), normalize(entry.getValue()));
            }
            return sorted;
        }
        if (value instanceof List<?> list) {
            List<Object> normalizedList = new ArrayList<>(list.size());
            for (Object item : list) {
                normalizedList.add(normalize(item));
            }
            return normalizedList;
        }
        return value;
    }
}
