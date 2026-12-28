package com.growthos.messaging.internal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

interface ConversationRepository extends JpaRepository<ConversationEntity, UUID> {
    Optional<ConversationEntity> findByTenantIdAndId(UUID tenantId, UUID id);
    Optional<ConversationEntity> findByTenantIdAndChannelConnectionIdAndCustomerId(UUID tenantId, UUID channelConnectionId, UUID customerId);
    Page<ConversationEntity> findByTenantIdOrderByLastMessageAtDesc(UUID tenantId, Pageable pageable);
    Page<ConversationEntity> findByTenantIdAndStatusOrderByLastMessageAtDesc(UUID tenantId, String status, Pageable pageable);
    long countByTenantId(UUID tenantId);
    long countByTenantIdAndStatus(UUID tenantId, String status);
}
