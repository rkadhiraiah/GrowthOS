package com.growthos.crm.internal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LeadStatusTest {

    @Test
    void enforcesAllowedForwardPipelineTransitions() {
        assertThat(LeadStatus.NEW.canTransitionTo(LeadStatus.CONTACTED)).isTrue();
        assertThat(LeadStatus.NEW.canTransitionTo(LeadStatus.QUALIFIED)).isTrue();
        assertThat(LeadStatus.NEW.canTransitionTo(LeadStatus.LOST)).isTrue();
        assertThat(LeadStatus.NEW.canTransitionTo(LeadStatus.WON)).isFalse();
        assertThat(LeadStatus.NEW.canTransitionTo(LeadStatus.PROPOSAL)).isFalse();

        assertThat(LeadStatus.CONTACTED.canTransitionTo(LeadStatus.QUALIFIED)).isTrue();
        assertThat(LeadStatus.CONTACTED.canTransitionTo(LeadStatus.PROPOSAL)).isTrue();
        assertThat(LeadStatus.CONTACTED.canTransitionTo(LeadStatus.WON)).isFalse();

        assertThat(LeadStatus.QUALIFIED.canTransitionTo(LeadStatus.PROPOSAL)).isTrue();
        assertThat(LeadStatus.QUALIFIED.canTransitionTo(LeadStatus.WON)).isTrue();
        assertThat(LeadStatus.PROPOSAL.canTransitionTo(LeadStatus.WON)).isTrue();
        assertThat(LeadStatus.PROPOSAL.canTransitionTo(LeadStatus.LOST)).isTrue();
    }

    @Test
    void treatsWonAndLostAsTerminalClosedStates() {
        for (LeadStatus target : LeadStatus.values()) {
            assertThat(LeadStatus.WON.canTransitionTo(target)).isFalse();
            assertThat(LeadStatus.LOST.canTransitionTo(target)).isFalse();
        }
        assertThat(LeadStatus.WON.isClosed()).isTrue();
        assertThat(LeadStatus.LOST.isClosed()).isTrue();
        assertThat(LeadStatus.PROPOSAL.isClosed()).isFalse();
    }
}
