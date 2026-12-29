package com.growthos.campaign.api;

import com.growthos.campaign.internal.AudienceSegmentService;
import com.growthos.campaign.internal.BroadcastAnalyticsService;
import com.growthos.campaign.internal.BroadcastCampaignService;
import com.growthos.campaign.internal.BroadcastDtos;
import com.growthos.campaign.internal.CampaignApprovalService;
import com.growthos.campaign.internal.CampaignScheduler;
import com.growthos.campaign.internal.DeadLetterService;
import com.growthos.campaign.internal.DispatchWorker;
import com.growthos.identity.api.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}")
public class BroadcastController {

    private final AudienceSegmentService segmentService;
    private final BroadcastCampaignService campaignService;
    private final CampaignApprovalService approvalService;
    private final CampaignScheduler scheduler;
    private final DispatchWorker dispatchWorker;
    private final DeadLetterService deadLetterService;
    private final BroadcastAnalyticsService analyticsService;
    private final boolean liveEnabled;

    public BroadcastController(
            AudienceSegmentService segmentService,
            BroadcastCampaignService campaignService,
            CampaignApprovalService approvalService,
            CampaignScheduler scheduler,
            DispatchWorker dispatchWorker,
            DeadLetterService deadLetterService,
            BroadcastAnalyticsService analyticsService,
            @Value("${growthos.broadcast.live-enabled:false}") boolean liveEnabled
    ) {
        this.segmentService = segmentService;
        this.campaignService = campaignService;
        this.approvalService = approvalService;
        this.scheduler = scheduler;
        this.dispatchWorker = dispatchWorker;
        this.deadLetterService = deadLetterService;
        this.analyticsService = analyticsService;
        this.liveEnabled = liveEnabled;
    }

    @GetMapping("/broadcast-runtime")
    public Map<String, Object> runtimeMode() {
        return Map.of("liveSendingEnabled", liveEnabled, "mode", liveEnabled ? "LIVE_ALLOWED" : "MOCK_ONLY_DEFAULT");
    }

