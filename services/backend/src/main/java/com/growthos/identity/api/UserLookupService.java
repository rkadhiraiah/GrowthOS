package com.growthos.identity.api;

import java.util.Optional;
import java.util.UUID;

public interface UserLookupService {

    Optional<UserSummary> findById(UUID userId);

    Optional<UserSummary> findByEmail(String email);

    record UserSummary(UUID id, String email, String fullName, String status) {
    }
}
