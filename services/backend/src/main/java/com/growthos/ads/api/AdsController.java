package com.growthos.ads.api;

import com.growthos.ads.internal.AdAccountService;
import com.growthos.ads.internal.AdAnalyticsService;
import com.growthos.ads.internal.AdApprovalService;
import com.growthos.ads.internal.AdCampaignService;
import com.growthos.ads.internal.AdInsightsService;
import com.growthos.ads.internal.AdSyncService;
import com.growthos.ads.internal.AdsDtos;
import com.growthos.ads.internal.AttributionService;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/ads")
public class AdsController {

    private final AdAccountService accountService;
    private final AdCampaignService campaignService;
    private final AdApprovalService approvalService;
    private final AdSyncService syncService;
    private final AdInsightsService insightsService;
    private final AttributionService attributionService;
    private final AdAnalyticsService analyticsService;
    private final boolean liveEnabled;

    public AdsController(
            AdAccountService accountService,
            AdCampaignService campaignService,
            AdApprovalService approvalService,
            AdSyncService syncService,
            AdInsightsService insightsService,
            AttributionService attributionService,
            AdAnalyticsService analyticsService,
            @Value("${growthos.ads.live-enabled:false}") boolean liveEnabled
    ) {
        this.accountService = accountService;
        this.campaignService = campaignService;
        this.approvalService = approvalService;
        this.syncService = syncService;
        this.insightsService = insightsService;
        this.attributionService = attributionService;
        this.analyticsService = analyticsService;
        this.liveEnabled = liveEnabled;
    }

    @GetMapping("/runtime")
    public Map<String, Object> runtime() {
        return Map.of("liveSpendingEnabled", liveEnabled, "mode", liveEnabled ? "LIVE_ALLOWED" : "MOCK_ONLY_DEFAULT");
    }

    @PostMapping("/connections")
    public ResponseEntity<AdsDtos.ConnectionResponse> createConnection(
            Authentication auth, @PathVariable UUID tenantId, @Valid @RequestBody CreateConnectionRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(accountService.createConnection(
                currentUser(auth), tenantId, req.connectionKey(), req.provider(), req.displayName(),
                req.businessId(), req.apiVersion(), req.accessToken(), req.appSecret()
        ));
    }

    @GetMapping("/connections")
    public List<AdsDtos.ConnectionResponse> listConnections(Authentication auth, @PathVariable UUID tenantId) {
        return accountService.listConnections(currentUser(auth), tenantId);
    }

    @GetMapping("/accounts")
    public List<AdsDtos.AdAccountResponse> listAccounts(Authentication auth, @PathVariable UUID tenantId) {
        return accountService.listAccounts(currentUser(auth), tenantId);
    }

    @PostMapping("/sync")
    public AdsDtos.SyncJobResponse sync(
            Authentication auth, @PathVariable UUID tenantId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody SyncRequest req
    ) {
        return syncService.syncConnection(currentUser(auth), tenantId, req.connectionId(), idempotencyKey);
    }

    @GetMapping("/sync-jobs")
    public List<AdsDtos.SyncJobResponse> listSyncJobs(Authentication auth, @PathVariable UUID tenantId) {
        return syncService.listJobs(currentUser(auth), tenantId);
    }

    @GetMapping("/campaigns")
    public List<AdsDtos.CampaignResponse> listCampaigns(Authentication auth, @PathVariable UUID tenantId) {
        return campaignService.list(currentUser(auth), tenantId);
    }

    @PostMapping("/campaigns")
    public ResponseEntity<AdsDtos.CampaignResponse> createCampaign(
            Authentication auth, @PathVariable UUID tenantId, @Valid @RequestBody CreateCampaignRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(campaignService.createDraft(
                currentUser(auth), tenantId, req.adAccountId(), req.name(), req.objective(),
                req.budgetType(), req.budgetMinor() == null ? 0L : req.budgetMinor(), req.currency(),
                req.audience(), req.placements(), req.creativeHeadline(), req.creativeBody(),
                req.creativeCta(), req.destinationUrl(), req.startAt(), req.endAt()
        ));
    }

    @GetMapping("/campaigns/{id}")
    public AdsDtos.CampaignResponse getCampaign(Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id) {
        return campaignService.get(currentUser(auth), tenantId, id);
    }

    @PatchMapping("/campaigns/{id}")
    public AdsDtos.CampaignResponse updateCampaign(
            Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id,
            @Valid @RequestBody UpdateCampaignRequest req
    ) {
        return campaignService.update(
                currentUser(auth), tenantId, id, req.name(), req.objective(), req.budgetMinor(), req.budgetType(),
                req.audience(), req.placements(), req.creativeHeadline(), req.creativeBody(),
                req.creativeCta(), req.destinationUrl(), req.startAt(), req.endAt()
        );
    }

