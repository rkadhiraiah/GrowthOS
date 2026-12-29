package com.growthos.agent.internal;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Replaceable AI model provider abstraction (NFR-006).
 * Spring AI, Ollama, or cloud BYOK adapters implement this contract without modifying orchestrator logic.
 */
public interface ModelProvider {

    String providerCode();

    String modelName();

    boolean isMock();

    ModelDecision analyzeBookingRequest(String userInput, LocalDate businessToday);

    enum Intent {
        BOOK_APPOINTMENT,
        CHECK_AVAILABILITY,
        RESCHEDULE_BOOKING,
        CANCEL_BOOKING,
        PROMPT_INJECTION_DETECTED,
        UNKNOWN
    }

    record ModelDecision(
            Intent intent,
            String serviceQuery,
            LocalDate preferredDate,
            LocalTime preferredTime,
            String explanation,
            int inputTokens,
            int outputTokens,
            long estimatedCostMicros
    ) {}
}
