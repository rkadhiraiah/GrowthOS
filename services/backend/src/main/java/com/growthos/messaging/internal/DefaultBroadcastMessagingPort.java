package com.growthos.messaging.internal;

import com.growthos.messaging.api.BroadcastMessagingPort;
import com.growthos.messaging.api.WhatsAppEvents;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.crypto.SecretCipher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
class DefaultBroadcastMessagingPort implements BroadcastMessagingPort {

    private final ChannelConnectionRepository channelRepository;
    private final MessageTemplateRepository templateRepository;
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final MessageDeliveryEventRepository deliveryEventRepository;
    private final MessagingUsageRepository usageRepository;
    private final ConsentService consentService;
    private final SecretCipher secretCipher;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;
    private final Map<String, WhatsAppAdapter> adapters;
    private final boolean liveBroadcastEnabled;

    DefaultBroadcastMessagingPort(
            ChannelConnectionRepository channelRepository,
            MessageTemplateRepository templateRepository,
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            MessageDeliveryEventRepository deliveryEventRepository,
            MessagingUsageRepository usageRepository,
            ConsentService consentService,
            SecretCipher secretCipher,
            AuditService auditService,
            ApplicationEventPublisher eventPublisher,
            List<WhatsAppAdapter> adapterList,
            @Value("${growthos.broadcast.live-enabled:false}") boolean liveBroadcastEnabled
    ) {
        this.channelRepository = channelRepository;
        this.templateRepository = templateRepository;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.deliveryEventRepository = deliveryEventRepository;
        this.usageRepository = usageRepository;
        this.consentService = consentService;
        this.secretCipher = secretCipher;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
        this.liveBroadcastEnabled = liveBroadcastEnabled;
        this.adapters = adapterList.stream().collect(Collectors.toMap(WhatsAppAdapter::providerCode, a -> a));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ChannelInfo> findChannel(UUID tenantId, UUID channelConnectionId) {
        return channelRepository.findByTenantIdAndId(tenantId, channelConnectionId)
                .map(c -> new ChannelInfo(
                        c.getId(), c.getProvider(), c.getStatus(),
                        MockWhatsAppAdapter.CODE.equals(c.getProvider()), c.getApiVersion(), c.getPhoneNumberId()
                ));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TemplateInfo> findTemplate(UUID tenantId, UUID templateId) {
        return templateRepository.findById(templateId)
                .filter(t -> t.getTenantId().equals(tenantId))
                .map(t -> new TemplateInfo(
                        t.getId(), t.getChannelConnectionId(), t.getTemplateName(), t.getLanguage(),
                        t.getCategory(), t.getBodyTemplate(), t.getApprovalStatus(),
                        t.getEstimatedUnitCostMinor(), t.getCurrency().trim()
                ));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasActiveMarketingConsent(UUID tenantId, UUID customerId, String channel) {
        return consentService.hasActiveMarketingConsent(tenantId, customerId, channel);
    }

    @Override
    @Transactional
    public DispatchResult dispatchTemplateMessage(DispatchCommand cmd) {
        // 1. Idempotency protection: never send twice for the same broadcast idempotency key.
        var existing = messageRepository.findByTenantIdAndIdempotencyKey(cmd.tenantId(), cmd.idempotencyKey());
        if (existing.isPresent()) {
            MessageEntity prev = existing.get();
            if ("FAILED".equals(prev.getStatus())) {
                if ("AMBIGUOUS_TIMEOUT".equals(prev.getErrorCode())) {
                    return new DispatchResult(DispatchOutcome.AMBIGUOUS_OUTCOME, prev.getId(), prev.getProviderMessageId(), prev.getErrorCode(), prev.getErrorMessage());
                }
                return new DispatchResult(DispatchOutcome.NON_RETRYABLE_FAILURE, prev.getId(), prev.getProviderMessageId(), prev.getErrorCode(), prev.getErrorMessage());
            }
            return new DispatchResult(DispatchOutcome.SENT, prev.getId(), prev.getProviderMessageId(), null, null);
        }

        // 2. Final consent recheck immediately before sending.
        if (!consentService.hasActiveMarketingConsent(cmd.tenantId(), cmd.customerId(), "WHATSAPP")) {
            auditService.recordSecurityEvent(cmd.tenantId(), "SYSTEM", "broadcast-dispatcher",
                    "BROADCAST_SEND_BLOCKED_NO_CONSENT", "CUSTOMER", cmd.customerId().toString(),
                    Map.of("idempotencyKey", cmd.idempotencyKey()));
            return new DispatchResult(DispatchOutcome.SKIPPED_NO_CONSENT, null, null, "NO_CONSENT", "Customer marketing consent missing or withdrawn.");
        }

        ChannelConnectionEntity channel = channelRepository.findByTenantIdAndId(cmd.tenantId(), cmd.channelConnectionId()).orElse(null);
        if (channel == null || !"ACTIVE".equals(channel.getStatus())) {
            return new DispatchResult(DispatchOutcome.NON_RETRYABLE_FAILURE, null, null, "CHANNEL_INACTIVE", "WhatsApp channel is inactive or missing.");
        }

        // 3. Hard safety gate: live META_CLOUD broadcasts remain disabled unless explicitly enabled.
        if (MetaWhatsAppAdapter.CODE.equals(channel.getProvider()) && !liveBroadcastEnabled) {
            return new DispatchResult(DispatchOutcome.NON_RETRYABLE_FAILURE, null, null, "LIVE_SEND_DISABLED",
                    "Live META_CLOUD broadcast sending is disabled by default.");
        }

        WhatsAppAdapter adapter = adapters.get(channel.getProvider());
        if (adapter == null) {
            return new DispatchResult(DispatchOutcome.NON_RETRYABLE_FAILURE, null, null, "NO_ADAPTER", "No adapter registered.");
        }

        Instant now = Instant.now();
        ConversationEntity conversation = conversationRepository
                .findByTenantIdAndChannelConnectionIdAndCustomerId(cmd.tenantId(), channel.getId(), cmd.customerId())
                .orElseGet(() -> conversationRepository.save(
                        new ConversationEntity(UUID.randomUUID(), cmd.tenantId(), channel.getId(), cmd.customerId(), now)
                ));

        MessageEntity message = messageRepository.save(new MessageEntity(
                UUID.randomUUID(), cmd.tenantId(), conversation.getId(), "OUTBOUND", null,
                "TEMPLATE", "MARKETING", cmd.templateName(), cmd.renderedBody(), "QUEUED",
                cmd.idempotencyKey(), null, now
        ));

        WhatsAppAdapter.SendResult res;
        try {
            res = adapter.sendMessage(new WhatsAppAdapter.SendCommand(
                    channel.getApiVersion(), channel.getPhoneNumberId(),
                    secretCipher.decrypt(channel.getEncryptedAccessToken()),
                    cmd.customerPhone(), "TEMPLATE", cmd.renderedBody(),
                    cmd.templateName(), cmd.templateLanguage(), message.getId().toString()
            ));
        } catch (Exception ex) {
            // Ambiguous outcome (e.g., network timeout after request write): DO NOT blindly retry!
            message.markFailed("AMBIGUOUS_TIMEOUT", ex.getMessage(), now);
            messageRepository.save(message);
            return new DispatchResult(DispatchOutcome.AMBIGUOUS_OUTCOME, message.getId(), null, "AMBIGUOUS_TIMEOUT", ex.getMessage());
        }

        if (res.success()) {
            message.markSent(res.providerMessageId(), now);
            messageRepository.save(message);
            conversation.recordOutbound(cmd.renderedBody(), now);
            conversationRepository.save(conversation);
            deliveryEventRepository.save(new MessageDeliveryEventEntity(
                    UUID.randomUUID(), cmd.tenantId(), message.getId(), "SENT", now, null, null, now
            ));
            if (!usageRepository.existsByTenantIdAndMessageId(cmd.tenantId(), message.getId())) {
                usageRepository.save(new MessagingUsageEntity(
                        UUID.randomUUID(), cmd.tenantId(), message.getId(), channel.getId(),
                        "MARKETING", "OUTBOUND", Math.max(0L, cmd.estimatedCostMinor()), cmd.currency(), now
                ));
            }
            eventPublisher.publishEvent(new WhatsAppEvents.MessageSent(
                    cmd.tenantId(), conversation.getId(), message.getId(), res.providerMessageId(), "MARKETING", now
            ));
            return new DispatchResult(DispatchOutcome.SENT, message.getId(), res.providerMessageId(), null, null);
        }

        message.markFailed(res.errorCode(), res.errorMessage(), now);
        messageRepository.save(message);
        deliveryEventRepository.save(new MessageDeliveryEventEntity(
                UUID.randomUUID(), cmd.tenantId(), message.getId(), "FAILED", now, res.errorCode(), res.errorMessage(), now
        ));
        return new DispatchResult(
                res.retryable() ? DispatchOutcome.RETRYABLE_FAILURE : DispatchOutcome.NON_RETRYABLE_FAILURE,
                message.getId(), null, res.errorCode(), res.errorMessage()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> getMessageStatus(UUID tenantId, UUID messageId) {
        return messageRepository.findByTenantIdAndId(tenantId, messageId).map(MessageEntity::getStatus);
    }
}
