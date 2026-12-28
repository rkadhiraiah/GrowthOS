package com.growthos.messaging.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface MessageTemplateRepository extends JpaRepository<MessageTemplateEntity, UUID> {
    List<MessageTemplateEntity> findByTenantIdAndChannelConnectionIdOrderByCreatedAtDesc(UUID tenantId, UUID channelConnectionId);
    List<MessageTemplateEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    Optional<MessageTemplateEntity> findByTenantIdAndChannelConnectionIdAndTemplateNameAndLanguage(
            UUID tenantId, UUID channelConnectionId, String templateName, String language
    );
}
