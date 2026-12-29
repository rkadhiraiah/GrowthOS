package com.growthos.ads.internal;

import com.growthos.identity.api.AuthenticatedUser;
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
public class AdAccountService {

    private static final Set<String> ALLOWED_PROVIDERS = Set.of(MockMetaAdsAdapter.CODE, MetaCloudAdsAdapter.CODE);

    private final AdConnectionRepository connectionRepository;
    private final AdAccountRepository accountRepository;
    private final SecretCipher secretCipher;
    private final TenantAuthorizationService tenantAuth;
    private final AdAuditService auditService;

    AdAccountService(
            AdConnectionRepository connectionRepository,
            AdAccountRepository accountRepository,
            SecretCipher secretCipher,
            TenantAuthorizationService tenantAuth,
            AdAuditService auditService
    ) {
        this.connectionRepository = connectionRepository;
        this.accountRepository = accountRepository;
        this.secretCipher = secretCipher;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
    }

    @Transactional
    public AdsDtos.ConnectionResponse createConnection(
            AuthenticatedUser actor, UUID tenantId, String connectionKey, String provider,
            String displayName, String businessId, String apiVersion,
            String accessToken, String appSecret
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        String normalizedProvider = provider == null ? "" : provider.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_PROVIDERS.contains(normalizedProvider)) {
            throw new IllegalArgumentException("Unsupported Meta ads provider: " + provider);
        }
        String key = connectionKey.trim();
        if (connectionRepository.existsByTenantIdAndConnectionKey(tenantId, key)) {
            throw new ConflictException("Ad connection key already exists in this business.");
        }

        Instant now = Instant.now();
        AdConnectionEntity saved = connectionRepository.save(new AdConnectionEntity(
                UUID.randomUUID(), tenantId, key, normalizedProvider, displayName.trim(),
                blankToNull(businessId),
                (apiVersion == null || apiVersion.isBlank()) ? "v22.0" : apiVersion.trim(),
                accessToken == null || accessToken.isBlank() ? null : secretCipher.encrypt(accessToken),
                appSecret == null || appSecret.isBlank() ? null : secretCipher.encrypt(appSecret),
                actor.userId(), now
        ));
        auditService.record(tenantId, actor.userId().toString(), "AD_CONNECTION_CREATED",
                "AD_CONNECTION", saved.getId().toString(),
                Map.of("connectionKey", key, "provider", normalizedProvider));
        return toConnectionResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<AdsDtos.ConnectionResponse> listConnections(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return connectionRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(this::toConnectionResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<AdsDtos.AdAccountResponse> listAccounts(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return accountRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(this::toAccountResponse).toList();
    }

    AdAccountEntity requireAccount(UUID tenantId, UUID accountId) {
        return accountRepository.findByTenantIdAndId(tenantId, accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Ad account not found in this business."));
    }

    private AdsDtos.ConnectionResponse toConnectionResponse(AdConnectionEntity c) {
        return new AdsDtos.ConnectionResponse(
                c.getId(), c.getConnectionKey(), c.getProvider(), c.getDisplayName(),
                c.getBusinessId(), c.getApiVersion(),
                c.getEncryptedAccessToken() != null && !c.getEncryptedAccessToken().isBlank(),
                c.getEncryptedAppSecret() != null && !c.getEncryptedAppSecret().isBlank(),
                MockMetaAdsAdapter.CODE.equals(c.getProvider()),
                c.getStatus(), c.getCreatedAt()
        );
    }

    private AdsDtos.AdAccountResponse toAccountResponse(AdAccountEntity a) {
        return new AdsDtos.AdAccountResponse(
                a.getId(), a.getConnectionId(), a.getProviderAccountId(), a.getAccountName(),
                a.getCurrency().trim(), a.getTimezone(), a.getStatus(),
                a.getDailySpendCapMinor(), a.getLastSyncedAt(), a.getCreatedAt()
        );
    }

    private String blankToNull(String v) {
        return (v == null || v.isBlank()) ? null : v.trim();
    }
}
