package com.growthos.analytics.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface DashboardTemplateRepository extends JpaRepository<DashboardTemplateEntity, UUID> {
    List<DashboardTemplateEntity> findAllByOrderByNameAsc();
    Optional<DashboardTemplateEntity> findByTemplateKey(String templateKey);
}
