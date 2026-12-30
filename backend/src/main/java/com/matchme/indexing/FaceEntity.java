package com.matchme.indexing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * Maps relational fields of {@code faces}.
 * The {@code embedding} pgvector column is stored/queried via JDBC with explicit vector casts.
 */
@Entity
@Table(name = "faces")
public class FaceEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "photo_id", nullable = false, updatable = false)
    private UUID photoId;

    @Column(name = "trip_id", nullable = false, updatable = false)
    private UUID tripId;

    @Column(name = "bbox_x", nullable = false)
    private float bboxX;

    @Column(name = "bbox_y", nullable = false)
    private float bboxY;

    @Column(name = "bbox_w", nullable = false)
    private float bboxW;

    @Column(name = "bbox_h", nullable = false)
    private float bboxH;

    @Column(name = "thumb_key", length = 255)
    private String thumbKey;

    @Column(name = "cluster_id")
    private UUID clusterId;

    protected FaceEntity() {}

    public UUID getId() {
        return id;
    }

    public UUID getPhotoId() {
        return photoId;
    }

    public UUID getTripId() {
        return tripId;
    }

    public float getBboxX() {
        return bboxX;
    }

    public float getBboxY() {
        return bboxY;
    }

    public float getBboxW() {
        return bboxW;
    }

    public float getBboxH() {
        return bboxH;
    }

    public String getThumbKey() {
        return thumbKey;
    }

    public UUID getClusterId() {
        return clusterId;
    }
}
