package com.growthos.crm.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

interface CustomerRepository extends JpaRepository<CustomerEntity, UUID>, JpaSpecificationExecutor<CustomerEntity> {

    Optional<CustomerEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    @Query("SELECT c FROM CustomerEntity c WHERE c.tenantId = :tenantId AND c.phone = :phone AND c.archivedAt IS NULL")
    Optional<CustomerEntity> findActiveByTenantIdAndPhone(@Param("tenantId") UUID tenantId, @Param("phone") String phone);

    @Query("SELECT COUNT(c) FROM CustomerEntity c WHERE c.tenantId = :tenantId")
    long countAllByTenant(@Param("tenantId") UUID tenantId);

    @Query("SELECT COUNT(c) FROM CustomerEntity c WHERE c.tenantId = :tenantId AND c.archivedAt IS NULL")
    long countActiveByTenant(@Param("tenantId") UUID tenantId);

    @Query("SELECT CASE WHEN COUNT(c) > 0 THEN true ELSE false END FROM CustomerEntity c " +
            "WHERE c.tenantId = :tenantId AND LOWER(c.email) = LOWER(:email) AND c.archivedAt IS NULL AND (:excludeId IS NULL OR c.id <> :excludeId)")
    boolean existsActiveEmail(@Param("tenantId") UUID tenantId, @Param("email") String email, @Param("excludeId") UUID excludeId);

    @Query("SELECT CASE WHEN COUNT(c) > 0 THEN true ELSE false END FROM CustomerEntity c " +
            "WHERE c.tenantId = :tenantId AND c.phone = :phone AND c.archivedAt IS NULL AND (:excludeId IS NULL OR c.id <> :excludeId)")
    boolean existsActivePhone(@Param("tenantId") UUID tenantId, @Param("phone") String phone, @Param("excludeId") UUID excludeId);
}
