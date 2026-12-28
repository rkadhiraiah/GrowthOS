package com.growthos.messaging.internal;

import com.growthos.crm.api.CrmMessagingPort;
import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.messaging.api.WhatsAppEvents;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.web.PageResponse;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ConsentService {

    private static final Set<String> OPT_OUT_KEYWORDS = Set.of("STOP", "UNSUBSCRIBE", "OPTOUT", "OPT OUT", "QUIT", "CANCEL PROMO");

    private final CustomerConsentRepository consentRepository;
    private final CrmMessagingPort crmPort;
    private final TenantAuthorizationService tenantAuth;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;

    ConsentService(
            CustomerConsentRepository consentRepository,
            CrmMessagingPort crmPort,
            TenantAuthorizationService tenantAuth,
            AuditService auditService,
            ApplicationEventPublisher eventPublisher
    ) {
        this.consentRepository = consentRepository;
        this.crmPort = crmPort;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public boolean hasActiveMarketingConsent(UUID tenantId, UUID customerId, String channel) {
        return consentRepository
                .findFirstByTenantIdAndCustomerIdAndChannelAndCategoryOrderByRecordedAtDesc(tenantId, customerId, channel, "MARKETING")
                .map(c -> "OPTED_IN".equals(c.getStatus()) && !c.isSuppressed())
                .orElse(false);
    }

    @Transactional(readOnly = true)
    long countSuppressed(UUID tenantId) {
        return consentRepository.countSuppressedMarketingContacts(tenantId);
    }

    @Transactional
    public MessagingDtos.ConsentResponse recordConsent(
            AuthenticatedUser actor,
            UUID tenantId,
            UUID customerId,
            String channelRaw,
            String categoryRaw,
            String statusRaw,
            String source,
            String evidenceNote
    ) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        CrmMessagingPort.CustomerMatch customer = crmPort.findCustomer(tenantId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found in this business."));

        String channel = normalizeEnum(channelRaw, Set.of("WHATSAPP", "SMS", "EMAIL"), "channel");
        String category = normalizeEnum(categoryRaw, Set.of("MARKETING", "UTILITY"), "category");
        String status = normalizeEnum(statusRaw, Set.of("OPTED_IN", "OPTED_OUT", "WITHDRAWN"), "status");
        boolean suppressed = !"OPTED_IN".equals(status);

        Instant now = Instant.now();
        CustomerConsentEntity entity = new CustomerConsentEntity(
                UUID.randomUUID(), tenantId, customerId, channel, category, status, suppressed,
                source.trim(), blankToNull(evidenceNote), actor.userId(), now
        );
        consentRepository.save(entity);

        auditService.record(tenantId, "USER", actor.userId().toString(),
                suppressed ? "CONSENT_WITHDRAWN" : "CONSENT_CAPTURED",
                "CUSTOMER_CONSENT", entity.getId().toString(),
                Map.of("customerId", customerId.toString(), "channel", channel, "category", category, "status", status));

        if (suppressed) {
            eventPublisher.publishEvent(new WhatsAppEvents.ConsentWithdrawn(tenantId, customerId, channel, category, source.trim(), now));
        }

        return toResponse(entity, customer.fullName());
    }

    @Transactional
    boolean handleInboundOptOutIfMatched(UUID tenantId, UUID customerId, String bodyText, Instant now) {
        if (bodyText == null) {
            return false;
        }
        String normalized = bodyText.trim().toUpperCase(Locale.ROOT);
        if (!OPT_OUT_KEYWORDS.contains(normalized)) {
            return false;
        }
        CustomerConsentEntity entity = new CustomerConsentEntity(
                UUID.randomUUID(), tenantId, customerId, "WHATSAPP", "MARKETING",
                "OPTED_OUT", true, "WHATSAPP_INBOUND_KEYWORD",
                "Customer sent opt-out keyword", null, now
        );
        consentRepository.save(entity);
        auditService.record(tenantId, "SYSTEM", "whatsapp-webhook", "CONSENT_WITHDRAWN",
                "CUSTOMER_CONSENT", entity.getId().toString(),
                Map.of("customerId", customerId.toString(), "channel", "WHATSAPP", "category", "MARKETING", "source", "keyword"));
        eventPublisher.publishEvent(new WhatsAppEvents.ConsentWithdrawn(
                tenantId, customerId, "WHATSAPP", "MARKETING", "WHATSAPP_INBOUND_KEYWORD", now
        ));
        return true;
    }

    @Transactional(readOnly = true)
    public PageResponse<MessagingDtos.ConsentResponse> listConsents(AuthenticatedUser actor, UUID tenantId, int page, int size) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        Page<CustomerConsentEntity> res = consentRepository.findByTenantIdOrderByRecordedAtDesc(
                tenantId, PageRequest.of(PageResponse.clampPage(page), PageResponse.clampSize(size))
        );
        return new PageResponse<>(
                res.getContent().stream().map(e -> toResponse(e, resolveCustomerName(tenantId, e.getCustomerId()))).toList(),
                res.getNumber(), res.getSize(), res.getTotalElements(), res.getTotalPages()
        );
    }

    @Transactional(readOnly = true)
    public List<MessagingDtos.ConsentResponse> listCustomerHistory(AuthenticatedUser actor, UUID tenantId, UUID customerId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        CrmMessagingPort.CustomerMatch customer = crmPort.findCustomer(tenantId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found in this business."));
        return consentRepository.findByTenantIdAndCustomerIdOrderByRecordedAtDesc(tenantId, customerId).stream()
                .map(e -> toResponse(e, customer.fullName()))
                .toList();
    }

    private String resolveCustomerName(UUID tenantId, UUID customerId) {
        return crmPort.findCustomer(tenantId, customerId).map(CrmMessagingPort.CustomerMatch::fullName).orElse("Customer");
    }

    private String normalizeEnum(String raw, Set<String> allowed, String label) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Missing " + label);
        }
        String val = raw.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(val)) {
            throw new IllegalArgumentException("Invalid " + label + ": " + raw);
        }
        return val;
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private MessagingDtos.ConsentResponse toResponse(CustomerConsentEntity e, String customerName) {
        return new MessagingDtos.ConsentResponse(
                e.getId(), e.getCustomerId(), customerName, e.getChannel(), e.getCategory(),
                e.getStatus(), e.isSuppressed(), e.getSource(), e.getEvidenceNote(),
                e.getRecordedByUserId(), e.getRecordedAt()
        );
    }
}
