# AGENTS.md — matchme Guidelines

Read this file and [docs/architecture.md](./docs/architecture.md) before making code changes. These rules keep the project focused, consistent, and aligned with the agreed design.

## 1. Project Context & Developer Profile
- **Goal:** Build `matchme`, a resume-worthy **demo** app that filters trip photos by face (user's reference selfie or any detected person) and natural-language text prompts (e.g., `"sunset"`, `"cars"`).
- **Primary Developer Context:** Java backend engineer with limited frontend and Python/Node.js experience. Keep Java code idiomatic, clean, and well-structured; keep the AI container self-contained so the user never has to write Python; keep the React frontend simple, thin, and easy to follow.

## 2. Locked Tech Stack & Boundaries
- **Backend (`backend/`):** Java 21 + Spring Boot (REST + JWT + Flyway + Spring Data JPA/JDBC). Do **not** rewrite backend logic in Python or Node.js.
- **Database:** PostgreSQL + `pgvector`. Do **not** introduce a separate vector database for v1.
- **AI Service (`ai-service/`):** Self-hosted Docker container wrapping **OpenCLIP** and **InsightFace**, called by Spring Boot over internal HTTP only. Do **not** replace this with paid third-party AI APIs unless explicitly requested.
- **Storage:** Always go through the `StorageService` interface (local disk implementation for demo, swappable to MinIO / S3 later). Never write raw file paths inside controllers or domain services.
- **Frontend (`frontend/`):** Thin React + Vite SPA talking strictly to the Spring Boot REST API. No business logic or direct AI/DB calls in the frontend.

## 3. Scope Guardrails (Stay Within Demo v1)
Always build **for**:
- Auth + onboarding reference selfie
- Trip-based albums (private by default + optional read-only view-and-filter share link)
- **5 GB storage quota per user**
- Still images only (`jpeg`, `png`, `webp`)
- Search by: user's selfie, clicked detected face cluster, text prompt, or combined filters

Do **not** add unrequested scope:
- No video support
- No co-uploading, editing, or commenting on shared links
- No Google Photos / external cloud imports
- No Kafka/Redis/microservices sprawl during demo v1 (keep clean interfaces so they can be added later)

## 4. Coding & Structure Conventions
- Follow the package layout in `docs/architecture.md`:
  `auth`, `trip`, `photo`, `indexing`, `search`, `storage`, `common`.
- **Database changes:** Always add versioned Flyway migrations under `backend/src/main/resources/db/migration/`; never rely on `ddl-auto: update`.
- **Security:** Enforce ownership checks on all non-shared trip/photo endpoints, validate MIME types and quota atomically, and store files by UUID keys (never raw filenames).
- **Config:** Keep secrets, ports, AI service URL, storage root, and thresholds in `application.yml` / environment variables—never hardcoded.
- **Error Handling:** Return consistent JSON error responses via a global `@RestControllerAdvice`.
- **Documentation Sync:** Whenever a table, API endpoint, or AI service contract changes, update `docs/architecture.md` (and `README.md` if setup/run steps change) in the same change set.

## 5. Build Order & Workflow
Build strictly phase by phase and confirm before starting the next phase:
1. **Phase 1 — Foundation:** `docker-compose.yml` (Postgres + `pgvector`), Spring Boot skeleton, Flyway migrations.
2. **Phase 2 — Backend Core:** Auth + selfie, trips + share links, upload + 5 GB quota + thumbnails.
3. **Phase 3 — AI & Search:** Docker AI service (OpenCLIP + InsightFace), async indexing, face clustering, vector search.
4. **Phase 4 — Frontend & Polish:** React UI, integration tests, final demo polish.

## 6. Verification Expectations
- Before reporting a phase or task done, run the relevant build/test commands (e.g., `./mvnw test` for backend, `npm run build` for frontend, container health checks for Docker services) and confirm they pass.
- Do not make speculative edits outside the active task.
