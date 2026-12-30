# matchme — Architecture & Technical Specification

This document is the source of truth for the system design, data model, API contracts, and technical decisions behind `matchme`.

---

## 1. Goals & Scope

### Primary Goal
Build a resume-worthy **demo** of an AI-powered trip photo filtering platform with a clean **Java 21 + Spring Boot** backend, self-hosted open-source AI models in Docker, and a thin React UI.

### Demo v1 Scope
- Up to **5 GB storage per user** (batch uploads up to **500 MB** per request, **20 MB** per single file).
- Still images only (`image/jpeg`, `image/png`, `image/webp` stored server-side; iPhone `HEIC`/`HEIF` converted to JPEG client-side before upload via lazy-loaded `heic-to` so every browser renders them natively).
- Trip-based albums with optional view-and-filter share links.
- Filter by onboarding selfie, clicked auto-detected face, text prompt, or combinations.

### Out of Scope for v1 (Future / Production)
- Video indexing and filtering.
- Co-uploading, commenting, or edit permissions on shared trips.
- External cloud photo imports (e.g., Google Photos).
- Paid third-party vision/embedding APIs.

---

## 2. System Architecture

```mermaid
flowchart LR
    Client["React + Vite SPA"] -->|"REST + JWT"| API["Spring Boot API (Java 21)"]
    API -->|"JPA / JDBC + Flyway"| DB[("PostgreSQL + pgvector")]
    API -->|"StorageService"| Store[("Local Disk / MinIO S3")]
    API -->|"HTTP REST (JSON)"| AI["AI Service Container (Docker)"]
    AI --> CLIP["OpenCLIP (image + text vectors)"]
    AI --> Face["InsightFace (face boxes + vectors)"]
```

### Core Components

| Component | Responsibility |
| :--- | :--- |
| **Backend (`backend/`)** | Auth (JWT), onboarding selfie, trip CRUD & share tokens, quota enforcement, upload + thumbnail generation, async indexing orchestration, vector similarity search & ranking, serving images. |
| **AI Service (`ai-service/`)** | Stateless HTTP container wrapping **OpenCLIP** and **InsightFace**. Receives an image or text string and returns normalized float vectors + face bounding boxes. Zero app state or database access. |
| **Database (`postgres + pgvector`)** | Single source of truth for users, trips, photo metadata, face boxes/clusters, indexing status, and vector embeddings. |
| **Storage (`StorageService`)** | Interface abstracting `save`, `load`, `delete`, and `getUrl`. Demo uses local disk volume; production swaps in S3 / MinIO / Cloudflare R2. |
| **Frontend (`frontend/`)** | Thin single-page React + Vite app handling auth, trip management, drag-and-drop uploads with progress, people tiles, text search, combined filters, and shared-link view. |

---

## 3. Core Flows

### A. Photo Upload & Async Indexing

```mermaid
sequenceDiagram
    participant U as User (Browser)
    participant API as Spring Boot
    participant S as StorageService
    participant DB as Postgres + pgvector
    participant AI as AI Service (Docker)

    U->>API: POST /api/trips/{id}/photos (multipart)
    API->>DB: Verify ownership & 5 GB quota
    API->>S: Save original + generate thumbnail
    API->>DB: Insert photo (index_status = PENDING)
    API-->>U: 202 Accepted (photo metadata)

    Note over API,AI: Async background worker (@Async / job runner)
    API->>DB: Mark PROCESSING
    API->>AI: POST /embed/image (photo bytes)
    AI-->>API: clip_embedding[]
    API->>AI: POST /faces/detect (photo bytes)
    AI-->>API: faces[{bbox, embedding}]
    API->>DB: Save clip_embedding + faces + assign cluster_id
    API->>DB: Mark READY (or FAILED with retry info)
```

### B. Combined Search Flow (Face + Text)
1. Client sends `POST /api/trips/{id}/search` (or `POST /api/shared/{token}/search`) with optional `text`, `faceId`, `useMySelfie`, or `referenceImage`.
2. If `text` is provided, Spring Boot calls AI Service `POST /embed/text` to get a query vector.
3. If a face filter is selected:
   - `useMySelfie=true` → uses `users.reference_face_embedding`.
   - `faceId` → uses `faces.embedding` (or cluster centroid for `cluster_id`).
   - `referenceImage` → calls AI Service `POST /faces/detect` and picks the primary face vector (useful on shared links).
4. Postgres + `pgvector` executes cosine similarity queries on `photos.clip_embedding` and/or `faces.embedding` scoped to `trip_id`.
5. Backend intersects/ranks results above configured similarity thresholds and returns ordered photo cards + thumbnail URLs + match scores.

### C. Shared Trip Link Flow
- Owner toggles sharing on via `PATCH /api/trips/{id}/share`.
- Backend generates a cryptographically random `share_token` (or clears/rotates it when toggled off).
- Anyone with the link can access read-only views and filter photos via `/api/shared/{token}/...`—including uploading a temporary selfie (not persisted to an account) to find their own shots.

