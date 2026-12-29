package com.growthos.campaign.api;

import java.util.Map;
import java.util.UUID;

/**
 * Controlled draft-preparation interface for future Agentic AI or Workflow Automation callers.
 * Never activates, approves, schedules, or bypasses consent/spending/rate limits.
 */
public interface BroadcastAgentPort {

    PreparedDraft prepareCampaignDraft(
            UUID tenantId, UUID actorUserId, String name, UUID segmentId,
            UUID channelConnectionId, UUID templateId, Map<String, Object> templateParams
    );

    record PreparedDraft(UUID campaignId, String status, String message) {}
}
