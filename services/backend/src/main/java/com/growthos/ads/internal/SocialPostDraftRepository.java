package com.growthos.ads.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface SocialPostDraftRepository extends JpaRepository<SocialPostDraftEntity, UUID> {
    List<SocialPostDraftEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
}
