package com.matchme.auth;

import com.matchme.auth.AuthDtos.AuthResponse;
import com.matchme.auth.AuthDtos.LoginRequest;
import com.matchme.auth.AuthDtos.RegisterRequest;
import com.matchme.auth.AuthDtos.UserProfileResponse;
import com.matchme.common.config.AppProperties;
import com.matchme.indexing.AiServiceClient;
import com.matchme.indexing.AiServiceException;
import com.matchme.indexing.PgVectorSupport;
import com.matchme.photo.ImageValidationService;
import com.matchme.storage.StorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final StorageService storageService;
    private final ImageValidationService imageValidationService;
    private final AiServiceClient aiServiceClient;
    private final JdbcTemplate jdbcTemplate;
    private final long quotaBytes;
    private final int faceDimension;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            StorageService storageService,
            ImageValidationService imageValidationService,
            AiServiceClient aiServiceClient,
            JdbcTemplate jdbcTemplate,
            AppProperties properties
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.storageService = storageService;
        this.imageValidationService = imageValidationService;
        this.aiServiceClient = aiServiceClient;
        this.jdbcTemplate = jdbcTemplate;
        this.quotaBytes = properties.storage().userQuotaBytes();
        this.faceDimension = properties.ai().faceDimension();
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists");
        }

        UserEntity user = new UserEntity(
                UUID.randomUUID(),
                normalizedEmail,
                passwordEncoder.encode(request.password()),
                request.displayName().trim(),
                Instant.now()
        );
        userRepository.save(user);

        String token = jwtService.generateToken(user.getId(), user.getEmail());
        return new AuthResponse(token, toProfile(user, false));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        UserEntity user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        String token = jwtService.generateToken(user.getId(), user.getEmail());
        return new AuthResponse(token, toProfile(user, hasSelfieEmbedding(user.getId())));
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(UUID userId) {
        UserEntity user = requireUser(userId);
        return toProfile(user, hasSelfieEmbedding(userId));
    }

    /**
     * Stores the user's onboarding reference selfie and attempts to extract its primary face embedding.
     * If the AI service detects zero faces, rejects with 422.
     * If the AI service is temporarily unreachable, saves the selfie and reports {@code hasSelfieEmbedding=false}.
     */
    @Transactional
    public UserProfileResponse uploadSelfie(UUID userId, MultipartFile file) {
        UserEntity user = requireUser(userId);
        ImageValidationService.ValidatedImage validated = imageValidationService.validate(file);

        String vectorLiteral = null;
        boolean embeddingReady = false;
        try {
            List<AiServiceClient.DetectedFace> faces =
                    aiServiceClient.detectFaces(validated.bytes(), validated.displayFilename());
            if (faces.isEmpty()) {
                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "No face detected in the selfie. Please upload a clear, well-lit photo."
                );
            }
            // Faces are sorted largest/highest-confidence first by the AI service.
            vectorLiteral = PgVectorSupport.toLiteral(faces.getFirst().embedding(), faceDimension);
            embeddingReady = true;
        } catch (AiServiceException ex) {
            log.warn("AI service unavailable during selfie upload for user {}: {}", userId, ex.getMessage());
        }

        String newKey = "selfies/" + userId + "/" + UUID.randomUUID() + "." + validated.extension();
        String previousKey = user.getSelfieStorageKey();

        storageService.saveBytes(newKey, validated.bytes());
        user.setSelfieStorageKey(newKey);
        userRepository.save(user);

        if (vectorLiteral != null) {
            jdbcTemplate.update(
                    "UPDATE users SET reference_face_embedding = CAST(? AS vector) WHERE id = ?",
                    vectorLiteral,
                    userId
            );
        } else {
            // Clear stale embedding so searches never silently match a previous selfie.
            jdbcTemplate.update(
                    "UPDATE users SET reference_face_embedding = NULL WHERE id = ?",
                    userId
            );
        }

        if (previousKey != null && !previousKey.equals(newKey)) {
            storageService.delete(previousKey);
        }
        return toProfile(user, embeddingReady);
    }

    @Transactional(readOnly = true)
    public LoadedSelfie loadSelfie(UUID userId) {
        UserEntity user = requireUser(userId);
        String key = user.getSelfieStorageKey();
        if (key == null || key.isBlank() || !storageService.exists(key)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Reference selfie not uploaded yet");
        }
        MediaType mediaType = mediaTypeFromKey(key);
        return new LoadedSelfie(storageService.loadAsResource(key), mediaType);
    }

    private boolean hasSelfieEmbedding(UUID userId) {
        Boolean present = jdbcTemplate.queryForObject(
                "SELECT reference_face_embedding IS NOT NULL FROM users WHERE id = ?",
                Boolean.class,
                userId
        );
        return Boolean.TRUE.equals(present);
    }

    private UserEntity requireUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private UserProfileResponse toProfile(UserEntity user, boolean hasSelfieEmbedding) {
        return new UserProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getStorageUsedBytes(),
                quotaBytes,
                user.getSelfieStorageKey() != null && !user.getSelfieStorageKey().isBlank(),
                hasSelfieEmbedding,
                user.getCreatedAt()
        );
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private MediaType mediaTypeFromKey(String key) {
        String lower = key.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) {
            return MediaType.IMAGE_PNG;
        }
        if (lower.endsWith(".webp")) {
            return MediaType.parseMediaType("image/webp");
        }
        return MediaType.IMAGE_JPEG;
    }

    public record LoadedSelfie(Resource resource, MediaType mediaType) {}
}
