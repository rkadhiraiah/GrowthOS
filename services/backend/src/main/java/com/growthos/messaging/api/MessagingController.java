package com.growthos.messaging.api;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.messaging.internal.ChannelConnectionService;
import com.growthos.messaging.internal.ConsentService;
import com.growthos.messaging.internal.MessagingDtos;
import com.growthos.messaging.internal.MessagingService;
import com.growthos.shared.web.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/messaging")
public class MessagingController {

    private final ChannelConnectionService channelService;
    private final MessagingService messagingService;
    private final ConsentService consentService;

    public MessagingController(
            ChannelConnectionService channelService,
            MessagingService messagingService,
            ConsentService consentService
    ) {
        this.channelService = channelService;
        this.messagingService = messagingService;
        this.consentService = consentService;
    }

    @GetMapping("/channels")
    public List<MessagingDtos.ChannelResponse> listChannels(Authentication auth, @PathVariable UUID tenantId) {
        return channelService.listChannels(currentUser(auth), tenantId);
    }

    @PostMapping("/channels")
    public ResponseEntity<MessagingDtos.ChannelResponse> createChannel(
            Authentication auth,
            @PathVariable UUID tenantId,
            @Valid @RequestBody CreateChannelRequest request
    ) {
        boolean autoLead = request.autoCreateLead() == null || request.autoCreateLead();
        MessagingDtos.ChannelResponse created = channelService.createChannel(
                currentUser(auth), tenantId,
                request.channelKey(), request.provider(), request.displayName(),
                request.wabaId(), request.phoneNumberId(), request.displayPhone(),
                request.apiVersion(), request.accessToken(), request.appSecret(),
                request.verifyToken(), autoLead
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PatchMapping("/channels/{channelId}")
    public MessagingDtos.ChannelResponse updateChannel(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID channelId,
            @RequestBody UpdateChannelRequest request
    ) {
        return channelService.updateChannel(
                currentUser(auth), tenantId, channelId,
                request.displayName(), request.status(), request.autoCreateLead(),
                request.accessToken(), request.appSecret()
        );
    }

    @PostMapping("/channels/{channelId}/simulate-inbound")
    public ResponseEntity<MessagingDtos.MessageResponse> simulateInbound(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID channelId,
            @Valid @RequestBody SimulateInboundRequest request
    ) {
        MessagingDtos.MessageResponse msg = messagingService.simulateMockInbound(
                currentUser(auth), tenantId, channelId,
                request.fromPhone(), request.senderName(), request.textBody()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(msg);
    }

    @GetMapping("/conversations")
    public PageResponse<MessagingDtos.ConversationResponse> listConversations(
            Authentication auth,
            @PathVariable UUID tenantId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return messagingService.listConversations(currentUser(auth), tenantId, status, page, size);
    }

    @GetMapping("/conversations/{conversationId}")
    public MessagingDtos.ConversationResponse getConversation(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID conversationId
    ) {
        return messagingService.getConversation(currentUser(auth), tenantId, conversationId);
    }

    @PatchMapping("/conversations/{conversationId}/status")
    public MessagingDtos.ConversationResponse updateConversationStatus(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID conversationId,
            @Valid @RequestBody ConversationStatusRequest request
    ) {
        return messagingService.updateConversationStatus(currentUser(auth), tenantId, conversationId, request.status());
    }

    @GetMapping("/conversations/{conversationId}/messages")
    public PageResponse<MessagingDtos.MessageResponse> listMessages(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID conversationId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        return messagingService.listMessages(currentUser(auth), tenantId, conversationId, page, size);
    }

    @PostMapping("/conversations/{conversationId}/messages")
    public ResponseEntity<MessagingDtos.MessageResponse> sendMessage(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID conversationId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody SendMessageRequest request
    ) {
        MessagingDtos.MessageResponse sent = messagingService.sendMessage(
                currentUser(auth), tenantId, conversationId,
                request.messageType(), request.category(), request.bodyText(),
                request.templateName(), request.templateLanguage(), idempotencyKey
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(sent);
    }

    @GetMapping("/templates")
    public List<MessagingDtos.TemplateResponse> listTemplates(Authentication auth, @PathVariable UUID tenantId) {
        return messagingService.listTemplates(currentUser(auth), tenantId);
    }

    @PostMapping("/templates")
    public ResponseEntity<MessagingDtos.TemplateResponse> createTemplate(
            Authentication auth,
            @PathVariable UUID tenantId,
            @Valid @RequestBody CreateTemplateRequest request
    ) {
        MessagingDtos.TemplateResponse created = messagingService.createTemplate(
                currentUser(auth), tenantId, request.channelConnectionId(),
                request.templateName(), request.language(), request.category(),
                request.bodyTemplate(), request.approvalStatus(),
                request.estimatedUnitCostMinor() == null ? 0L : request.estimatedUnitCostMinor(),
                request.currency()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/consents")
    public PageResponse<MessagingDtos.ConsentResponse> listConsents(
            Authentication auth,
            @PathVariable UUID tenantId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return consentService.listConsents(currentUser(auth), tenantId, page, size);
    }

    @PostMapping("/consents")
    public ResponseEntity<MessagingDtos.ConsentResponse> recordConsent(
            Authentication auth,
            @PathVariable UUID tenantId,
            @Valid @RequestBody RecordConsentRequest request
    ) {
        MessagingDtos.ConsentResponse created = consentService.recordConsent(
                currentUser(auth), tenantId, request.customerId(),
                request.channel(), request.category(), request.status(),
                request.source(), request.evidenceNote()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/customers/{customerId}/consents/history")
    public List<MessagingDtos.ConsentResponse> customerConsentHistory(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID customerId
    ) {
        return consentService.listCustomerHistory(currentUser(auth), tenantId, customerId);
    }

    @GetMapping("/summary")
    public MessagingDtos.MessagingSummaryResponse summary(Authentication auth, @PathVariable UUID tenantId) {
        return messagingService.summarize(currentUser(auth), tenantId);
    }

    private AuthenticatedUser currentUser(Authentication auth) {
        return (AuthenticatedUser) auth.getPrincipal();
    }

    public record CreateChannelRequest(
            @NotBlank @Size(min = 3, max = 80) String channelKey,
            @NotBlank String provider,
            @NotBlank @Size(min = 2, max = 160) String displayName,
            @Size(max = 80) String wabaId,
            @NotBlank @Size(min = 2, max = 80) String phoneNumberId,
            @Size(max = 32) String displayPhone,
            @Size(max = 16) String apiVersion,
            String accessToken,
            String appSecret,
            String verifyToken,
            Boolean autoCreateLead
    ) {}

    public record UpdateChannelRequest(
            String displayName,
            String status,
            Boolean autoCreateLead,
            String accessToken,
            String appSecret
    ) {}

    public record SimulateInboundRequest(
            @NotBlank String fromPhone,
            @Size(max = 160) String senderName,
            @NotBlank @Size(max = 4000) String textBody
    ) {}

    public record ConversationStatusRequest(@NotBlank String status) {}

    public record SendMessageRequest(
            String messageType,
            String category,
            @Size(max = 4000) String bodyText,
            String templateName,
            String templateLanguage
    ) {}

    public record CreateTemplateRequest(
            @NotNull UUID channelConnectionId,
            @NotBlank @Size(min = 2, max = 160) String templateName,
            String language,
            @NotBlank String category,
            @NotBlank @Size(max = 4000) String bodyTemplate,
            String approvalStatus,
            Long estimatedUnitCostMinor,
            String currency
    ) {}

    public record RecordConsentRequest(
            @NotNull UUID customerId,
            @NotBlank String channel,
            @NotBlank String category,
            @NotBlank String status,
            @NotBlank @Size(min = 2, max = 80) String source,
            @Size(max = 300) String evidenceNote
    ) {}
}
