package com.matchme.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Maps relational fields of {@code users}.
 * The {@code reference_face_embedding} pgvector column is accessed via JDBC in Phase 3.
 */
@Entity
@Table(name = "users")
public class UserEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "email", nullable = false, unique = true, length = 320)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(name = "display_name", nullable = false, length = 120)
    private String displayName;

    @Column(name = "storage_used_bytes", nullable = false)
    private long storageUsedBytes;

    @Column(name = "selfie_storage_key", length = 255)
    private String selfieStorageKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected UserEntity() {}

    public UserEntity(UUID id, String email, String passwordHash, String displayName, Instant createdAt) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.storageUsedBytes = 0L;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getDisplayName() {
        return displayName;
    }

    public long getStorageUsedBytes() {
        return storageUsedBytes;
    }

    public String getSelfieStorageKey() {
        return selfieStorageKey;
    }

    public void setSelfieStorageKey(String selfieStorageKey) {
        this.selfieStorageKey = selfieStorageKey;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
