package com.matchme.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Strongly typed binding for all {@code app.*} settings in {@code application.yml}.
 * Keeps environment-driven values (secrets, quota, storage root, AI URL) out of code.
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        Jwt jwt,
        Storage storage,
        Cors cors,
        Ai ai
) {
    public record Jwt(
            String secret,
            long expirationMinutes
    ) {}

    public record Storage(
            String localRoot,
            long userQuotaBytes,
            int thumbnailMaxPx
    ) {}

    public record Cors(
            List<String> allowedOrigins
    ) {}

    public record Ai(
            String baseUrl,
            int clipDimension,
            int faceDimension,
            double minTextScore,
            double minFaceScore,
            double clusterThreshold,
            int connectTimeoutMs,
            int readTimeoutMs
    ) {}
}
