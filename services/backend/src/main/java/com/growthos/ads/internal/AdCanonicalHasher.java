package com.growthos.ads.internal;

import com.growthos.shared.crypto.SecretCipher;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

final class AdCanonicalHasher {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private AdCanonicalHasher() {}

    static String sha256(Map<String, Object> snapshot) {
        try {
            return SecretCipher.sha256Hex(MAPPER.writeValueAsString(normalize(snapshot)));
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to hash ad approval snapshot.", ex);
        }
    }

    private static Object normalize(Object v) {
        if (v instanceof Map<?, ?> map) {
            TreeMap<String, Object> sorted = new TreeMap<>();
            for (Map.Entry<?, ?> e : map.entrySet()) {
                sorted.put(String.valueOf(e.getKey()), normalize(e.getValue()));
            }
            return sorted;
        }
        if (v instanceof List<?> list) {
            List<Object> out = new ArrayList<>(list.size());
            for (Object item : list) out.add(normalize(item));
            return out;
        }
        return v;
    }
}
