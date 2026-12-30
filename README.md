# matchme

AI-powered trip photo filtering web app. Upload a batch of phone or camera photos, then filter them by **your face**, **anyone else's detected face**, or **natural-language text prompts** (like `"sunset"`, `"beach"`, or `"cars"`)—or combine both.

Built as a self-hosted **Java 21 + Spring Boot** backend showcase paired with PostgreSQL (`pgvector`), a containerized **OpenCLIP + InsightFace** AI service, and a thin **React + Vite** gallery UI.

---

## Key Features

- **Landing Page with Live Filter Preview:** Interactive Goa contact-sheet demo letting visitors test text search, quick scene chips, and face avatars before signing up.
- **Auth & Reference Selfie (Upload or Live Webcam):** Stateless JWT authentication (BCrypt passwords) plus an onboarding selfie via file upload or live browser webcam (`getUserMedia`).
- **Trip-Based Albums:** Organize photos into separate trips with drag-and-drop batch uploads, live indexing status polling, retry-indexing controls, and a lightbox viewer.
- **iPhone HEIC/HEIF Support:** Converts `.heic`/`.heif` photos to JPEG directly in the browser (lazy-loaded `heic-to`) before upload so every browser renders thumbnails and full-size views smoothly.
- **Quota & Batch Limits:** **5 GB storage quota per user** enforced atomically in PostgreSQL, up to **500 MB per batch request** (`20 MB` per single file), and automatic `480 px` JPEG thumbnails.
- **Private by Default + Share Link:** Every trip is private until the owner toggles sharing on, generating a revocable read-only link where friends can filter by face, upload a temporary selfie, or search by text—without co-upload or edit access.
- **Combinable Vector Search:**
  1. **My Face (`Find me`):** Matches against the user's saved reference selfie embedding.
  2. **Pick Any Person:** Click any auto-detected, trip-scoped face cluster tile.
  3. **Text Prompt:** Semantic scene search powered by OpenCLIP embeddings.
  4. **Combined Filters:** Intersect face + text filters (e.g., *you + "sunset"*).

---

## Architecture Overview

```mermaid
flowchart LR
    U["Browser (React + Vite)"] -->|"REST + JWT"| API["Spring Boot API (Java 21)"]
    API -->|"metadata + vectors"| DB["PostgreSQL + pgvector"]
    API -->|"upload / serve photos"| S3["Storage (Local disk now → S3/MinIO later)"]
    API -->|"internal HTTP REST"| AI["AI Service (Docker)"]
    AI -->|"InsightFace"| F["Face detect + embeddings"]
    AI -->|"OpenCLIP"| C["Image + text embeddings"]
```

For full database schema, REST API contracts, AI service endpoints, ADRs, and production upgrade notes, see [docs/architecture.md](./docs/architecture.md).

---

## Tech Stack

| Layer | Technology | Why |
| :--- | :--- | :--- |
| **Frontend** | React 19 + Vite 6 | Thin, readable SPA talking strictly to the Spring Boot REST API |
| **Backend** | Java 21 + Spring Boot 3.4.5 | Stateless JWT auth, atomic quota SQL, bounded async indexing, `RestClient` |
| **Database** | PostgreSQL 16 + `pgvector` | Relational ownership + HNSW cosine similarity search in one database |
| **AI Service** | Docker (FastAPI + OpenCLIP + InsightFace) | Self-hosted, free, open-source 512-d embeddings over internal HTTP |
| **Storage** | `StorageService` interface (local disk) | Zero raw paths in domain services; swappable to MinIO / AWS S3 / R2 |
| **Migrations** | Flyway | Versioned SQL migrations (`ddl-auto: validate`) |
| **CI** | GitHub Actions | Runs backend tests, frontend build, Compose & Python checks on push/PR |

---

## Repository Structure

```text
matchme/
├── .github/workflows/ci.yml  # GitHub Actions CI
├── .env.example              # Environment variable template
├── docker-compose.yml        # Postgres (pgvector) + AI service
├── README.md                 # Overview & quickstart
├── LICENSE                   # MIT License
├── AGENTS.md                 # Project scope & engineering guidelines
├── docs/
│   └── architecture.md       # System design, schema, API & AI contracts, ADRs
├── backend/                  # Java 21 + Spring Boot REST API
│   ├── pom.xml
│   ├── mvnw
│   └── src/
│       ├── main/java/com/matchme/   # auth, trip, photo, indexing, search, storage, common
│       ├── main/resources/db/migration/
│       └── test/java/com/matchme/
├── ai-service/               # Self-hosted OpenCLIP + InsightFace container
│   ├── Dockerfile
│   ├── app.py
│   └── requirements.txt
└── frontend/                 # React + Vite landing page & photo gallery
    ├── public/showcase/      # Landing page sample travel photos
    └── src/
```

---

## Run Locally

### Prerequisites
- **Docker** (for PostgreSQL + `pgvector` and the AI service)
- **Java 21** (set `JAVA_HOME` if your default JDK differs)
- **Node.js 20+** and `npm`

### 1. Start PostgreSQL + AI Service
```bash
cp .env.example .env
docker compose up --build -d
```
First boot downloads the OpenCLIP and InsightFace model weights into persistent Docker volumes. Confirm readiness at `http://localhost:8000/health` (`"status": "ok"`).

### 2. Start the Spring Boot Backend
```bash
cd backend
./mvnw spring-boot:run
```
Flyway automatically applies migrations on startup (`http://localhost:8080/api/health`).

> **Tip if ports `5432` or `8080` are busy:** override via environment variables—for example `POSTGRES_PORT=55434` in `.env`, then start the backend with `SERVER_PORT=18080 DB_URL=jdbc:postgresql://127.0.0.1:55434/matchme` and Vite with `VITE_API_PROXY_TARGET=http://127.0.0.1:18080 npm run dev`.

### 3. Start the React Frontend
```bash
cd frontend
npm install
npm run dev
```
Open `http://localhost:5173`. Vite proxies `/api` requests to the Spring Boot backend.

---

## Verify Builds & Tests

```bash
# Backend unit & web-slice tests (27 tests)
cd backend && ./mvnw -B test

# Frontend production build
cd frontend && npm ci && npm run build

# Docker Compose & AI service syntax checks
docker compose config --quiet
python3 -m py_compile ai-service/app.py
```

---

## Documentation & License

- [Architecture & Technical Spec](./docs/architecture.md)
- [Development Guidelines](./AGENTS.md)
- Licensed under the [MIT License](./LICENSE).
