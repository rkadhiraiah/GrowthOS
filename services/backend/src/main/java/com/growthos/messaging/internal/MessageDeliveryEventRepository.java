package com.growthos.messaging.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

interface MessageDeliveryEventRepository extends JpaRepository<MessageDeliveryEventEntity, UUID> {}
