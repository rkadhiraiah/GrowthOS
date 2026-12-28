package com.growthos.messaging.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

interface WebhookEventRepository extends JpaRepository<WebhookEventEntity, UUID> {
    boolean existsByChannelConnectionIdAndIdempotencyKey(UUID channelConnectionId, String idempotencyKey);
}
