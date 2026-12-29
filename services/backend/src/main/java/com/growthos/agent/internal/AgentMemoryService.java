package com.growthos.agent.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class AgentMemoryService {

    private final AgentMemoryRepository memoryRepository;
    private final TenantAuthorizationService tenantAuth;

    AgentMemoryService(AgentMemoryRepository memoryRepository, TenantAuthorizationService tenantAuth) {
        this.memoryRepository = memoryRepository;
        this.tenantAuth = tenantAuth;
    }

    @Transactional
    void put(UUID tenantId, String agentKey, String scopeKey, String memoryKey, Map<String, Object> content, Instant expiresAt) {
        Instant now = Instant.now();
        Map<String, Object> sanitized = AgentJsonUtil.redactMap(content);
        AgentMemoryEntity entity = memoryRepository
                .findByTenantIdAndAgentKeyAndScopeKeyAndMemoryKey(tenantId, agentKey, scopeKey, memoryKey)
                .orElse(null);
        if (entity == null) {
            entity = new AgentMemoryEntity(UUID.randomUUID(), tenantId, agentKey, scopeKey, memoryKey, sanitized, expiresAt, now);
        } else {
            entity.update(sanitized, expiresAt, now);
        }
        memoryRepository.save(entity);
    }

    @Transactional(readOnly = true)
    public List<AgentDtos.MemoryEntryResponse> list(AuthenticatedUser actor, UUID tenantId, String agentKey, String scopeKey) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        Instant now = Instant.now();
        return memoryRepository.findByTenantIdAndAgentKeyAndScopeKeyOrderByUpdatedAtDesc(tenantId, agentKey, scopeKey).stream()
                .filter(m -> m.getExpiresAt() == null || m.getExpiresAt().isAfter(now))
                .map(m -> new AgentDtos.MemoryEntryResponse(
                        m.getId(), m.getAgentKey(), m.getScopeKey(), m.getMemoryKey(),
                        m.getContentJson(), m.getExpiresAt(), m.getUpdatedAt()
                ))
                .toList();
    }
}
