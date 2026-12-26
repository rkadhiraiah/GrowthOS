package com.growthos.identity.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
class UserEntity {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "full_name", nullable = false, length = 160)
    private String fullName;

    @Column(name = "external_subject")
    private String externalSubject;

    @Column(name = "password_hash")
    private String passwordHash;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "failed_login_attempts", nullable = false)
    private int failedLoginAttempts;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserEntity() {
    }

    UserEntity(UUID id, String email, String fullName, String passwordHash, Instant now) {
        this.id = id;
        this.email = email;
        this.fullName = fullName;
        this.passwordHash = passwordHash;
        this.status = "ACTIVE";
        this.failedLoginAttempts = 0;
        this.createdAt = now;
        this.updatedAt = now;
    }

    UUID getId() {
        return id;
    }

    String getEmail() {
        return email;
    }

    String getFullName() {
        return fullName;
    }

    String getPasswordHash() {
        return passwordHash;
    }

    String getStatus() {
        return status;
    }

    void recordSuccessfulLogin(Instant now) {
        this.failedLoginAttempts = 0;
        this.lastLoginAt = now;
        this.updatedAt = now;
    }

    void recordFailedLogin(Instant now) {
        this.failedLoginAttempts += 1;
        this.updatedAt = now;
    }
}