---

## 4. Backend Package Layout

```text
backend/src/main/java/com/matchme/
├── auth/        # Registration, login, JWT filter/service, reference selfie
├── trip/        # Trip CRUD, ownership checks, share-token management
├── photo/       # Multipart upload, MIME validation, 5 GB quota guard, thumbnails
├── indexing/    # Async worker calling AI service, retry/status, face clustering
├── search/      # Vector query builder, hybrid scoring, response DTOs
├── storage/     # StorageService interface + LocalStorageService (+ future S3)
└── common/      # Exception handling, config properties, security config
```

---

## 5. Database Schema (`PostgreSQL + pgvector`)

> Enable extension via Flyway: `CREATE EXTENSION IF NOT EXISTS vector;`  
> Exact vector dimensions (`CLIP_DIM`, `FACE_DIM`) must match the chosen model checkpoints (e.g., `512` for ViT-B/32 OpenCLIP and `512` for ArcFace/InsightFace).

### `users`
| Column | Type | Notes |
| :--- | :--- | :--- |
| `id` | `UUID PK` | |
| `email` | `VARCHAR UNIQUE NOT NULL` | Normalized lowercase |
| `password_hash` | `VARCHAR NOT NULL` | BCrypt |
| `display_name` | `VARCHAR NOT NULL` | |
| `storage_used_bytes` | `BIGINT NOT NULL DEFAULT 0` | Enforced `<= 5_368_709_120` (5 GB, config-driven) |
| `selfie_storage_key` | `VARCHAR` | Optional saved thumbnail |
| `reference_face_embedding` | `vector(FACE_DIM)` | Generated from onboarding selfie |
| `created_at` | `TIMESTAMPTZ NOT NULL` | |

### `trips`
| Column | Type | Notes |
| :--- | :--- | :--- |
| `id` | `UUID PK` | |
| `owner_id` | `UUID FK -> users(id)` | Indexed |
| `name` | `VARCHAR NOT NULL` | e.g., "Goa Trip 2026" |
| `description` | `TEXT` | Optional |
| `is_shared` | `BOOLEAN NOT NULL DEFAULT FALSE` | Private by default |
| `share_token` | `VARCHAR UNIQUE` | Random URL-safe token when shared |
| `created_at` | `TIMESTAMPTZ NOT NULL` | |

### `photos`
| Column | Type | Notes |
| :--- | :--- | :--- |
| `id` | `UUID PK` | |
| `trip_id` | `UUID FK -> trips(id) ON DELETE CASCADE` | Indexed |
| `original_filename` | `VARCHAR NOT NULL` | |
| `content_type` | `VARCHAR NOT NULL` | Validated image MIME |
| `size_bytes` | `BIGINT NOT NULL` | |
| `storage_key` | `VARCHAR NOT NULL` | Key in `StorageService` |
| `thumb_key` | `VARCHAR NOT NULL` | Resized thumbnail for fast grids |
| `clip_embedding` | `vector(CLIP_DIM)` | Cosine HNSW index |
| `index_status` | `VARCHAR NOT NULL` | `PENDING`, `PROCESSING`, `READY`, `FAILED` |
| `index_error` | `TEXT` | Populated on failure |
| `created_at` | `TIMESTAMPTZ NOT NULL` | |

### `faces`
| Column | Type | Notes |
| :--- | :--- | :--- |
| `id` | `UUID PK` | |
| `photo_id` | `UUID FK -> photos(id) ON DELETE CASCADE` | Indexed |
| `trip_id` | `UUID FK -> trips(id) ON DELETE CASCADE` | Denormalized for fast trip queries |
| `bbox_x`, `bbox_y`, `bbox_w`, `bbox_h` | `REAL NOT NULL` | Normalized or pixel coordinates |
| `thumb_key` | `VARCHAR` | Cropped face tile image |
| `cluster_id` | `UUID` | Groups same person across a trip |
| `embedding` | `vector(FACE_DIM)` | Cosine HNSW index |

---

## 6. REST API Contract

### Auth
- `POST /api/auth/register` — create account (`email`, `password`, `displayName`) → JWT + user profile
- `POST /api/auth/login` — authenticate → JWT + user profile
- `GET /api/auth/me` — profile, storage used vs. 5 GB quota, whether selfie is set
- `POST /api/auth/me/selfie` — multipart selfie (file upload or live webcam capture) → stores selfie and extracts `reference_face_embedding` via the AI service (`422` if 0 faces detected; degrades gracefully if AI service is unavailable)
- `GET /api/auth/me/selfie` — serves the user's saved reference selfie image

