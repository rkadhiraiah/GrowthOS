package com.growthos.ads.internal;

import com.growthos.booking.api.BookingEvents;
import com.growthos.crm.api.CrmMessagingPort;
import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Deterministic attribution linking Ad Campaign -> Customer -> CRM Lead -> Booking -> Revenue.
 * Never fabricates attribution where identifiers are missing; distinguishes CONFIRMED vs ESTIMATED.
 */
@Service
public class AttributionService {

    private final LeadAttributionRepository attributionRepository;
    private final ConversionEventRepository conversionRepository;
    private final AdCampaignRepository campaignRepository;
    private final CrmMessagingPort crmMessagingPort;
    private final TenantAuthorizationService tenantAuth;
    private final AdAuditService auditService;

    AttributionService(
            LeadAttributionRepository attributionRepository,
            ConversionEventRepository conversionRepository,
            AdCampaignRepository campaignRepository,
            CrmMessagingPort crmMessagingPort,
            TenantAuthorizationService tenantAuth,
            AdAuditService auditService
    ) {
        this.attributionRepository = attributionRepository;
        this.conversionRepository = conversionRepository;
        this.campaignRepository = campaignRepository;
        this.crmMessagingPort = crmMessagingPort;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
    }

    @Transactional
    public AdsDtos.LeadAttributionResponse attributeLead(
            AuthenticatedUser actor, UUID tenantId, UUID campaignId, UUID leadId, UUID customerId,
            String providerAdId, String leadFormId, String referralSource,
            String utmSource, String utmMedium, String utmCampaign, String ctwaClid
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        AdCampaignEntity campaign = campaignRepository.findByTenantIdAndId(tenantId, campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Ad campaign not found."));
        crmMessagingPort.findCustomer(tenantId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found in this business."));

        // Idempotent per lead inside tenant.
        var existing = attributionRepository.findByTenantIdAndLeadId(tenantId, leadId);
        if (existing.isPresent()) {
            return toResponse(existing.get(), campaign.getName());
        }

        boolean deterministic = (ctwaClid != null && !ctwaClid.isBlank())
                || (providerAdId != null && !providerAdId.isBlank())
                || (leadFormId != null && !leadFormId.isBlank());
        String confidence = deterministic ? "CONFIRMED" : "ESTIMATED";
        String idemKey = "lead-attr:" + leadId;

        Instant now = Instant.now();
        LeadAttributionEntity saved = attributionRepository.save(new LeadAttributionEntity(
                UUID.randomUUID(), tenantId, leadId, customerId, campaignId, null,
                blankToNull(providerAdId), blankToNull(leadFormId),
                (referralSource == null || referralSource.isBlank()) ? "META_AD_REFERRAL" : referralSource.trim(),
                blankToNull(utmSource), blankToNull(utmMedium), blankToNull(utmCampaign),
                blankToNull(ctwaClid), confidence, idemKey, now
        ));

        // Record idempotent LEAD_CAPTURED conversion event.
        String convKey = "conv:lead:" + leadId;
        if (conversionRepository.findByTenantIdAndIdempotencyKey(tenantId, convKey).isEmpty()) {
            conversionRepository.save(new ConversionEventEntity(
                    UUID.randomUUID(), tenantId, campaignId, saved.getId(), customerId, null,
                    "LEAD_CAPTURED", confidence, 0L, campaign.getCurrency().trim(), convKey, now
            ));
        }

        auditService.record(tenantId, actor.userId().toString(), "LEAD_ATTRIBUTED",
                "LEAD_ATTRIBUTION", saved.getId().toString(),
                Map.of("campaignId", campaignId.toString(), "leadId", leadId.toString(), "confidence", confidence));
        return toResponse(saved, campaign.getName());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onBookingCreated(BookingEvents.BookingCreated event) {
        recordBookingConversion(event.tenantId(), event.customerId(), event.bookingId(),
                "BOOKING_CREATED", "ESTIMATED", event.priceMinorUnits(), event.currency(), event.occurredAt());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onBookingConfirmed(BookingEvents.BookingConfirmed event) {
        // Look up prior BOOKING_CREATED revenue if present so confirmed conversion reflects real price.
        var createdOpt = conversionRepository.findByTenantIdAndIdempotencyKey(
                event.tenantId(), "conv:booking:" + event.bookingId() + ":BOOKING_CREATED"
        );
        long rev = createdOpt.map(ConversionEventEntity::getRevenueMinor).orElse(0L);
        String curr = createdOpt.map(c -> c.getCurrency().trim()).orElse("INR");
        recordBookingConversion(event.tenantId(), event.customerId(), event.bookingId(),
                "BOOKING_CONFIRMED", "CONFIRMED", rev, curr, event.occurredAt());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onBookingCompleted(BookingEvents.BookingCompleted event) {
        var createdOpt = conversionRepository.findByTenantIdAndIdempotencyKey(
                event.tenantId(), "conv:booking:" + event.bookingId() + ":BOOKING_CREATED"
        );
        long rev = createdOpt.map(ConversionEventEntity::getRevenueMinor).orElse(0L);
        String curr = createdOpt.map(c -> c.getCurrency().trim()).orElse("INR");
        recordBookingConversion(event.tenantId(), event.customerId(), event.bookingId(),
                "BOOKING_COMPLETED", "CONFIRMED", rev, curr, event.occurredAt());
    }

    private void recordBookingConversion(
            UUID tenantId, UUID customerId, UUID bookingId, String eventType,
            String defaultStatus, long revenueMinor, String currency, Instant occurredAt
    ) {
        List<LeadAttributionEntity> attrs = attributionRepository.findByTenantIdAndCustomerIdOrderByAttributedAtDesc(tenantId, customerId);
        if (attrs.isEmpty()) {
            return; // Organic booking — never fabricate ad attribution.
        }
        LeadAttributionEntity latest = attrs.get(0);
        String idemKey = "conv:booking:" + bookingId + ":" + eventType;
        if (conversionRepository.findByTenantIdAndIdempotencyKey(tenantId, idemKey).isPresent()) {
            return; // Idempotent conversion protection.
        }
        String status = ("CONFIRMED".equals(latest.getAttributionConfidence()) && "CONFIRMED".equals(defaultStatus))
                ? "CONFIRMED" : "ESTIMATED";
        conversionRepository.save(new ConversionEventEntity(
                UUID.randomUUID(), tenantId, latest.getCampaignId(), latest.getId(), customerId, bookingId,
                eventType, status, Math.max(0L, revenueMinor), currency, idemKey,
                occurredAt == null ? Instant.now() : occurredAt
        ));
        auditService.recordSystem(tenantId, "AD_CONVERSION_RECORDED", "CONVERSION_EVENT", bookingId.toString(),
                Map.of("campaignId", latest.getCampaignId().toString(), "eventType", eventType, "status", status));
    }

    @Transactional(readOnly = true)
    public List<AdsDtos.LeadAttributionResponse> listAttributions(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        Map<UUID, String> names = campaignRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .collect(java.util.stream.Collectors.toMap(AdCampaignEntity::getId, AdCampaignEntity::getName));
        return attributionRepository.findByTenantIdOrderByAttributedAtDesc(tenantId).stream()
                .map(a -> toResponse(a, names.getOrDefault(a.getCampaignId(), "Unknown"))).toList();
    }

    @Transactional(readOnly = true)
    public List<AdsDtos.ConversionEventResponse> listConversions(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return conversionRepository.findByTenantIdOrderByOccurredAtDesc(tenantId).stream()
                .map(e -> new AdsDtos.ConversionEventResponse(
                        e.getId(), e.getCampaignId(), e.getLeadAttributionId(), e.getCustomerId(),
                        e.getBookingId(), e.getEventType(), e.getConfirmationStatus(),
                        e.getRevenueMinor(), e.getCurrency().trim(), e.getOccurredAt()
                )).toList();
    }

    private AdsDtos.LeadAttributionResponse toResponse(LeadAttributionEntity a, String campaignName) {
        return new AdsDtos.LeadAttributionResponse(
                a.getId(), a.getLeadId(), a.getCustomerId(), a.getCampaignId(), campaignName,
                a.getProviderAdId(), a.getLeadFormId(), a.getReferralSource(),
                a.getUtmSource(), a.getUtmMedium(), a.getUtmCampaign(), a.getCtwaClid(),
                a.getAttributionConfidence(), a.getAttributedAt()
        );
    }

    private String blankToNull(String v) {
        return (v == null || v.isBlank()) ? null : v.trim();
    }
}
