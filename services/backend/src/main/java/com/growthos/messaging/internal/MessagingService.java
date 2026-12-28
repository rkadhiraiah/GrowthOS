package com.growthos.messaging.internal;

import com.growthos.crm.api.CrmMessagingPort;
import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.messaging.api.WhatsAppEvents;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.crypto.SecretCipher;
import com.growthos.shared.tenant.TenantContextHolder;
import com.growthos.shared.util.PhoneNormalizer;
import com.growthos.shared.web.ConflictException;
import com.growthos.shared.web.PageResponse;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.env.Environment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class MessagingService {

    private static final Logger log = LoggerFactory.getLogger(MessagingService.class);
    private static final Duration SERVICE_WINDOW = Duration.ofHours(24);
    private static final Set<String> CONVERSATION_STATUSES = Set.of("OPEN", "PENDING", "RESOLVED", "HANDED_OFF");
    private static final Set<String> DELIVERY_STATUSES = Set.of("SENT", "DELIVERED", "READ", "FAILED");

    private final ChannelConnectionService channelService;
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final MessageDeliveryEventRepository deliveryEventRepository;
    private final WebhookEventRepository webhookEventRepository;
    private final MessageTemplateRepository templateRepository;
    private final MessagingUsageRepository usageRepository;
    private final ConsentService consentService;
    private final CrmMessagingPort crmPort;
    private final TenantAuthorizationService tenantAuth;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;
    private final Map<String, WhatsAppAdapter> adapters;
    private final Environment environment;
    private final ObjectMapper objectMapper = new ObjectMapper();

    MessagingService(
            ChannelConnectionService channelService,
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            MessageDeliveryEventRepository deliveryEventRepository,
            WebhookEventRepository webhookEventRepository,
            MessageTemplateRepository templateRepository,
            MessagingUsageRepository usageRepository,
            ConsentService consentService,
            CrmMessagingPort crmPort,
            TenantAuthorizationService tenantAuth,
            AuditService auditService,
            ApplicationEventPublisher eventPublisher,
            List<WhatsAppAdapter> adapterList,
            Environment environment
    ) {
        this.channelService = channelService;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.deliveryEventRepository = deliveryEventRepository;
        this.webhookEventRepository = webhookEventRepository;
        this.templateRepository = templateRepository;
        this.usageRepository = usageRepository;
        this.consentService = consentService;
        this.crmPort = crmPort;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
        this.environment = environment;
        this.adapters = adapterList.stream().collect(java.util.stream.Collectors.toMap(WhatsAppAdapter::providerCode, a -> a));
    }

    public boolean verifyWebhookChallenge(String channelKey, String mode, String verifyToken) {
        if (!"subscribe".equals(mode) || verifyToken == null || verifyToken.isBlank()) {
            return false;
        }
        try {
            ChannelConnectionEntity channel = channelService.requireChannelByKey(channelKey);
            String providedHash = SecretCipher.sha256Hex(verifyToken.trim());
            return WebhookSignatureVerifier.constantTimeEquals(channel.getVerifyTokenHash(), providedHash);
        } catch (ResourceNotFoundException ex) {
            return false;
        }
    }

    @Transactional
    public MessagingDtos.WebhookProcessResponse processWebhook(String channelKey, byte[] rawBody, String signatureHeader) {
        ChannelConnectionEntity channel = channelService.requireChannelByKey(channelKey);
        String appSecret = channelService.decryptSecret(channel.getEncryptedAppSecret());
        if (!WebhookSignatureVerifier.verifyHmacSha256(rawBody, signatureHeader, appSecret)) {
            auditService.recordSecurityEvent(channel.getTenantId(), "SYSTEM", "whatsapp-webhook",
                    "WEBHOOK_SIGNATURE_INVALID", "CHANNEL_CONNECTION", channel.getId().toString(),
                    Map.of("channelKey", channelKey));
            log.warn("Rejected WhatsApp webhook with invalid signature for channelKey={}", channelKey);
            throw new WebhookSignatureException("Invalid webhook signature.");
        }

        UUID tenantId = channel.getTenantId();
        String rawString = new String(rawBody, StandardCharsets.UTF_8);
        String payloadSha = SecretCipher.sha256Hex(rawString);
        JsonNode root;
        try {
            root = objectMapper.readTree(rawString);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Malformed webhook JSON payload.");
        }

        TenantContextHolder.setTenantId(tenantId);
        try {
            int processed = 0;
            int duplicates = 0;
            int statusUpdates = 0;
            Instant now = Instant.now();
            Instant retention = now.plus(30, ChronoUnit.DAYS);

            JsonNode entries = root.path("entry");
            if (!entries.isArray()) {
                return new MessagingDtos.WebhookProcessResponse("IGNORED", 0, 0, 0);
            }

            for (JsonNode entry : entries) {
                for (JsonNode change : entry.path("changes")) {
                    JsonNode value = change.path("value");
                    String metadataPhoneId = value.path("metadata").path("phone_number_id").asString("");
                    if (!metadataPhoneId.isBlank() && !metadataPhoneId.equals(channel.getPhoneNumberId())) {
                        auditService.recordSecurityEvent(tenantId, "SYSTEM", "whatsapp-webhook",
                                "WEBHOOK_PHONE_MISMATCH", "CHANNEL_CONNECTION", channel.getId().toString(),
                                Map.of("channelKey", channelKey));
                        throw new WebhookSignatureException("Webhook phone_number_id does not match channel.");
                    }

                    // 1. Inbound messages
                    JsonNode contacts = value.path("contacts");
                    String contactName = contacts.isArray() && !contacts.isEmpty()
                            ? contacts.get(0).path("profile").path("name").asString(null) : null;

                    for (JsonNode msg : value.path("messages")) {
                        String providerMsgId = msg.path("id").asString("");
                        if (providerMsgId.isBlank()) continue;

                        String idemKey = "msg:" + providerMsgId;
                        if (webhookEventRepository.existsByChannelConnectionIdAndIdempotencyKey(channel.getId(), idemKey)
                                || messageRepository.findByTenantIdAndProviderMessageId(tenantId, providerMsgId).isPresent()) {
                            duplicates++;
                            continue;
                        }

                        String fromPhone = PhoneNormalizer.normalize(msg.path("from").asString(""));
                        String bodyText = extractMessageBody(msg);
                        String msgType = msg.path("type").asString("text").toUpperCase(Locale.ROOT);
                        if (!Set.of("TEXT", "INTERACTIVE", "MEDIA", "TEMPLATE").contains(msgType)) {
                            msgType = "TEXT";
                        }

                        processInboundMessage(channel, providerMsgId, fromPhone, contactName, msgType, bodyText, now);
                        webhookEventRepository.save(new WebhookEventEntity(
                                UUID.randomUUID(), tenantId, channel.getId(), idemKey,
                                "MESSAGE", true, "PROCESSED", payloadSha, null, now, retention
                        ));
                        processed++;
                    }

                    // 2. Delivery status receipts
                    for (JsonNode statusNode : value.path("statuses")) {
                        String providerMsgId = statusNode.path("id").asString("");
                        String rawStatus = statusNode.path("status").asString("").toUpperCase(Locale.ROOT);
                        if (providerMsgId.isBlank() || !DELIVERY_STATUSES.contains(rawStatus)) continue;

                        String idemKey = "status:" + providerMsgId + ":" + rawStatus;
                        if (webhookEventRepository.existsByChannelConnectionIdAndIdempotencyKey(channel.getId(), idemKey)) {
                            duplicates++;
                            continue;
                        }

                        String errCode = null;
                        String errDetail = null;
                        JsonNode errs = statusNode.path("errors");
                        if (errs.isArray() && !errs.isEmpty()) {
                            errCode = errs.get(0).path("code").asString(null);
                            errDetail = errs.get(0).path("title").asString(null);
                        }

                        applyDeliveryReceipt(tenantId, providerMsgId, rawStatus, errCode, errDetail, now);
                        webhookEventRepository.save(new WebhookEventEntity(
                                UUID.randomUUID(), tenantId, channel.getId(), idemKey,
                                "STATUS", true, "PROCESSED", payloadSha, null, now, retention
                        ));
                        statusUpdates++;
                    }
                }
            }
            return new MessagingDtos.WebhookProcessResponse("OK", processed, duplicates, statusUpdates);
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional
    public MessagingDtos.MessageResponse simulateMockInbound(
            AuthenticatedUser actor, UUID tenantId, UUID channelId, String fromPhone, String senderName, String textBody
    ) {
        if (Arrays.asList(environment.getActiveProfiles()).contains("prod")) {
            throw new IllegalStateException("Mock inbound simulation is disabled in production.");
        }
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        ChannelConnectionEntity channel = channelService.requireTenantChannel(tenantId, channelId);
        if (!MockWhatsAppAdapter.CODE.equals(channel.getProvider())) {
            throw new ConflictException("Inbound simulation is only permitted on MOCK_WHATSAPP channels.");
        }
        String normalizedPhone = PhoneNormalizer.normalize(fromPhone);
        String mockMsgId = "wamid.in." + UUID.randomUUID().toString().replace("-", "");
        MessageEntity saved = processInboundMessage(channel, mockMsgId, normalizedPhone, senderName, "TEXT", textBody, Instant.now());
        return toMessageResponse(saved);
    }

    private MessageEntity processInboundMessage(
            ChannelConnectionEntity channel, String providerMsgId, String fromPhone,
            String senderName, String messageType, String bodyText, Instant now
    ) {
        UUID tenantId = channel.getTenantId();
        CrmMessagingPort.CustomerMatch match = crmPort.findOrCreateCustomerByPhone(tenantId, fromPhone, senderName, "WhatsApp");
        eventPublisher.publishEvent(new WhatsAppEvents.CustomerIdentified(tenantId, match.customerId(), match.created(), now));

        ConversationEntity conversation = conversationRepository
                .findByTenantIdAndChannelConnectionIdAndCustomerId(tenantId, channel.getId(), match.customerId())
                .orElse(null);

        boolean isNewConversation = false;
        if (conversation == null) {
            conversation = new ConversationEntity(UUID.randomUUID(), tenantId, channel.getId(), match.customerId(), now);
            conversationRepository.save(conversation);
            isNewConversation = true;
            eventPublisher.publishEvent(new WhatsAppEvents.ConversationStarted(tenantId, conversation.getId(), match.customerId(), now));
        }

        conversation.recordInbound(bodyText, now);
        if (isNewConversation && channel.isAutoCreateLead() && conversation.getLeadId() == null) {
            String title = "WhatsApp enquiry from " + match.fullName();
            UUID leadId = crmPort.createLeadFromInbound(tenantId, match.customerId(), title, bodyText, "WhatsApp");
            conversation.attachLead(leadId, now);
            eventPublisher.publishEvent(new WhatsAppEvents.LeadCaptured(tenantId, leadId, match.customerId(), conversation.getId(), "WhatsApp", now));
        }
        conversationRepository.save(conversation);

        MessageEntity message = new MessageEntity(
                UUID.randomUUID(), tenantId, conversation.getId(), "INBOUND", providerMsgId,
                messageType, "SERVICE", null, bodyText, "DELIVERED", null, null, now
        );
        messageRepository.save(message);

        // Process opt-out keywords automatically without AI.
        consentService.handleInboundOptOutIfMatched(tenantId, match.customerId(), bodyText, now);

        eventPublisher.publishEvent(new WhatsAppEvents.MessageReceived(
                tenantId, conversation.getId(), message.getId(), match.customerId(), providerMsgId, now
        ));
        return message;
    }

    private void applyDeliveryReceipt(UUID tenantId, String providerMsgId, String nextStatus, String errCode, String errDetail, Instant now) {
        messageRepository.findByTenantIdAndProviderMessageId(tenantId, providerMsgId).ifPresent(msg -> {
            if (msg.applyDeliveryStatus(nextStatus, errCode, errDetail, now)) {
                messageRepository.save(msg);
                deliveryEventRepository.save(new MessageDeliveryEventEntity(
                        UUID.randomUUID(), tenantId, msg.getId(), nextStatus, now, errCode, errDetail, now
                ));
                if ("FAILED".equals(nextStatus)) {
                    eventPublisher.publishEvent(new WhatsAppEvents.MessageFailed(tenantId, msg.getId(), errCode, errDetail, now));
                } else {
                    eventPublisher.publishEvent(new WhatsAppEvents.MessageDelivered(tenantId, msg.getId(), nextStatus, now));
                }
            }
        });
    }

    @Transactional
    public MessagingDtos.MessageResponse sendMessage(
            AuthenticatedUser actor,
            UUID tenantId,
            UUID conversationId,
            String messageTypeRaw,
            String categoryRaw,
            String textBody,
            String templateName,
            String templateLanguage,
            String idempotencyKey
    ) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            if (idempotencyKey != null && !idempotencyKey.isBlank()) {
                var existing = messageRepository.findByTenantIdAndIdempotencyKey(tenantId, idempotencyKey.trim());
                if (existing.isPresent()) {
                    return toMessageResponse(existing.get());
                }
            }

            ConversationEntity conversation = conversationRepository.findByTenantIdAndId(tenantId, conversationId)
                    .orElseThrow(() -> new ResourceNotFoundException("Conversation not found."));
            ChannelConnectionEntity channel = channelService.requireTenantChannel(tenantId, conversation.getChannelConnectionId());
            if (!"ACTIVE".equals(channel.getStatus())) {
                throw new ConflictException("WhatsApp channel is not active.");
            }
            CrmMessagingPort.CustomerMatch customer = crmPort.findCustomer(tenantId, conversation.getCustomerId())
                    .orElseThrow(() -> new ResourceNotFoundException("Linked customer not found."));
            if (customer.phone() == null || customer.phone().isBlank()) {
                throw new ConflictException("Customer does not have a valid phone number.");
            }

            String messageType = (messageTypeRaw == null || messageTypeRaw.isBlank()) ? "TEXT" : messageTypeRaw.trim().toUpperCase(Locale.ROOT);
            String category = (categoryRaw == null || categoryRaw.isBlank())
                    ? ("TEMPLATE".equals(messageType) ? "UTILITY" : "SERVICE")
                    : categoryRaw.trim().toUpperCase(Locale.ROOT);

            Instant now = Instant.now();
            boolean inWindow = isWithinServiceWindow(conversation.getLastCustomerMessageAt(), now);

            // Enforce 24-hour customer service window for non-template messages.
            if (!"TEMPLATE".equals(messageType) && !inWindow) {
                throw new ConflictException("Outside the 24-hour WhatsApp service window. Use an approved template message.");
            }

            // Enforce approved template rules.
            long estimatedCostMinor = estimateCostMinor(category);
            String currency = "INR";
            String resolvedBody = textBody;
            if ("TEMPLATE".equals(messageType)) {
                if (templateName == null || templateName.isBlank()) {
                    throw new IllegalArgumentException("templateName is required for TEMPLATE messages.");
                }
                String lang = (templateLanguage == null || templateLanguage.isBlank()) ? "en" : templateLanguage.trim();
                MessageTemplateEntity tpl = templateRepository
                        .findByTenantIdAndChannelConnectionIdAndTemplateNameAndLanguage(tenantId, channel.getId(), templateName.trim(), lang)
                        .orElseThrow(() -> new ResourceNotFoundException("Template not found for this channel."));
                if (!"APPROVED".equals(tpl.getApprovalStatus())) {
                    throw new ConflictException("Template must be APPROVED before sending.");
                }
                category = tpl.getCategory();
                estimatedCostMinor = tpl.getEstimatedUnitCostMinor();
                currency = tpl.getCurrency().trim();
                resolvedBody = (textBody == null || textBody.isBlank()) ? tpl.getBodyTemplate() : textBody;
            } else if (textBody == null || textBody.isBlank()) {
                throw new IllegalArgumentException("Message body is required.");
            }

            // Enforce explicit marketing consent & suppression check.
            if ("MARKETING".equals(category) && !consentService.hasActiveMarketingConsent(tenantId, customer.customerId(), "WHATSAPP")) {
                auditService.recordSecurityEvent(tenantId, "USER", actor.userId().toString(),
                        "MARKETING_SEND_BLOCKED_NO_CONSENT", "CONVERSATION", conversationId.toString(),
                        Map.of("customerId", customer.customerId().toString()));
                throw new ConflictException("Customer has not opted in to WhatsApp marketing messages (or has opted out).");
            }

            MessageEntity message = new MessageEntity(
                    UUID.randomUUID(), tenantId, conversationId, "OUTBOUND", null,
                    messageType, category, templateName, resolvedBody, "QUEUED",
                    (idempotencyKey == null || idempotencyKey.isBlank()) ? null : idempotencyKey.trim(),
                    actor.userId(), now
            );
            messageRepository.save(message);

            WhatsAppAdapter adapter = adapters.get(channel.getProvider());
            if (adapter == null) {
                throw new IllegalStateException("No WhatsApp adapter registered for provider " + channel.getProvider());
            }

            String token = channelService.decryptSecret(channel.getEncryptedAccessToken());
            WhatsAppAdapter.SendCommand cmd = new WhatsAppAdapter.SendCommand(
                    channel.getApiVersion(), channel.getPhoneNumberId(), token,
                    customer.phone(), messageType, resolvedBody, templateName, templateLanguage,
                    message.getId().toString()
            );

            // Retry once on transient retryable provider failures (429 / 5xx).
            WhatsAppAdapter.SendResult result = adapter.sendMessage(cmd);
            if (!result.success() && result.retryable()) {
                result = adapter.sendMessage(cmd);
            }

            if (result.success()) {
                message.markSent(result.providerMessageId(), now);
                conversation.recordOutbound(resolvedBody, now);
                conversationRepository.save(conversation);
                deliveryEventRepository.save(new MessageDeliveryEventEntity(
                        UUID.randomUUID(), tenantId, message.getId(), "SENT", now, null, null, now
                ));
                if (!usageRepository.existsByTenantIdAndMessageId(tenantId, message.getId())) {
                    usageRepository.save(new MessagingUsageEntity(
                            UUID.randomUUID(), tenantId, message.getId(), channel.getId(),
                            category, "OUTBOUND", estimatedCostMinor, currency, now
                    ));
                }
                eventPublisher.publishEvent(new WhatsAppEvents.MessageSent(
                        tenantId, conversationId, message.getId(), result.providerMessageId(), category, now
                ));
                auditService.record(tenantId, "USER", actor.userId().toString(), "WHATSAPP_MESSAGE_SENT",
                        "MESSAGE", message.getId().toString(), Map.of("category", category, "type", messageType));
            } else {
                message.markFailed(result.errorCode(), result.errorMessage(), now);
                deliveryEventRepository.save(new MessageDeliveryEventEntity(
                        UUID.randomUUID(), tenantId, message.getId(), "FAILED", now, result.errorCode(), result.errorMessage(), now
                ));
                eventPublisher.publishEvent(new WhatsAppEvents.MessageFailed(
                        tenantId, message.getId(), result.errorCode(), result.errorMessage(), now
                ));
                auditService.record(tenantId, "USER", actor.userId().toString(), "WHATSAPP_MESSAGE_FAILED",
                        "MESSAGE", message.getId().toString(), Map.of("errorCode", result.errorCode() == null ? "" : result.errorCode()));
            }
            messageRepository.save(message);
            return toMessageResponse(message);
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<MessagingDtos.ConversationResponse> listConversations(AuthenticatedUser actor, UUID tenantId, String statusFilter, int page, int size) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        PageRequest pageable = PageRequest.of(PageResponse.clampPage(page), PageResponse.clampSize(size));
        Page<ConversationEntity> res = (statusFilter == null || statusFilter.isBlank())
                ? conversationRepository.findByTenantIdOrderByLastMessageAtDesc(tenantId, pageable)
                : conversationRepository.findByTenantIdAndStatusOrderByLastMessageAtDesc(tenantId, statusFilter.trim().toUpperCase(Locale.ROOT), pageable);
        return new PageResponse<>(
                res.getContent().stream().map(c -> toConversationResponse(tenantId, c)).toList(),
                res.getNumber(), res.getSize(), res.getTotalElements(), res.getTotalPages()
        );
    }

    @Transactional(readOnly = true)
    public MessagingDtos.ConversationResponse getConversation(AuthenticatedUser actor, UUID tenantId, UUID conversationId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        ConversationEntity conv = conversationRepository.findByTenantIdAndId(tenantId, conversationId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation not found."));
        return toConversationResponse(tenantId, conv);
    }

    @Transactional
    public MessagingDtos.ConversationResponse updateConversationStatus(AuthenticatedUser actor, UUID tenantId, UUID conversationId, String statusRaw) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        String nextStatus = statusRaw.trim().toUpperCase(Locale.ROOT);
        if (!CONVERSATION_STATUSES.contains(nextStatus)) {
            throw new IllegalArgumentException("Invalid conversation status: " + statusRaw);
        }
        ConversationEntity conv = conversationRepository.findByTenantIdAndId(tenantId, conversationId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation not found."));
        conv.updateStatus(nextStatus, Instant.now());
        conversationRepository.save(conv);
        auditService.record(tenantId, "USER", actor.userId().toString(), "CONVERSATION_STATUS_UPDATED",
                "CONVERSATION", conversationId.toString(), Map.of("status", nextStatus));
        return toConversationResponse(tenantId, conv);
    }

    @Transactional(readOnly = true)
    public PageResponse<MessagingDtos.MessageResponse> listMessages(AuthenticatedUser actor, UUID tenantId, UUID conversationId, int page, int size) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        conversationRepository.findByTenantIdAndId(tenantId, conversationId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation not found."));
        Page<MessageEntity> res = messageRepository.findByTenantIdAndConversationIdOrderByCreatedAtAsc(
                tenantId, conversationId, PageRequest.of(PageResponse.clampPage(page), PageResponse.clampSize(size))
        );
        return new PageResponse<>(
                res.getContent().stream().map(this::toMessageResponse).toList(),
                res.getNumber(), res.getSize(), res.getTotalElements(), res.getTotalPages()
        );
    }

    @Transactional(readOnly = true)
    public List<MessagingDtos.TemplateResponse> listTemplates(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return templateRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(this::toTemplateResponse).toList();
    }

    @Transactional
    public MessagingDtos.TemplateResponse createTemplate(
            AuthenticatedUser actor, UUID tenantId, UUID channelId, String templateName,
            String language, String category, String bodyTemplate, String approvalStatus,
            long estimatedUnitCostMinor, String currency
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        channelService.requireTenantChannel(tenantId, channelId);
        String safeLang = (language == null || language.isBlank()) ? "en" : language.trim().toLowerCase(Locale.ROOT);
        String safeCat = category.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("MARKETING", "UTILITY", "AUTHENTICATION").contains(safeCat)) {
            throw new IllegalArgumentException("Invalid template category.");
        }
        String safeApproval = (approvalStatus == null || approvalStatus.isBlank()) ? "DRAFT" : approvalStatus.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("DRAFT", "PENDING", "APPROVED", "REJECTED").contains(safeApproval)) {
            throw new IllegalArgumentException("Invalid template approval status.");
        }
        if (templateRepository.findByTenantIdAndChannelConnectionIdAndTemplateNameAndLanguage(tenantId, channelId, templateName.trim(), safeLang).isPresent()) {
            throw new ConflictException("Template already exists for this channel and language.");
        }
        MessageTemplateEntity entity = new MessageTemplateEntity(
                UUID.randomUUID(), tenantId, channelId, templateName.trim(), safeLang, safeCat,
                bodyTemplate.trim(), safeApproval, Math.max(0, estimatedUnitCostMinor),
                (currency == null || currency.isBlank()) ? "INR" : currency.trim().toUpperCase(Locale.ROOT),
                Instant.now()
        );
        templateRepository.save(entity);
        auditService.record(tenantId, "USER", actor.userId().toString(), "WHATSAPP_TEMPLATE_CREATED",
                "MESSAGE_TEMPLATE", entity.getId().toString(), Map.of("templateName", entity.getTemplateName(), "category", safeCat));
        return toTemplateResponse(entity);
    }

    @Transactional(readOnly = true)
    public MessagingDtos.MessagingSummaryResponse summarize(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        List<MessagingDtos.CurrencyCostTotal> costs = usageRepository.sumEstimatedCostByCurrency(tenantId).stream()
                .map(row -> new MessagingDtos.CurrencyCostTotal(row[0].toString().trim(), ((Number) row[1]).longValue(), true))
                .toList();
        return new MessagingDtos.MessagingSummaryResponse(
                channelService.listChannels(actor, tenantId).stream().filter(c -> "ACTIVE".equals(c.status())).count(),
                conversationRepository.countByTenantIdAndStatus(tenantId, "OPEN"),
                conversationRepository.countByTenantIdAndStatus(tenantId, "HANDED_OFF"),
                messageRepository.countByTenantIdAndDirection(tenantId, "INBOUND"),
                messageRepository.countByTenantIdAndDirection(tenantId, "OUTBOUND"),
                messageRepository.countByTenantIdAndStatus(tenantId, "DELIVERED") + messageRepository.countByTenantIdAndStatus(tenantId, "READ"),
                messageRepository.countByTenantIdAndStatus(tenantId, "FAILED"),
                consentRepositoryCount(tenantId),
                costs
        );
    }

    private long consentRepositoryCount(UUID tenantId) {
        return consentService.countSuppressed(tenantId);
    }

    private boolean isWithinServiceWindow(Instant lastCustomerMessageAt, Instant now) {
        return lastCustomerMessageAt != null && Duration.between(lastCustomerMessageAt, now).compareTo(SERVICE_WINDOW) <= 0;
    }

    private long estimateCostMinor(String category) {
        return switch (category) {
            case "MARKETING" -> 86L;
            case "UTILITY", "AUTHENTICATION" -> 12L;
            default -> 0L;
        };
    }

    private String extractMessageBody(JsonNode msg) {
        if (msg.has("text") && msg.path("text").has("body")) {
            return msg.path("text").path("body").asString("");
        }
        if (msg.has("interactive")) {
            JsonNode inter = msg.path("interactive");
            if (inter.has("button_reply")) return inter.path("button_reply").path("title").asString("");
            if (inter.has("list_reply")) return inter.path("list_reply").path("title").asString("");
        }
        return "[non-text message]";
    }

    private MessagingDtos.ConversationResponse toConversationResponse(UUID tenantId, ConversationEntity c) {
        CrmMessagingPort.CustomerMatch cust = crmPort.findCustomer(tenantId, c.getCustomerId()).orElse(null);
        ChannelConnectionEntity ch = channelService.requireTenantChannel(tenantId, c.getChannelConnectionId());
        boolean inWindow = isWithinServiceWindow(c.getLastCustomerMessageAt(), Instant.now());
        boolean hasMktConsent = consentService.hasActiveMarketingConsent(tenantId, c.getCustomerId(), "WHATSAPP");
        return new MessagingDtos.ConversationResponse(
                c.getId(), c.getChannelConnectionId(), ch.getDisplayName(), ch.getProvider(),
                c.getCustomerId(),
                cust == null ? "Unknown" : cust.fullName(),
                cust == null ? null : cust.phone(),
                cust == null ? null : cust.email(),
                c.getLeadId(), c.getStatus(),
                c.getLastCustomerMessageAt(), c.getLastMessageAt(), c.getLastMessagePreview(),
                c.getUnreadCount(), inWindow, hasMktConsent
        );
    }

    private MessagingDtos.MessageResponse toMessageResponse(MessageEntity m) {
        return new MessagingDtos.MessageResponse(
                m.getId(), m.getConversationId(), m.getDirection(), m.getProviderMessageId(),
                m.getMessageType(), m.getCategory(), m.getTemplateName(), m.getBodyText(),
                m.getStatus(), m.getErrorCode(), m.getErrorMessage(), m.getSentByUserId(), m.getCreatedAt()
        );
    }

    private MessagingDtos.TemplateResponse toTemplateResponse(MessageTemplateEntity t) {
        return new MessagingDtos.TemplateResponse(
                t.getId(), t.getChannelConnectionId(), t.getTemplateName(), t.getLanguage(),
                t.getCategory(), t.getBodyTemplate(), t.getApprovalStatus(),
                t.getEstimatedUnitCostMinor(), t.getCurrency().trim()
        );
    }

    static class WebhookSignatureException extends RuntimeException {
        WebhookSignatureException(String message) {
            super(message);
        }
    }
}
