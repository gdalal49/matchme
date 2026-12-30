import { useMemo, useState } from "react";
import {
  ApertureIcon,
  CameraIcon,
  SearchIcon,
  ShareIcon,
  UploadIcon,
  UserIcon,
} from "./Icons.jsx";

const SAMPLE_PHOTOS = [
  {
    id: "sunset-beach",
    src: "/showcase/sunset-beach.jpg",
    label: "Horizon dusk",
    people: [],
    keywords: ["sunset", "beach", "ocean", "sea", "sky", "evening", "goa", "dusk"],
    scores: { sunset: 94, beach: 92, cars: 0 },
  },
  {
    id: "portrait-coast",
    src: "/showcase/portrait-coast.jpg",
    label: "Cliff overlook",
    people: ["aarav"],
    keywords: ["man", "portrait", "face", "selfie", "sunglasses", "coast", "overlook", "me"],
    scores: { sunset: 42, beach: 68, cars: 0 },
  },
  {
    id: "coastal-car",
    src: "/showcase/coastal-car.jpg",
    label: "Coastal drive",
    people: [],
    keywords: ["car", "cars", "convertible", "road", "drive", "coast", "sunset", "vintage"],
    scores: { sunset: 79, beach: 61, cars: 95 },
  },
  {
    id: "friends-sunset",
    src: "/showcase/friends-sunset.jpg",
    label: "Golden hour group",
    people: ["aarav", "maya"],
    keywords: ["sunset", "friends", "group", "beach", "sea", "laugh", "people"],
    scores: { sunset: 91, beach: 89, cars: 0 },
  },
  {
    id: "lane-cars",
    src: "/showcase/lane-cars.jpg",
    label: "Old town lane",
    people: [],
    keywords: ["car", "cars", "scooter", "street", "lane", "town", "flowers"],
    scores: { sunset: 0, beach: 0, cars: 88 },
  },
  {
    id: "cafe-portrait",
    src: "/showcase/cafe-portrait.jpg",
    label: "Cafe terrace",
    people: ["maya"],
    keywords: ["woman", "portrait", "face", "camera", "cafe", "terrace", "coffee"],
    scores: { sunset: 0, beach: 54, cars: 0 },
  },
];

const SAMPLE_PEOPLE = [
  { id: "aarav", name: "You", src: "/showcase/portrait-coast.jpg", pos: "50% 24%", count: 2 },
  { id: "maya", name: "Friend", src: "/showcase/cafe-portrait.jpg", pos: "50% 22%", count: 2 },
];

const QUICK_CHIPS = [
  { id: "all", label: "All" },
  { id: "sunset", label: "Sunset" },
  { id: "cars", label: "Cars" },
  { id: "beach", label: "Beach" },
];

