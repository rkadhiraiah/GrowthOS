package com.growthos.identity.api;

import java.io.Serializable;
import java.util.UUID;

/**
 * Authenticated user principal stored in the server-side HTTP session.
 * Contains no password hash or secret material.
 */
public record AuthenticatedUser(UUID userId, String email, String fullName) implements Serializable {
}