    // --- Audience Segments ---
    @PostMapping("/segments")
    public ResponseEntity<BroadcastDtos.SegmentResponse> createSegment(
            Authentication auth, @PathVariable UUID tenantId, @Valid @RequestBody CreateSegmentRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                segmentService.createSegment(currentUser(auth), tenantId, req.name(), req.description(), req.filters())
        );
    }

    @GetMapping("/segments")
    public List<BroadcastDtos.SegmentResponse> listSegments(Authentication auth, @PathVariable UUID tenantId) {
        return segmentService.listSegments(currentUser(auth), tenantId);
    }

    @PostMapping("/segments/{segmentId}/preview")
    public BroadcastDtos.AudiencePreviewResponse previewSegment(
            Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID segmentId,
            @RequestParam(defaultValue = "80") long unitCostMinor,
            @RequestParam(defaultValue = "INR") String currency
    ) {
        return segmentService.previewSegment(currentUser(auth), tenantId, segmentId, unitCostMinor, currency);
    }

    // --- Broadcast Campaigns ---
    @PostMapping("/broadcasts")
    public ResponseEntity<BroadcastDtos.CampaignResponse> createBroadcast(
            Authentication auth, @PathVariable UUID tenantId, @Valid @RequestBody CreateBroadcastRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(campaignService.createDraft(
                currentUser(auth), tenantId, req.name(), req.description(), req.segmentId(),
                req.channelConnectionId(), req.templateId(), req.templateParams(),
                req.maxRecipients(), req.rateLimitPerMinute(), req.spendingLimitMinor(),
                req.currency(), req.scheduledAt()
        ));
    }

    @GetMapping("/broadcasts")
    public List<BroadcastDtos.CampaignResponse> listBroadcasts(Authentication auth, @PathVariable UUID tenantId) {
        return campaignService.list(currentUser(auth), tenantId);
    }

    @GetMapping("/broadcasts/{id}")
    public BroadcastDtos.CampaignResponse getBroadcast(Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id) {
        return campaignService.get(currentUser(auth), tenantId, id);
    }

    @PatchMapping("/broadcasts/{id}")
    public BroadcastDtos.CampaignResponse updateBroadcast(
            Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id,
            @Valid @RequestBody UpdateBroadcastRequest req
    ) {
        return campaignService.update(
                currentUser(auth), tenantId, id, req.name(), req.description(),
                req.segmentId(), req.templateId(), req.templateParams(),
                req.maxRecipients(), req.rateLimitPerMinute(), req.spendingLimitMinor(), req.scheduledAt()
        );
    }

    @PostMapping("/broadcasts/{id}/preview")
    public BroadcastDtos.AudiencePreviewResponse previewBroadcast(Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id) {
        return campaignService.preview(currentUser(auth), tenantId, id);
    }

    @PostMapping("/broadcasts/{id}/submit")
    public BroadcastDtos.ApprovalResponse submitBroadcast(Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id) {
        return approvalService.submitForApproval(currentUser(auth), tenantId, id);
    }

    @PostMapping("/broadcasts/{id}/approve")
    public BroadcastDtos.ApprovalResponse approveBroadcast(
            Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id,
            @Valid @RequestBody DecisionRequest req
    ) {
        return approvalService.decide(currentUser(auth), tenantId, id, req.approvalId(), req.approve(), req.note());
    }

    @PostMapping("/broadcasts/{id}/schedule")
    public BroadcastDtos.CampaignResponse scheduleBroadcast(
            Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id,
            @RequestBody(required = false) ScheduleRequest req
    ) {
        return scheduler.schedule(currentUser(auth), tenantId, id, req == null ? null : req.scheduledAt());
    }

    @PostMapping("/broadcasts/{id}/dispatch-now")
    public BroadcastDtos.DispatchRunResponse dispatchNow(
            Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id,
            @RequestParam(defaultValue = "25") int batchSize
    ) {
        return dispatchWorker.runCampaignDispatch(currentUser(auth), tenantId, id, batchSize);
    }

    @PostMapping("/broadcasts/{id}/reconcile")
    public Map<String, Object> reconcile(Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id) {
        int updated = dispatchWorker.reconcileDeliveries(currentUser(auth), tenantId, id);
        return Map.of("updated", updated);
    }

    @PostMapping("/broadcasts/{id}/pause")
    public BroadcastDtos.CampaignResponse pauseBroadcast(Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id) {
        return campaignService.pause(currentUser(auth), tenantId, id);
    }

    @PostMapping("/broadcasts/{id}/resume")
    public BroadcastDtos.CampaignResponse resumeBroadcast(Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id) {
        return campaignService.resume(currentUser(auth), tenantId, id);
    }

    @PostMapping("/broadcasts/{id}/cancel")
    public BroadcastDtos.CampaignResponse cancelBroadcast(Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id) {
        return campaignService.cancel(currentUser(auth), tenantId, id);
    }

    @GetMapping("/broadcasts/{id}/recipients")
    public List<BroadcastDtos.RecipientResponse> recipients(Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id) {
        return campaignService.listRecipients(currentUser(auth), tenantId, id);
    }

    @GetMapping("/broadcasts/{id}/approvals")
    public List<BroadcastDtos.ApprovalResponse> campaignApprovals(Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id) {
        return approvalService.listForCampaign(currentUser(auth), tenantId, id);
    }

    @GetMapping("/broadcast-approvals")
    public List<BroadcastDtos.ApprovalResponse> tenantApprovals(Authentication auth, @PathVariable UUID tenantId) {
        return approvalService.listForTenant(currentUser(auth), tenantId);
    }

    @GetMapping("/broadcasts/{id}/analytics")
    public BroadcastDtos.AnalyticsResponse analytics(Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id) {
        return analyticsService.summarize(currentUser(auth), tenantId, id);
    }

    // --- Dead-Letter Monitoring ---
    @GetMapping("/dead-letters")
    public List<BroadcastDtos.DeadLetterResponse> listDeadLetters(Authentication auth, @PathVariable UUID tenantId) {
        return deadLetterService.list(currentUser(auth), tenantId);
    }

    @PostMapping("/dead-letters/{id}/resolve")
    public BroadcastDtos.DeadLetterResponse resolveDeadLetter(
            Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id,
            @Valid @RequestBody ResolveDeadLetterRequest req
    ) {
        return deadLetterService.resolve(currentUser(auth), tenantId, id, req.note());
    }

    private AuthenticatedUser currentUser(Authentication auth) {
        return (AuthenticatedUser) auth.getPrincipal();
    }

    public record CreateSegmentRequest(
            @NotBlank @Size(max = 120) String name,
            @Size(max = 300) String description,
            Map<String, Object> filters
    ) {}

    public record CreateBroadcastRequest(
            @NotBlank @Size(max = 160) String name,
            @Size(max = 400) String description,
            UUID segmentId,
            @NotNull UUID channelConnectionId,
            @NotNull UUID templateId,
            Map<String, Object> templateParams,
            Integer maxRecipients,
            Integer rateLimitPerMinute,
            Long spendingLimitMinor,
            String currency,
            Instant scheduledAt
    ) {}

    public record UpdateBroadcastRequest(
            @Size(max = 160) String name,
            @Size(max = 400) String description,
            UUID segmentId,
            UUID templateId,
            Map<String, Object> templateParams,
            Integer maxRecipients,
            Integer rateLimitPerMinute,
            Long spendingLimitMinor,
            Instant scheduledAt
    ) {}

    public record DecisionRequest(
            @NotNull UUID approvalId,
            boolean approve,
            @Size(max = 300) String note
    ) {}

    public record ScheduleRequest(Instant scheduledAt) {}

    public record ResolveDeadLetterRequest(@NotBlank @Size(max = 300) String note) {}
}
