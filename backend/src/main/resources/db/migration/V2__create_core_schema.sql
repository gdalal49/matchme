-- Core relational + vector schema for matchme demo v1.
-- Matches docs/architecture.md section 5.
-- Vector dimension 512 aligns with OpenCLIP ViT-B/32 and InsightFace ArcFace defaults.

CREATE TABLE users (
    id                       UUID PRIMARY KEY,
    email                    VARCHAR(320) NOT NULL UNIQUE,
    password_hash            VARCHAR(255) NOT NULL,
    display_name             VARCHAR(120) NOT NULL,
    storage_used_bytes       BIGINT       NOT NULL DEFAULT 0 CHECK (storage_used_bytes >= 0),
    selfie_storage_key       VARCHAR(255),
    reference_face_embedding vector(512),
    created_at               TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_users_email_lowercase CHECK (email = LOWER(email))
);

CREATE TABLE trips (
    id          UUID PRIMARY KEY,
    owner_id    UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name        VARCHAR(160) NOT NULL,
    description TEXT,
    is_shared   BOOLEAN      NOT NULL DEFAULT FALSE,
    share_token VARCHAR(128) UNIQUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_trips_owner_id ON trips(owner_id);

CREATE TABLE photos (
    id                UUID PRIMARY KEY,
    trip_id           UUID         NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
    original_filename VARCHAR(255) NOT NULL,
    content_type      VARCHAR(64)  NOT NULL,
    size_bytes        BIGINT       NOT NULL CHECK (size_bytes > 0),
    storage_key       VARCHAR(255) NOT NULL UNIQUE,
    thumb_key         VARCHAR(255) NOT NULL,
    clip_embedding    vector(512),
    index_status      VARCHAR(24)  NOT NULL DEFAULT 'PENDING'
        CHECK (index_status IN ('PENDING', 'PROCESSING', 'READY', 'FAILED')),
    index_error       TEXT,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_photos_trip_status ON photos(trip_id, index_status);
CREATE INDEX idx_photos_trip_created ON photos(trip_id, created_at DESC);

-- HNSW cosine-similarity index for text/image semantic search via OpenCLIP vectors.
-- pgvector automatically skips rows where clip_embedding IS NULL.
CREATE INDEX idx_photos_clip_embedding_hnsw
    ON photos USING hnsw (clip_embedding vector_cosine_ops);

CREATE TABLE faces (
    id         UUID PRIMARY KEY,
    photo_id   UUID         NOT NULL REFERENCES photos(id) ON DELETE CASCADE,
    trip_id    UUID         NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
    bbox_x     REAL         NOT NULL,
    bbox_y     REAL         NOT NULL,
    bbox_w     REAL         NOT NULL,
    bbox_h     REAL         NOT NULL,
    thumb_key  VARCHAR(255),
    cluster_id UUID,
    embedding  vector(512)  NOT NULL
);

CREATE INDEX idx_faces_photo_id ON faces(photo_id);
CREATE INDEX idx_faces_trip_id ON faces(trip_id);
CREATE INDEX idx_faces_cluster_id ON faces(cluster_id) WHERE cluster_id IS NOT NULL;

-- HNSW cosine-similarity index for matching selfies and face clusters via InsightFace vectors.
CREATE INDEX idx_faces_embedding_hnsw
    ON faces USING hnsw (embedding vector_cosine_ops);
