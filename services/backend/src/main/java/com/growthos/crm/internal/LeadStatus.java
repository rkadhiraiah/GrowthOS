package com.growthos.crm.internal;

import java.util.Map;
import java.util.Set;

public enum LeadStatus {
    NEW,
    CONTACTED,
    QUALIFIED,
    PROPOSAL,
    WON,
    LOST;

    private static final Map<LeadStatus, Set<LeadStatus>> ALLOWED_TRANSITIONS = Map.of(
            NEW, Set.of(CONTACTED, QUALIFIED, LOST),
            CONTACTED, Set.of(QUALIFIED, PROPOSAL, LOST),
            QUALIFIED, Set.of(PROPOSAL, WON, LOST),
            PROPOSAL, Set.of(WON, LOST),
            WON, Set.of(),
            LOST, Set.of()
    );

    public boolean canTransitionTo(LeadStatus target) {
        return ALLOWED_TRANSITIONS.getOrDefault(this, Set.of()).contains(target);
    }

    public boolean isClosed() {
        return this == WON || this == LOST;
    }
}
