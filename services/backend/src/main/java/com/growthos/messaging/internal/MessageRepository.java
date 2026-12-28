package com.growthos.messaging.internal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

interface MessageRepository extends JpaRepository<MessageEntity, UUID> {
    Optional<MessageEntity> findByTenantIdAndId(UUID tenantId, UUID id);
    Optional<MessageEntity> findByTenantIdAndProviderMessageId(UUID tenantId, String providerMessageId);
    Optional<MessageEntity> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);
    Page<MessageEntity> findByTenantIdAndConversationIdOrderByCreatedAtAsc(UUID tenantId, UUID conversationId, Pageable pageable);
    long countByTenantIdAndDirection(UUID tenantId, String direction);
    long countByTenantIdAndStatus(UUID tenantId, String status);
}
