package com.growthos.tenant.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

interface TenantRepository extends JpaRepository<TenantEntity, UUID> {
    boolean existsBySlug(String slug);
}