### Trips & Sharing
- `GET /api/trips` — list owner's trips with photo count & indexing summary
- `POST /api/trips` — create trip (`name`, `description`)
- `GET /api/trips/{tripId}` — trip details (owner only)
- `PATCH /api/trips/{tripId}` — rename / update trip
- `DELETE /api/trips/{tripId}` — delete trip, photos, faces, and decrement `storage_used_bytes`
- `PATCH /api/trips/{tripId}/share` — toggle sharing (`{ "enabled": true }`) → returns `shareToken`
- `GET /api/shared/{token}` — public read-only trip summary (no owner email/secrets)

### Photos & People
- `POST /api/trips/{tripId}/photos` — batch multipart upload (`files`); validates JPEG/PNG/WebP decodability, atomically enforces 5 GB user quota (`413 Payload Too Large` when exceeded), generates JPEG thumbnails, returns `202 Accepted` with `uploaded` + per-file `failed` list
- `GET /api/trips/{tripId}/photos` — paginated grid + `indexStatus` counts
- `GET /api/trips/{tripId}/photos/{photoId}/file` — serve original (supports `?variant=thumb`)
- `DELETE /api/trips/{tripId}/photos/{photoId}` — remove photo & reclaim quota
- `POST /api/trips/{tripId}/photos/{photoId}/reindex` & `POST /api/trips/{tripId}/reindex` — re-queue a single photo or all `PENDING`/`FAILED` photos for async indexing
- `GET /api/trips/{tripId}/people` — auto-grouped face clusters (representative face crop + count)
- `GET /api/trips/{tripId}/people/{faceId}/thumb` — serve cropped face avatar JPEG
- *(Shared equivalents)*: `GET /api/shared/{token}/photos`, `GET /api/shared/{token}/people`, `GET /api/shared/{token}/people/{faceId}/thumb`, `GET /api/shared/{token}/photos/{photoId}/file`

### Search
- `POST /api/trips/{tripId}/search` — JSON (`text`, `useMySelfie`, `clusterId`, `faceId`, `minTextScore`, `minFaceScore`, `page`, `size`)
- `POST /api/trips/{tripId}/search/selfie` — multipart (`referenceImage`, optional `text`, score/page params)
- `POST /api/shared/{token}/search` — same JSON search (`useMySelfie` rejected for unauthenticated shared views)
- `POST /api/shared/{token}/search/selfie` — lets shared-link visitors upload a temporary selfie (not persisted) to find their own shots

---

## 7. Internal AI Service Contract

Spring Boot communicates with `ai-service` over an internal Docker network (not exposed publicly):

| Endpoint | Request | Response |
| :--- | :--- | :--- |
| `GET /health` | — | `{ "status": "ok", "models": { ... } }` |
| `POST /embed/image` | multipart `file` | `{ "embedding": [float...], "dim": 512 }` |
| `POST /embed/text` | `{ "text": "sunset" }` | `{ "embedding": [float...], "dim": 512 }` |
| `POST /faces/detect` | multipart `file` | `{ "faces": [{ "bbox": [x,y,w,h], "score": 0.99, "embedding": [float...] }] }` (normalized `[0..1]` coords, sorted largest × confidence first) |

---

## 8. Key Decisions (ADRs)

| # | Decision | Rationale |
| :--- | :--- | :--- |
| 1 | **Java 21 + Spring Boot** for backend | Matches team strength; strong resume showcase for backend engineering. |
| 2 | **Self-hosted OpenCLIP + InsightFace in Docker** | Free, open-source, resume-friendly, and isolates ML dependencies from Java via HTTP. |
| 3 | **PostgreSQL + `pgvector`** | Keeps metadata and vector search transactional in one database instead of adding a separate vector DB for demo scale. |
| 4 | **Trip-based albums, private by default + share link** | Natural photo organization; share link enables friends to find their own faces without complex ACLs. |
| 5 | **5 GB per user demo quota** | Plenty of room for phone and high-res camera albums while bounding local disk usage. |
| 6 | **`StorageService` abstraction** | Local volume for demo; clean swap to MinIO / AWS S3 / R2 in production. |

---

## 9. Security & Reliability Notes (Demo Baseline)
- Passwords hashed with BCrypt; stateless JWT auth with configurable secret/expiry.
- Strict ownership checks on every `/api/trips/**` and `/api/photos/**` endpoint.
- Share links use cryptographically random URL-safe tokens; disabling sharing invalidates the token.
- Validate uploaded file MIME type and size; never trust client-supplied filenames for disk paths (store by UUID key).
- Transactional quota accounting (`storage_used_bytes`) updated atomically on upload and delete.

---

## 10. Production Upgrade Path (Post-Demo)
- **AI Compute:** Move `ai-service` to autoscaled cloud GPU instances with batched inference.
- **Storage:** Swap `LocalStorageService` for S3 / Cloudflare R2 + CDN with signed URLs.
- **Async Indexing:** Replace in-process Spring `@Async` with a durable queue (Kafka / SQS / RabbitMQ) and dead-letter retries.
- **Database:** Managed PostgreSQL with `pgvector`, read replicas, and tuned HNSW indexes.
- **Caching & Rate Limits:** Redis for search result caching and rate-limiting shared-link searches.
