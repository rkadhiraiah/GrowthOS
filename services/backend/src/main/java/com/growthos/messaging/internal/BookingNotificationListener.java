package com.growthos.messaging.internal;

import com.growthos.booking.api.BookingEvents;
import com.growthos.crm.api.CrmMessagingPort;
import com.growthos.messaging.api.WhatsAppEvents;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.crypto.SecretCipher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Decoupled post-commit listener translating Booking domain events into policy-compliant
 * WhatsApp utility notifications (never blocks or rolls back booking transactions).
 */
@Component
class BookingNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(BookingNotificationListener.class);
    private static final Duration SERVICE_WINDOW = Duration.ofHours(24);
    private static final DateTimeFormatter LOCAL_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm z");

    private final ChannelConnectionRepository channelRepository;
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final MessageDeliveryEventRepository deliveryEventRepository;
    private final MessageTemplateRepository templateRepository;
    private final MessagingUsageRepository usageRepository;
    private final CrmMessagingPort crmPort;
    private final SecretCipher secretCipher;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;
    private final Map<String, WhatsAppAdapter> adapters;

    BookingNotificationListener(
            ChannelConnectionRepository channelRepository,
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            MessageDeliveryEventRepository deliveryEventRepository,
            MessageTemplateRepository templateRepository,
            MessagingUsageRepository usageRepository,
            CrmMessagingPort crmPort,
            SecretCipher secretCipher,
            AuditService auditService,
            ApplicationEventPublisher eventPublisher,
            List<WhatsAppAdapter> adapterList
    ) {
        this.channelRepository = channelRepository;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.deliveryEventRepository = deliveryEventRepository;
        this.templateRepository = templateRepository;
        this.usageRepository = usageRepository;
        this.crmPort = crmPort;
        this.secretCipher = secretCipher;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
        this.adapters = adapterList.stream().collect(java.util.stream.Collectors.toMap(WhatsAppAdapter::providerCode, a -> a));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onBookingCreated(BookingEvents.BookingCreated e) {
        String when = formatWhen(e.startAt(), e.branchTimezone());
        dispatchSafely(e.tenantId(), e.customerId(),
                "booking:created:" + e.bookingId(),
                "Appointment request received (" + e.bookingRef() + "): " + e.serviceName() + " on " + when + ".");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onBookingConfirmed(BookingEvents.BookingConfirmed e) {
        String when = formatWhen(e.startAt(), e.branchTimezone());
        dispatchSafely(e.tenantId(), e.customerId(),
                "booking:confirmed:" + e.bookingId(),
                "Appointment confirmed (" + e.bookingRef() + "): " + e.serviceName() + " on " + when + ".");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onBookingCancelled(BookingEvents.BookingCancelled e) {
        String when = formatWhen(e.startAt(), e.branchTimezone());
        dispatchSafely(e.tenantId(), e.customerId(),
                "booking:cancelled:" + e.bookingId(),
                "Appointment cancelled (" + e.bookingRef() + "): " + e.serviceName() + " originally scheduled for " + when + ".");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onBookingRescheduled(BookingEvents.BookingRescheduled e) {
        String when = formatWhen(e.newStartAt(), e.branchTimezone());
        dispatchSafely(e.tenantId(), e.customerId(),
                "booking:rescheduled:" + e.bookingId() + ":" + e.rescheduleSequence(),
                "Appointment rescheduled (" + e.bookingRef() + "): " + e.serviceName() + " moved to " + when + ".");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onBookingCompleted(BookingEvents.BookingCompleted e) {
        dispatchSafely(e.tenantId(), e.customerId(),
                "booking:completed:" + e.bookingId(),
                "Thank you for visiting for " + e.serviceName() + " (" + e.bookingRef() + ").");
    }

    void dispatchSafely(UUID tenantId, UUID customerId, String idempotencyKey, String messageText) {
        try {
            if (messageRepository.findByTenantIdAndIdempotencyKey(tenantId, idempotencyKey).isPresent()) {
                return;
            }
            ChannelConnectionEntity channel = channelRepository.findByTenantIdOrderByCreatedAtAsc(tenantId).stream()
                    .filter(c -> "ACTIVE".equals(c.getStatus()))
                    .findFirst()
                    .orElse(null);
            if (channel == null) {
                return;
            }
            CrmMessagingPort.CustomerMatch customer = crmPort.findCustomer(tenantId, customerId).orElse(null);
            if (customer == null || customer.phone() == null || customer.phone().isBlank()) {
                return;
            }
            ConversationEntity conversation = conversationRepository
                    .findByTenantIdAndChannelConnectionIdAndCustomerId(tenantId, channel.getId(), customerId)
                    .orElse(null);
            if (conversation == null) {
                // Do not initiate unprompted conversations without an existing thread and approved template.
                return;
            }

            Instant now = Instant.now();
            boolean inWindow = conversation.getLastCustomerMessageAt() != null
                    && Duration.between(conversation.getLastCustomerMessageAt(), now).compareTo(SERVICE_WINDOW) <= 0;

            String msgType = "TEXT";
            String templateName = null;
            String templateLang = null;
            long estimatedCost = 12L;
            String currency = "INR";

            if (!inWindow) {
                MessageTemplateEntity approvedUtility = templateRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                        .filter(t -> t.getChannelConnectionId().equals(channel.getId()))
                        .filter(t -> "UTILITY".equals(t.getCategory()) && "APPROVED".equals(t.getApprovalStatus()))
                        .findFirst()
                        .orElse(null);
                if (approvedUtility == null) {
                    auditService.record(tenantId, "SYSTEM", "booking-notifier", "BOOKING_NOTIFICATION_SKIPPED",
                            "CONVERSATION", conversation.getId().toString(),
                            Map.of("reason", "outside_24h_window_no_approved_utility_template", "idempotencyKey", idempotencyKey));
                    return;
                }
                msgType = "TEMPLATE";
                templateName = approvedUtility.getTemplateName();
                templateLang = approvedUtility.getLanguage();
                estimatedCost = approvedUtility.getEstimatedUnitCostMinor();
                currency = approvedUtility.getCurrency().trim();
            }

            WhatsAppAdapter adapter = adapters.get(channel.getProvider());
            if (adapter == null) {
                return;
            }

            MessageEntity msg = new MessageEntity(
                    UUID.randomUUID(), tenantId, conversation.getId(), "OUTBOUND", null,
                    msgType, "UTILITY", templateName, messageText, "QUEUED",
                    idempotencyKey, null, now
            );
            messageRepository.save(msg);

            WhatsAppAdapter.SendResult res = adapter.sendMessage(new WhatsAppAdapter.SendCommand(
                    channel.getApiVersion(), channel.getPhoneNumberId(),
                    secretCipher.decrypt(channel.getEncryptedAccessToken()),
                    customer.phone(), msgType, messageText, templateName, templateLang, msg.getId().toString()
            ));

            if (res.success()) {
                msg.markSent(res.providerMessageId(), now);
                conversation.recordOutbound(messageText, now);
                conversationRepository.save(conversation);
                deliveryEventRepository.save(new MessageDeliveryEventEntity(
                        UUID.randomUUID(), tenantId, msg.getId(), "SENT", now, null, null, now
                ));
                if (!usageRepository.existsByTenantIdAndMessageId(tenantId, msg.getId())) {
                    usageRepository.save(new MessagingUsageEntity(
                            UUID.randomUUID(), tenantId, msg.getId(), channel.getId(),
                            "UTILITY", "OUTBOUND", estimatedCost, currency, now
                    ));
                }
                eventPublisher.publishEvent(new WhatsAppEvents.MessageSent(
                        tenantId, conversation.getId(), msg.getId(), res.providerMessageId(), "UTILITY", now
                ));
                auditService.record(tenantId, "SYSTEM", "booking-notifier", "BOOKING_NOTIFICATION_SENT",
                        "MESSAGE", msg.getId().toString(), Map.of("idempotencyKey", idempotencyKey, "type", msgType));
            } else {
                msg.markFailed(res.errorCode(), res.errorMessage(), now);
                deliveryEventRepository.save(new MessageDeliveryEventEntity(
                        UUID.randomUUID(), tenantId, msg.getId(), "FAILED", now, res.errorCode(), res.errorMessage(), now
                ));
            }
            messageRepository.save(msg);
        } catch (Exception ex) {
            log.warn("Booking notification dispatch skipped/failed for key={}: {}", idempotencyKey, ex.getMessage());
        }
    }

    private String formatWhen(Instant instant, String tz) {
        ZoneId zone;
        try {
            zone = ZoneId.of(tz == null || tz.isBlank() ? "UTC" : tz);
        } catch (Exception ex) {
            zone = ZoneId.of("UTC");
        }
        return instant.atZone(zone).format(LOCAL_FMT);
    }
}
