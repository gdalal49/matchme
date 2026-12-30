package com.matchme.auth;

import com.matchme.common.config.AppProperties;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private JwtService createService(String secret, long expirationMinutes) {
        AppProperties props = new AppProperties(
                new AppProperties.Jwt(secret, expirationMinutes),
                new AppProperties.Storage("./target/test-storage", 1024L, 480),
                new AppProperties.Cors(List.of("http://localhost:5173")),
                new AppProperties.Ai("http://localhost:8000", 512, 512, 0.2, 0.45, 0.5, 5000, 30000)
        );
        return new JwtService(props);
    }

    @Test
    void generatesAndParsesValidToken() {
        JwtService jwtService = createService("test-secret-key-that-is-at-least-32-bytes-long", 60);
        UUID userId = UUID.randomUUID();

        String token = jwtService.generateToken(userId, "alice@example.com");
        Optional<AuthenticatedUser> parsed = jwtService.parseToken(token);

        assertThat(parsed).isPresent();
        assertThat(parsed.get().id()).isEqualTo(userId);
        assertThat(parsed.get().email()).isEqualTo("alice@example.com");
    }

    @Test
    void rejectsTamperedToken() {
        JwtService jwtService = createService("test-secret-key-that-is-at-least-32-bytes-long", 60);
        String token = jwtService.generateToken(UUID.randomUUID(), "alice@example.com");

        assertThat(jwtService.parseToken(token + "tampered")).isEmpty();
    }

    @Test
    void rejectsShortSecret() {
        assertThatThrownBy(() -> createService("too-short", 60))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("32 bytes");
    }
}
