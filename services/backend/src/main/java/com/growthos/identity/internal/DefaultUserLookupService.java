package com.growthos.identity.internal;

import com.growthos.identity.api.UserLookupService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
class DefaultUserLookupService implements UserLookupService {

    private final UserRepository userRepository;

    DefaultUserLookupService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserSummary> findById(UUID userId) {
        return userRepository.findById(userId)
                .map(u -> new UserSummary(u.getId(), u.getEmail(), u.getFullName(), u.getStatus()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserSummary> findByEmail(String email) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }
        return userRepository.findByEmailIgnoreCase(email.trim())
                .map(u -> new UserSummary(u.getId(), u.getEmail(), u.getFullName(), u.getStatus()));
    }
}
