package com.matchme.auth;

import java.util.UUID;

/**
 * Lightweight authenticated principal stored in Spring's SecurityContext after JWT verification.
 */
public record AuthenticatedUser(
        UUID id,
        String email
) {}
