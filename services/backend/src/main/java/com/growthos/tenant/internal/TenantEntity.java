package com.growthos.tenant.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tenants")
class TenantEntity {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 80)
    private String slug;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "default_timezone", nullable = false, length = 64)
    private String defaultTimezone;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "default_currency", nullable = false, length = 3)
    private String defaultCurrency;

    @Column(name = "onboarding_completed", nullable = false)
    private boolean onboardingCompleted;

    @Column(name = "business_category", length = 80)
    private String businessCategory;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected TenantEntity() {
    }

    TenantEntity(
            UUID id,
            String slug,
            String name,
            String defaultTimezone,
            String defaultCurrency,
            String businessCategory,
            Instant now
    ) {
        this.id = id;
        this.slug = slug;
        this.name = name;
        this.status = "ACTIVE";
        this.defaultTimezone = defaultTimezone;
        this.defaultCurrency = defaultCurrency;
        this.businessCategory = businessCategory;
        this.onboardingCompleted = false;
        this.createdAt = now;
        this.updatedAt = now;
    }

    UUID getId() { return id; }
    String getSlug() { return slug; }
    String getName() { return name; }
    String getStatus() { return status; }
    String getDefaultTimezone() { return defaultTimezone; }
    String getDefaultCurrency() { return defaultCurrency; }
    boolean isOnboardingCompleted() { return onboardingCompleted; }
    String getBusinessCategory() { return businessCategory; }
    Instant getCreatedAt() { return createdAt; }

    void updateOnboarding(String name, String defaultTimezone, String defaultCurrency, String businessCategory, boolean completed, Instant now) {
        if (name != null && !name.isBlank()) {
            this.name = name.trim();
        }
        if (defaultTimezone != null && !defaultTimezone.isBlank()) {
            this.defaultTimezone = defaultTimezone.trim();
        }
        if (defaultCurrency != null && !defaultCurrency.isBlank()) {
            this.defaultCurrency = defaultCurrency.trim().toUpperCase();
        }
        if (businessCategory != null) {
            this.businessCategory = businessCategory.trim().isEmpty() ? null : businessCategory.trim();
        }
        this.onboardingCompleted = completed;
        this.updatedAt = now;
    }
}
