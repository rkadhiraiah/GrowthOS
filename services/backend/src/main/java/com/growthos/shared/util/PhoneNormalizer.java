package com.growthos.shared.util;

import java.util.Locale;

public final class PhoneNormalizer {

    private PhoneNormalizer() {
    }

    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String compact = raw.trim().replaceAll("[\\s\\-()]+", "");
        if (!compact.startsWith("+") && compact.matches("^[0-9]{7,15}$")) {
            compact = "+" + compact;
        }
        if (!compact.matches("^\\+[0-9]{7,15}$")) {
            throw new IllegalArgumentException("Phone number must contain 7 to 15 digits (optional leading +).");
        }
        return compact;
    }

    public static String normalizeEmail(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return raw.trim().toLowerCase(Locale.ROOT);
    }
}
