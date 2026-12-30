package com.matchme.photo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Maps relational fields of {@code photos}.
 * The {@code clip_embedding} pgvector column is queried/updated via JDBC in Phase 3.
 */
@Entity
@Table(name = "photos")
public class PhotoEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "trip_id", nullable = false, updatable = false)
    private UUID tripId;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "content_type", nullable = false, length = 64)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "storage_key", nullable = false, unique = true, length = 255)
    private String storageKey;

    @Column(name = "thumb_key", nullable = false, length = 255)
    private String thumbKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "index_status", nullable = false, length = 24)
    private IndexStatus indexStatus;

    @Column(name = "index_error")
    private String indexError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PhotoEntity() {}

    public PhotoEntity(
            UUID id,
            UUID tripId,
            String originalFilename,
            String contentType,
            long sizeBytes,
            String storageKey,
            String thumbKey,
            Instant createdAt
    ) {
        this.id = id;
        this.tripId = tripId;
        this.originalFilename = originalFilename;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.storageKey = storageKey;
        this.thumbKey = thumbKey;
        this.indexStatus = IndexStatus.PENDING;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTripId() {
        return tripId;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public String getContentType() {
        return contentType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getThumbKey() {
        return thumbKey;
    }

    public IndexStatus getIndexStatus() {
        return indexStatus;
    }

    public void setIndexStatus(IndexStatus indexStatus) {
        this.indexStatus = indexStatus;
    }

    public String getIndexError() {
        return indexError;
    }

    public void setIndexError(String indexError) {
        this.indexError = indexError;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
