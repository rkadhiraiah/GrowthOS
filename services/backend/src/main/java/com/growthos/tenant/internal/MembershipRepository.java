package com.growthos.tenant.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface MembershipRepository extends JpaRepository<MembershipEntity, UUID> {

    Optional<MembershipEntity> findByTenantIdAndUserIdAndStatus(UUID tenantId, UUID userId, String status);

    Optional<MembershipEntity> findByTenantIdAndUserId(UUID tenantId, UUID userId);

    Optional<MembershipEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    List<MembershipEntity> findByUserIdAndStatus(UUID userId, String status);

    List<MembershipEntity> findByTenantIdOrderByCreatedAtAsc(UUID tenantId);

    long countByTenantIdAndRoleCodeAndStatus(UUID tenantId, RoleCode roleCode, String status);
}
