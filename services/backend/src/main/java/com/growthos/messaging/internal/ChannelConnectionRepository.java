package com.growthos.messaging.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface ChannelConnectionRepository extends JpaRepository<ChannelConnectionEntity, UUID> {
    List<ChannelConnectionEntity> findByTenantIdOrderByCreatedAtAsc(UUID tenantId);
    Optional<ChannelConnectionEntity> findByTenantIdAndId(UUID tenantId, UUID id);
    Optional<ChannelConnectionEntity> findByChannelKey(String channelKey);
    boolean existsByChannelKey(String channelKey);
    boolean existsByProviderAndPhoneNumberId(String provider, String phoneNumberId);
    long countByTenantIdAndStatus(UUID tenantId, String status);
}