    @GetMapping("/campaigns/{id}/insights")
    public List<AdsDtos.InsightResponse> campaignInsights(Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id) {
        return insightsService.listForCampaign(currentUser(auth), tenantId, id);
    }

    @PostMapping("/campaigns/{id}/submit")
    public AdsDtos.ApprovalResponse submitCampaign(
            Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id,
            @RequestBody(required = false) SubmitRequest req
    ) {
        return approvalService.submitForApproval(currentUser(auth), tenantId, id, req == null ? "ACTIVATE_CAMPAIGN" : req.actionType());
    }

    @PostMapping("/campaigns/{id}/approve")
    public AdsDtos.ApprovalResponse approveCampaign(
            Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id,
            @Valid @RequestBody DecisionRequest req
    ) {
        return approvalService.decide(currentUser(auth), tenantId, id, req.approvalId(), req.approve(), req.note());
    }

    @GetMapping("/approvals")
    public List<AdsDtos.ApprovalResponse> listApprovals(Authentication auth, @PathVariable UUID tenantId) {
        return approvalService.listForTenant(currentUser(auth), tenantId);
    }

    @PostMapping("/campaigns/{id}/activate")
    public AdsDtos.CampaignResponse activateCampaign(Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id) {
        return campaignService.activate(currentUser(auth), tenantId, id);
    }

    @PostMapping("/campaigns/{id}/pause")
    public AdsDtos.CampaignResponse pauseCampaign(Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID id) {
        return campaignService.pause(currentUser(auth), tenantId, id);
    }

    @GetMapping("/analytics")
    public AdsDtos.AdsAnalyticsResponse analytics(Authentication auth, @PathVariable UUID tenantId) {
        return analyticsService.summarize(currentUser(auth), tenantId);
    }

    @PostMapping("/attribution")
    public ResponseEntity<AdsDtos.LeadAttributionResponse> attributeLead(
            Authentication auth, @PathVariable UUID tenantId, @Valid @RequestBody AttributeLeadRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(attributionService.attributeLead(
                currentUser(auth), tenantId, req.campaignId(), req.leadId(), req.customerId(),
                req.providerAdId(), req.leadFormId(), req.referralSource(),
                req.utmSource(), req.utmMedium(), req.utmCampaign(), req.ctwaClid()
        ));
    }

    @GetMapping("/attribution")
    public List<AdsDtos.LeadAttributionResponse> listAttributions(Authentication auth, @PathVariable UUID tenantId) {
        return attributionService.listAttributions(currentUser(auth), tenantId);
    }

    @GetMapping("/conversions")
    public List<AdsDtos.ConversionEventResponse> listConversions(Authentication auth, @PathVariable UUID tenantId) {
        return attributionService.listConversions(currentUser(auth), tenantId);
    }

    private AuthenticatedUser currentUser(Authentication auth) {
        return (AuthenticatedUser) auth.getPrincipal();
    }

    public record CreateConnectionRequest(
            @NotBlank @Size(max = 80) String connectionKey,
            @NotBlank String provider,
            @NotBlank @Size(max = 160) String displayName,
            @Size(max = 80) String businessId,
            @Size(max = 16) String apiVersion,
            String accessToken,
            String appSecret
    ) {}

    public record SyncRequest(@NotNull UUID connectionId) {}

    public record CreateCampaignRequest(
            @NotNull UUID adAccountId,
            @NotBlank @Size(max = 160) String name,
            @NotBlank @Size(max = 48) String objective,
            String budgetType,
            Long budgetMinor,
            String currency,
            Map<String, Object> audience,
            List<String> placements,
            @Size(max = 200) String creativeHeadline,
            @Size(max = 1000) String creativeBody,
            @Size(max = 48) String creativeCta,
            @Size(max = 500) String destinationUrl,
            Instant startAt,
            Instant endAt
    ) {}

    public record UpdateCampaignRequest(
            @Size(max = 160) String name,
            @Size(max = 48) String objective,
            Long budgetMinor,
            String budgetType,
            Map<String, Object> audience,
            List<String> placements,
            @Size(max = 200) String creativeHeadline,
            @Size(max = 1000) String creativeBody,
            @Size(max = 48) String creativeCta,
            @Size(max = 500) String destinationUrl,
            Instant startAt,
            Instant endAt
    ) {}

    public record SubmitRequest(String actionType) {}

    public record DecisionRequest(@NotNull UUID approvalId, boolean approve, @Size(max = 300) String note) {}

    public record AttributeLeadRequest(
            @NotNull UUID campaignId,
            @NotNull UUID leadId,
            @NotNull UUID customerId,
            String providerAdId,
            String leadFormId,
            String referralSource,
            String utmSource,
            String utmMedium,
            String utmCampaign,
            String ctwaClid
    ) {}
}
