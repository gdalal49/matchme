package com.matchme.auth;

import com.matchme.common.config.AppProperties;
import com.matchme.indexing.AiServiceClient;
import com.matchme.photo.ImageValidationService;
import com.matchme.storage.StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private StorageService storageService;
    @Mock
    private AiServiceClient aiServiceClient;
    @Mock
    private JdbcTemplate jdbcTemplate;

    private AuthService authService;
    private BCryptPasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        AppProperties props = new AppProperties(
                new AppProperties.Jwt("test-secret-key-that-is-at-least-32-bytes-long", 60),
                new AppProperties.Storage("./target/test-storage", 5_368_709_120L, 480),
                new AppProperties.Cors(List.of("http://localhost:5173")),
                new AppProperties.Ai("http://localhost:8000", 512, 512, 0.2, 0.45, 0.5, 5000, 30000)
        );
        authService = new AuthService(
                userRepository,
                passwordEncoder,
                new JwtService(props),
                storageService,
                new ImageValidationService(),
                aiServiceClient,
                jdbcTemplate,
                props
        );
    }

    @Test
    void registerNormalizesEmailAndIssuesJwt() {
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(false);

        AuthDtos.AuthResponse response = authService.register(
                new AuthDtos.RegisterRequest("  Alice@Example.COM ", "password123", "Alice")
        );

        assertThat(response.token()).isNotBlank();
        assertThat(response.user().email()).isEqualTo("alice@example.com");
        assertThat(response.user().storageQuotaBytes()).isEqualTo(5_368_709_120L);
        assertThat(response.user().hasSelfieEmbedding()).isFalse();
        verify(userRepository).save(any(UserEntity.class));
    }

    @Test
    void registerRejectsDuplicateEmailWith409() {
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(
                new AuthDtos.RegisterRequest("alice@example.com", "password123", "Alice")
        ))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void loginRejectsWrongPasswordWith401() {
        UserEntity existing = new UserEntity(
                UUID.randomUUID(),
                "alice@example.com",
                passwordEncoder.encode("correct-password"),
                "Alice",
                Instant.now()
        );
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> authService.login(
                new AuthDtos.LoginRequest("alice@example.com", "wrong-password")
        ))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void uploadSelfieRejectsUnsupportedMimeType() {
        UUID userId = UUID.randomUUID();
        UserEntity existing = new UserEntity(userId, "alice@example.com", "hash", "Alice", Instant.now());
        when(userRepository.findById(userId)).thenReturn(Optional.of(existing));

        MockMultipartFile badFile = new MockMultipartFile(
                "file", "clip.mp4", "video/mp4", new byte[]{1, 2, 3}
        );

        assertThatThrownBy(() -> authService.uploadSelfie(userId, badFile))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
    }
}
