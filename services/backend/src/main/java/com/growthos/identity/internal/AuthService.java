package com.growthos.identity.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.web.ConflictException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, AuditService auditService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    @Transactional
    AuthenticatedUser register(String email, String password, String fullName) {
        String normalizedEmail = normalizeEmail(email);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("An account with this email already exists.");
        }
        String hash = passwordEncoder.encode(password);
        UserEntity user = new UserEntity(UUID.randomUUID(), normalizedEmail, fullName.trim(), hash, Instant.now());
        userRepository.save(user);

        auditService.record(
                null,
                "USER",
                user.getId().toString(),
                "USER_REGISTERED",
                "USER",
                user.getId().toString(),
                Map.of("emailDomain", emailDomain(normalizedEmail))
        );
        return new AuthenticatedUser(user.getId(), user.getEmail(), user.getFullName());
    }

    @Transactional(noRollbackFor = BadCredentialsException.class)
    AuthenticatedUser authenticate(String email, String password) {
        String normalizedEmail = normalizeEmail(email);
        UserEntity user = userRepository.findByEmailIgnoreCase(normalizedEmail).orElse(null);

        if (user == null || user.getPasswordHash() == null || !"ACTIVE".equals(user.getStatus())
                || !passwordEncoder.matches(password, user.getPasswordHash())) {
            if (user != null) {
                user.recordFailedLogin(Instant.now());
                userRepository.save(user);
            }
            auditService.recordSecurityEvent(
                    null,
                    "USER",
                    user == null ? "unknown" : user.getId().toString(),
                    "USER_LOGIN_FAILED",
                    "USER",
                    user == null ? null : user.getId().toString(),
                    Map.of("emailDomain", emailDomain(normalizedEmail))
            );
            throw new BadCredentialsException("Invalid email or password.");
        }

        user.recordSuccessfulLogin(Instant.now());
        userRepository.save(user);

        auditService.record(
                null,
                "USER",
                user.getId().toString(),
                "USER_LOGIN_SUCCEEDED",
                "USER",
                user.getId().toString(),
                Map.of()
        );
        return new AuthenticatedUser(user.getId(), user.getEmail(), user.getFullName());
    }

    void recordLogout(AuthenticatedUser user) {
        auditService.record(
                null,
                "USER",
                user.userId().toString(),
                "USER_LOGOUT",
                "USER",
                user.userId().toString(),
                Map.of()
        );
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String emailDomain(String email) {
        int idx = email.indexOf('@');
        return idx >= 0 && idx < email.length() - 1 ? email.substring(idx + 1) : "unknown";
    }
}
