package com.growthos.messaging.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.crypto.SecretCipher;
import com.growthos.shared.web.ConflictException;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ChannelConnectionService {

    private static final Set<String> VALID_PROVIDERS = Set.of(MockWhatsAppAdapter.CODE, MetaWhatsAppAdapter.CODE);
    private static final Set<String> VALID_STATUSES = Set.of("ACTIVE", "PAUSED", "DISCONNECTED");

    private final ChannelConnectionRepository channelRepository;
    private final SecretCipher secretCipher;
    private final TenantAuthorizationService tenantAuth;
    private final AuditService auditService;

    ChannelConnectionService(
            ChannelConnectionRepository channelRepository,
            SecretCipher secretCipher,
            TenantAuthorizationService tenantAuth,
            AuditService auditService
    ) {
        this.channelRepository = channelRepository;
        this.secretCipher = secretCipher;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<MessagingDtos.ChannelResponse> listChannels(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return channelRepository.findByTenantIdOrderByCreatedAtAsc(tenantId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public MessagingDtos.ChannelResponse createChannel(
            AuthenticatedUser actor,
            UUID tenantId,
            String channelKey,
            String providerRaw,
            String displayName,
            String wabaId,
            String phoneNumberId,
            String displayPhone,
            String apiVersion,
            String accessToken,
            String appSecret,
            String verifyToken,
            boolean autoCreateLead
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);

        String provider = providerRaw.trim().toUpperCase(Locale.ROOT);
        if (!VALID_PROVIDERS.contains(provider)) {
            throw new IllegalArgumentException("Unsupported provider: " + providerRaw);
        }
        String safeKey = normalizeKey(channelKey);
        if (channelRepository.existsByChannelKey(safeKey)) {
            throw new ConflictException("Channel key '" + safeKey + "' is already in use.");
        }
        if (channelRepository.existsByProviderAndPhoneNumberId(provider, phoneNumberId.trim())) {
            throw new ConflictException("Phone number ID is already connected for this provider.");
        }
        if (MetaWhatsAppAdapter.CODE.equals(provider) && (accessToken == null || accessToken.isBlank() || appSecret == null || appSecret.isBlank())) {
            throw new IllegalArgumentException("META_CLOUD channels require accessToken and appSecret.");
        }

        String safeVerifyToken = (verifyToken == null || verifyToken.isBlank())
                ? UUID.randomUUID().toString()
                : verifyToken.trim();
        String safeApiVersion = (apiVersion == null || apiVersion.isBlank()) ? "v22.0" : apiVersion.trim();

        ChannelConnectionEntity entity = new ChannelConnectionEntity(
                UUID.randomUUID(),
                tenantId,
                safeKey,
                provider,
                displayName.trim(),
                blankToNull(wabaId),
                phoneNumberId.trim(),
                blankToNull(displayPhone),
                safeApiVersion,
                secretCipher.encrypt(blankToNull(accessToken)),
                secretCipher.encrypt(blankToNull(appSecret)),
                SecretCipher.sha256Hex(safeVerifyToken),
                autoCreateLead,
                Instant.now()
        );
        channelRepository.save(entity);

        auditService.record(tenantId, "USER", actor.userId().toString(), "WHATSAPP_CHANNEL_CONNECTED",
                "CHANNEL_CONNECTION", entity.getId().toString(),
                Map.of("channelKey", safeKey, "provider", provider, "autoCreateLead", autoCreateLead));

        return toResponse(entity);
    }

    @Transactional
    public MessagingDtos.ChannelResponse updateChannel(
            AuthenticatedUser actor,
            UUID tenantId,
            UUID channelId,
            String displayName,
            String statusRaw,
            Boolean autoCreateLead,
            String accessToken,
            String appSecret
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        ChannelConnectionEntity entity = channelRepository.findByTenantIdAndId(tenantId, channelId)
                .orElseThrow(() -> new ResourceNotFoundException("Channel connection not found."));

        String safeStatus = null;
        if (statusRaw != null && !statusRaw.isBlank()) {
            safeStatus = statusRaw.trim().toUpperCase(Locale.ROOT);
            if (!VALID_STATUSES.contains(safeStatus)) {
                throw new IllegalArgumentException("Invalid channel status: " + statusRaw);
            }
        }

        entity.updateSettings(
                displayName,
                safeStatus,
                autoCreateLead,
                blankToNull(accessToken) == null ? null : secretCipher.encrypt(accessToken.trim()),
                blankToNull(appSecret) == null ? null : secretCipher.encrypt(appSecret.trim()),
                Instant.now()
        );
        channelRepository.save(entity);

        auditService.record(tenantId, "USER", actor.userId().toString(), "WHATSAPP_CHANNEL_UPDATED",
                "CHANNEL_CONNECTION", entity.getId().toString(),
                Map.of("status", entity.getStatus(), "autoCreateLead", entity.isAutoCreateLead()));

        return toResponse(entity);
    }

    ChannelConnectionEntity requireChannelByKey(String channelKey) {
        return channelRepository.findByChannelKey(channelKey)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown WhatsApp channel."));
    }

    ChannelConnectionEntity requireTenantChannel(UUID tenantId, UUID channelId) {
        return channelRepository.findByTenantIdAndId(tenantId, channelId)
                .orElseThrow(() -> new ResourceNotFoundException("Channel connection not found."));
    }

    String decryptSecret(String ciphertext) {
        return secretCipher.decrypt(ciphertext);
    }

    private String normalizeKey(String raw) {
        String key = raw.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9-]+", "-").replaceAll("^-+|-+$", "");
        if (key.length() < 3 || key.length() > 80) {
            throw new IllegalArgumentException("Channel key must be 3 to 80 alphanumeric/hyphen characters.");
        }
        return key;
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private MessagingDtos.ChannelResponse toResponse(ChannelConnectionEntity c) {
        return new MessagingDtos.ChannelResponse(
                c.getId(), c.getChannelKey(), c.getProvider(), c.getDisplayName(),
                c.getWabaId(), c.getPhoneNumberId(), c.getDisplayPhone(), c.getApiVersion(),
                c.getEncryptedAccessToken() != null, c.getEncryptedAppSecret() != null,
                c.isAutoCreateLead(), c.getStatus(), MockWhatsAppAdapter.CODE.equals(c.getProvider()),
                c.getCreatedAt()
        );
    }
}