export default function LandingPage({ onGetStarted, onSignIn }) {
  const [selectedChip, setSelectedChip] = useState("sunset");
  const [selectedPerson, setSelectedPerson] = useState(null);
  const [searchInput, setSearchInput] = useState("");
  const [demoShared, setDemoShared] = useState(true);
  const [demoCopied, setDemoCopied] = useState(false);

  const normalizedQuery = searchInput.trim().toLowerCase();

  const evaluatedPhotos = useMemo(() => {
    return SAMPLE_PHOTOS.map((photo) => {
      const personMatch = !selectedPerson || photo.people.includes(selectedPerson);

      let sceneMatch = true;
      let score = null;

      if (normalizedQuery) {
        sceneMatch =
          photo.keywords.some((kw) => kw.includes(normalizedQuery) || normalizedQuery.includes(kw)) ||
          photo.label.toLowerCase().includes(normalizedQuery);
        score = sceneMatch ? 91 : 0;
      } else if (selectedChip !== "all") {
        const s = photo.scores[selectedChip] || 0;
        sceneMatch = s >= 60;
        score = s;
      } else if (selectedPerson) {
        score = 96;
      }

      const matched = personMatch && sceneMatch;
      return { ...photo, matched, score: matched ? score : null };
    });
  }, [selectedChip, selectedPerson, normalizedQuery]);

  const matchCount = evaluatedPhotos.filter((p) => p.matched).length;
  const activeFilterSummary = useMemo(() => {
    const parts = [];
    if (selectedPerson) {
      parts.push(selectedPerson === "aarav" ? "you" : "friend");
    }
    if (normalizedQuery) {
      parts.push(`"${normalizedQuery}"`);
    } else if (selectedChip !== "all") {
      parts.push(`"${selectedChip}"`);
    }
    if (parts.length === 0) return "6 photos indexed";
    return `${matchCount} match${matchCount === 1 ? "" : "es"} for ${parts.join(" + ")}`;
  }, [selectedPerson, normalizedQuery, selectedChip, matchCount]);

  function handleCopyDemo() {
    navigator.clipboard?.writeText("https://matchme.local/shared/9fK2mP7xQ4").catch(() => {});
    setDemoCopied(true);
    setTimeout(() => setDemoCopied(false), 1600);
  }

  return (
    <div className="landing-shell">
      <header className="landing-nav">
        <div className="landing-nav-inner">
          <a href="#top" className="brand-btn" style={{ textDecoration: "none" }}>
            <span className="brand-dot">
              <ApertureIcon size={14} />
            </span>
            matchme
          </a>

          <nav className="landing-links" aria-label="Page sections">
            <a href="#features">Features</a>
            <a href="#how-it-works">How it works</a>
            <a href="#architecture">Stack</a>
          </nav>

          <div className="landing-nav-actions">
            <button type="button" className="btn btn-ghost" onClick={onSignIn}>
              Sign in
            </button>
            <button type="button" className="btn btn-primary" onClick={onGetStarted}>
              Get started
            </button>
          </div>
        </div>
      </header>

      <main id="top">
        {/* Hero */}
        <section className="landing-hero">
          <div className="landing-hero-copy">
            <h1>Find your trip photos by face or a word.</h1>
            <p className="landing-lead">
              Drop in an album from your phone or camera. Pull up every shot with your face, tap
              someone from the trip, or search scenes like sunset, beach, and cars.
            </p>
            <div className="landing-hero-ctas">
              <button type="button" className="btn btn-primary landing-btn-lg" onClick={onGetStarted}>
                Create free account
              </button>
              <button type="button" className="btn landing-btn-lg" onClick={onSignIn}>
                Sign in
              </button>
            </div>
            <div className="landing-facts">
              <span>5 GB quota per account</span>
              <span>iPhone HEIC ready</span>
              <span>Private by default</span>
            </div>
          </div>

          <div className="proof-frame" aria-label="Interactive photo filtering preview">
            <div className="proof-head">
              <div>
                <div className="proof-title">Goa weekend</div>
                <div className="proof-sub">{activeFilterSummary}</div>
              </div>
              {(selectedPerson || normalizedQuery || selectedChip !== "all") && (
                <button
                  type="button"
                  className="proof-reset"
                  onClick={() => {
                    setSelectedChip("all");
                    setSelectedPerson(null);
                    setSearchInput("");
                  }}
                >
                  Reset
                </button>
              )}
            </div>

            <div className="proof-search">
              <div className="proof-search-input-wrap">
                <SearchIcon size={14} />
                <input
                  type="text"
                  value={searchInput}
                  onChange={(e) => {
                    setSearchInput(e.target.value);
                    if (e.target.value.trim()) setSelectedChip("all");
                  }}
                  placeholder='Try "sunset", "car", or "beach"'
                  aria-label="Filter sample trip photos by text"
                />
              </div>

              <div className="proof-controls-row">
                <div className="proof-chips">
                  {QUICK_CHIPS.map((chip) => (
                    <button
                      key={chip.id}
                      type="button"
                      className={`proof-chip ${!normalizedQuery && selectedChip === chip.id ? "active" : ""}`}
                      onClick={() => {
                        setSearchInput("");
                        setSelectedChip(chip.id);
                      }}
                    >
                      {chip.label}
                    </button>
                  ))}
                </div>

                <div className="proof-people" role="group" aria-label="Filter by person">
                  {SAMPLE_PEOPLE.map((person) => {
                    const active = selectedPerson === person.id;
                    return (
                      <button
                        key={person.id}
                        type="button"
                        className={`proof-person ${active ? "active" : ""}`}
                        onClick={() => setSelectedPerson(active ? null : person.id)}
                        title={`Filter by ${person.name}`}
                      >
                        <img
                          src={person.src}
                          alt={person.name}
                          style={{ objectPosition: person.pos }}
                        />
                        <span>{person.name}</span>
                      </button>
                    );
                  })}
                </div>
              </div>
            </div>

            <div className="proof-grid">
              {evaluatedPhotos.map((photo) => (
                <div
                  key={photo.id}
                  className={`proof-photo ${photo.matched ? "matched" : "dimmed"}`}
                >
                  <img src={photo.src} alt={photo.label} />
                  {photo.matched && photo.score !== null && (
                    <span className="proof-score">{photo.score}%</span>
                  )}
                  <span className="proof-caption">{photo.label}</span>
                </div>
              ))}
            </div>
          </div>
        </section>

        {/* Feature Bands */}
        <section id="features" className="landing-section">
          <div className="landing-section-head">
            <h2>Search the way you remember a trip</h2>
            <p>Skip manual tagging and endless scrolling through duplicate frames.</p>
          </div>

          <div className="feature-band">
            <div className="feature-copy">
              <h3>Combine faces with plain-text scenes</h3>
              <p>
                Add your reference selfie once—by live webcam or file upload—so one click brings up
                every shot you&apos;re in. Click any detected person tile to find friends, or pair a
                face with a prompt like &ldquo;sunset&rdquo; to narrow straight to the shot you
                have in mind.
              </p>
              <ul className="feature-list">
                <li>
                  <UserIcon size={15} />
                  <span>Live webcam or uploaded selfie powers one-tap &ldquo;Find me&rdquo;</span>
                </li>
                <li>
                  <CameraIcon size={15} />
                  <span>Faces automatically detected and grouped per trip</span>
                </li>
                <li>
                  <SearchIcon size={15} />
                  <span>Natural-language search backed by OpenCLIP vectors</span>
                </li>
              </ul>
            </div>

            <div className="showcase-combo">
              <div className="combo-main">
                <img src="/showcase/friends-sunset.jpg" alt="Friends laughing on the beach at sunset" />
                <div className="combo-tag">
                  <span>You + &ldquo;sunset&rdquo;</span>
                  <strong>91%</strong>
                </div>
              </div>
              <div className="combo-side">
                <div className="combo-thumb">
                  <img src="/showcase/portrait-coast.jpg" alt="Reference selfie match" />
                  <span>You</span>
                </div>
                <div className="combo-thumb">
                  <img src="/showcase/sunset-beach.jpg" alt="Sunset scene match" />
                  <span>Sunset</span>
                </div>
              </div>
            </div>
          </div>

          <div className="feature-band reverse">
            <div className="feature-copy">
              <h3>Handles phone HEICs and big camera dumps</h3>
              <p>
                Mix iPhone HEIC files with high-res Sony or DSLR JPEGs in the same trip. HEIC
                photos convert right in your browser before upload so every browser renders grids
                and full-size previews cleanly.
              </p>
              <ul className="feature-list">
                <li>
                  <UploadIcon size={15} />
                  <span>Atomic quota tracking prevents concurrent uploads from overshooting</span>
                </li>
                <li>
                  <ApertureIcon size={15} />
                  <span>480 px JPEG thumbnails keep large albums fast to browse</span>
                </li>
              </ul>
            </div>

            <div className="spec-hairline-grid">
              <div className="spec-cell">
                <span className="spec-val">5 GB</span>
                <span className="spec-key">Storage per account</span>
              </div>
              <div className="spec-cell">
                <span className="spec-val">500 MB</span>
                <span className="spec-key">Max upload batch</span>
              </div>
              <div className="spec-cell">
                <span className="spec-val">HEIC</span>
                <span className="spec-key">Auto-converted to JPEG</span>
              </div>
              <div className="spec-cell">
                <span className="spec-val">20 MB</span>
                <span className="spec-key">Max single file size</span>
              </div>
            </div>
          </div>

          <div className="feature-band">
            <div className="feature-copy">
              <h3>Private albums, one-toggle sharing</h3>
              <p>
                Trips stay visible only to you by default. Flip sharing on to hand friends a
                read-only link where they can tap their face or upload a quick selfie to grab their
                own photos—with zero edit, upload, or delete access.
              </p>
              <ul className="feature-list">
                <li>
                  <ShareIcon size={15} />
                  <span>Turning sharing off immediately invalidates the previous token</span>
                </li>
              </ul>
            </div>

            <div className="share-demo">
              <div className="share-demo-top">
                <div>
                  <div className="share-demo-title">Goa weekend</div>
                  <div className="share-demo-sub">
                    {demoShared
                      ? "Anyone with this link can view and filter"
                      : "Private — only you can access this trip"}
                  </div>
                </div>
                <button
                  type="button"
                  role="switch"
                  aria-checked={demoShared}
                  aria-label="Toggle sample share link"
                  className={`toggle-pill ${demoShared ? "on" : ""}`}
                  onClick={() => setDemoShared((s) => !s)}
                >
                  <span className="toggle-knob" />
                </button>
              </div>

              {demoShared ? (
                <div className="share-demo-url-row">
                  <span className="share-demo-url">matchme.local/shared/9fK2mP7xQ4</span>
                  <button type="button" className="btn btn-sm btn-primary" onClick={handleCopyDemo}>
                    {demoCopied ? "Copied" : "Copy"}
                  </button>
                </div>
              ) : (
                <div className="share-demo-off">Link disabled. Previous URL no longer works.</div>
              )}

              <div className="share-demo-perms">
                <span>View and filter photos</span>
                <span>Uploading and deleting locked</span>
              </div>
            </div>
          </div>
        </section>

        {/* How it works */}
        <section id="how-it-works" className="landing-well-band">
          <div className="landing-section">
            <div className="landing-section-head">
              <h2>From upload to search in three steps</h2>
              <p>Everything processes automatically in the background after you drop files in.</p>
            </div>
            <div className="steps-row">
              <div className="step-item">
                <span className="step-num">1</span>
                <h3>Upload a trip</h3>
                <p>
                  Create an album and drop phone HEICs, PNGs, WebPs, or camera JPEGs. Files save
                  under UUID keys with instant grid thumbnails.
                </p>
              </div>
              <div className="step-item">
                <span className="step-num">2</span>
                <h3>Background indexing</h3>
                <p>
                  A bounded Spring worker calls the local Docker AI service (OpenCLIP + InsightFace)
                  and stores 512-d vectors in PostgreSQL.
                </p>
              </div>
              <div className="step-item">
                <span className="step-num">3</span>
                <h3>Filter and share</h3>
                <p>
                  Search with your selfie, any grouped person tile, or plain text. Share a revocable
                  read-only link whenever friends ask for their photos.
                </p>
              </div>
            </div>
          </div>
        </section>

        {/* Architecture */}
        <section id="architecture" className="landing-section">
          <div className="landing-section-head">
            <h2>Under the hood</h2>
            <p>Self-hosted open-source stack—zero paid third-party vision APIs.</p>
          </div>
          <div className="stack-strip">
            <div className="stack-col">
              <div className="stack-name">Java 21 &amp; Spring Boot</div>
              <div className="stack-desc">
                JWT auth, atomic quota SQL, Flyway migrations, and async indexing.
              </div>
            </div>
            <div className="stack-col">
              <div className="stack-name">PostgreSQL &amp; pgvector</div>
              <div className="stack-desc">
                Relational ownership checks and HNSW cosine similarity in one database.
              </div>
            </div>
            <div className="stack-col">
              <div className="stack-name">OpenCLIP &amp; InsightFace</div>
              <div className="stack-desc">
                Stateless Docker service returning normalized image, text, and face embeddings.
              </div>
            </div>
            <div className="stack-col">
              <div className="stack-name">React &amp; Vite</div>
              <div className="stack-desc">
                Thin light-gallery client with live webcam capture and browser HEIC conversion.
              </div>
            </div>
          </div>
        </section>

        {/* Closing CTA */}
        <section className="landing-cta">
          <h2>Bring your next trip album</h2>
          <p>Create an account, snap or upload a selfie, and drop in your first folder of photos.</p>
          <div className="landing-hero-ctas" style={{ justifyContent: "center" }}>
            <button type="button" className="btn btn-primary landing-btn-lg" onClick={onGetStarted}>
              Create free account
            </button>
            <button type="button" className="btn landing-btn-lg" onClick={onSignIn}>
              Sign in
            </button>
          </div>
        </section>
      </main>

      <footer className="landing-footer">
        <div className="landing-footer-inner">
          <div className="brand-btn" style={{ cursor: "default", fontSize: 15 }}>
            <span className="brand-dot" style={{ width: 20, height: 20 }}>
              <ApertureIcon size={12} />
            </span>
            matchme
          </div>
          <span>Self-hosted trip photo search</span>
        </div>
      </footer>
    </div>
  );
}
