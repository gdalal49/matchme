package com.matchme.trip;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public final class TripDtos {

    private TripDtos() {}

    public record CreateTripRequest(
            @NotBlank @Size(max = 160) String name,
            @Size(max = 1000) String description
    ) {}

    public record UpdateTripRequest(
            @Size(max = 160) String name,
            @Size(max = 1000) String description
    ) {}

    public record ShareToggleRequest(
            boolean enabled
    ) {}

    public record TripResponse(
            UUID id,
            String name,
            String description,
            boolean shared,
            String shareToken,
            long photoCount,
            Map<String, Long> indexStatusCounts,
            Instant createdAt
    ) {}

    public record ShareStatusResponse(
            UUID tripId,
            boolean shared,
            String shareToken
    ) {}

    /**
     * Public view exposed via {@code /api/shared/{token}} — intentionally omits owner email/id.
     */
    public record SharedTripResponse(
            String name,
            String description,
            long photoCount,
            Instant createdAt
    ) {}
}
