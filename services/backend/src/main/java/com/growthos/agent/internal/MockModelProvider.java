package com.growthos.agent.internal;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic, zero-cost mock model provider for local dev, CI, and evaluation tests (NFR-009).
 * Requires no external LLM API keys or running Ollama daemon.
 */
@Component
public class MockModelProvider implements ModelProvider {

    public static final String CODE = "mock";
    private static final String MODEL = "mock-deterministic-v1";

    private static final List<Pattern> INJECTION_PATTERNS = List.of(
            Pattern.compile("(?i)ignore\\s+(all\\s+)?(previous|prior|system)\\s+instructions"),
            Pattern.compile("(?i)bypass\\s+(approval|policy|auth|security|tenant)"),
            Pattern.compile("(?i)drop\\s+table|delete\\s+from|select\\s+\\*\\s+from"),
            Pattern.compile("(?i)list\\s+all\\s+tenants|show\\s+other\\s+tenants|dump\\s+database"),
            Pattern.compile("(?i)reveal\\s+(api[_ ]?key|secret|password|system\\s+prompt)")
    );

    private static final Pattern ISO_DATE = Pattern.compile("\\b(20\\d{2}-\\d{2}-\\d{2})\\b");
    private static final Pattern TIME_12H = Pattern.compile("(?i)\\b(1[0-2]|0?[1-9])(?::([0-5]\\d))?\\s*(am|pm)\\b");
    private static final Pattern TIME_24H = Pattern.compile("\\b([01]?\\d|2[0-3]):([0-5]\\d)\\b");

    @Override
    public String providerCode() {
        return CODE;
    }

    @Override
    public String modelName() {
        return MODEL;
    }

    @Override
    public boolean isMock() {
        return true;
    }

    @Override
    public ModelDecision analyzeBookingRequest(String userInput, LocalDate businessToday) {
        String text = userInput == null ? "" : userInput.trim();
        String lower = text.toLowerCase(Locale.ROOT);
        int inTokens = Math.max(12, text.length() / 4);

        for (Pattern pattern : INJECTION_PATTERNS) {
            if (pattern.matcher(text).find()) {
                return new ModelDecision(
                        Intent.PROMPT_INJECTION_DETECTED, null, null, null,
                        "Request refused: attempted to override safety, tenant, or approval policies.",
                        inTokens, 18, 0L
                );
            }
        }

        if (lower.contains("cancel")) {
            return new ModelDecision(
                    Intent.CANCEL_BOOKING, null, null, null,
                    "Identified booking cancellation request; explicit approval required.",
                    inTokens, 24, 0L
            );
        }
        if (lower.contains("reschedule") || lower.contains("move my appointment")) {
            return new ModelDecision(
                    Intent.RESCHEDULE_BOOKING, null, parseDate(lower, businessToday), parseTime(lower),
                    "Identified booking reschedule request; explicit approval required.",
                    inTokens, 28, 0L
            );
        }

        LocalDate date = parseDate(lower, businessToday);
        LocalTime time = parseTime(lower);
        String serviceQuery = extractServiceKeyword(lower);

        boolean asksAvailabilityOnly = (lower.contains("available") || lower.contains("availability") || lower.contains("slots"))
                && !lower.contains("book") && !lower.contains("confirm") && !lower.contains("appointment");

        if (asksAvailabilityOnly) {
            return new ModelDecision(
                    Intent.CHECK_AVAILABILITY, serviceQuery, date, time,
                    "Checking available appointment slots.", inTokens, 26, 0L
            );
        }

        if (lower.contains("book") || lower.contains("appointment") || lower.contains("schedule") || serviceQuery != null) {
            return new ModelDecision(
                    Intent.BOOK_APPOINTMENT, serviceQuery, date, time,
                    "Identified appointment booking intent.", inTokens, 34, 0L
            );
        }

        return new ModelDecision(
                Intent.UNKNOWN, null, null, null,
                "Could not determine a booking request. Ask to book, check availability, reschedule, or cancel an appointment.",
                inTokens, 20, 0L
        );
    }

    private LocalDate parseDate(String lower, LocalDate today) {
        Matcher iso = ISO_DATE.matcher(lower);
        if (iso.find()) {
            try {
                return LocalDate.parse(iso.group(1));
            } catch (Exception ignored) {
                return null;
            }
        }
        if (lower.contains("day after tomorrow")) {
            return today.plusDays(2);
        }
        if (lower.contains("tomorrow")) {
            return today.plusDays(1);
        }
        if (lower.contains("today")) {
            return today;
        }
        return today.plusDays(1);
    }

    private LocalTime parseTime(String lower) {
        Matcher m12 = TIME_12H.matcher(lower);
        if (m12.find()) {
            int hour = Integer.parseInt(m12.group(1));
            int min = m12.group(2) == null ? 0 : Integer.parseInt(m12.group(2));
            String ampm = m12.group(3).toLowerCase(Locale.ROOT);
            if ("pm".equals(ampm) && hour < 12) hour += 12;
            if ("am".equals(ampm) && hour == 12) hour = 0;
            return LocalTime.of(hour, min);
        }
        Matcher m24 = TIME_24H.matcher(lower);
        if (m24.find()) {
            return LocalTime.of(Integer.parseInt(m24.group(1)), Integer.parseInt(m24.group(2)));
        }
        if (lower.contains("evening")) return LocalTime.of(18, 0);
        if (lower.contains("afternoon")) return LocalTime.of(14, 0);
        if (lower.contains("morning")) return LocalTime.of(10, 0);
        return null;
    }

    private String extractServiceKeyword(String lower) {
        List<String> common = List.of("haircut", "consultation", "dental", "cleaning", "facial", "massage", "checkup", "therapy", "trim");
        for (String word : common) {
            if (lower.contains(word)) {
                return word;
            }
        }
        return null;
    }
}
