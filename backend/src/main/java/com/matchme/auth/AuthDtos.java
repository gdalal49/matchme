package com.matchme.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {}

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 320) String email,
            @NotBlank @Size(min = 8, max = 128) String password,
            @NotBlank @Size(max = 120) String displayName
    ) {}

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password
    ) {}

    public record UserProfileResponse(
            UUID id,
            String email,
            String displayName,
            long storageUsedBytes,
            long storageQuotaBytes,
            boolean hasSelfie,
            boolean hasSelfieEmbedding,
            Instant createdAt
    ) {}

    public record AuthResponse(
            String token,
            UserProfileResponse user
    ) {}
}
