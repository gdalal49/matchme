import { useEffect, useRef, useState } from "react";
import { api } from "../api.js";
import { ACCEPTED_IMAGE_TYPES, prepareImageForUpload } from "../imageUtils.js";
import AuthImage from "./AuthImage.jsx";
import { ApertureIcon, SearchIcon, UploadIcon } from "./Icons.jsx";
import Lightbox from "./Lightbox.jsx";

export default function SharedTripView({ token }) {
  const [trip, setTrip] = useState(null);
  const [photos, setPhotos] = useState([]);
  const [people, setPeople] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const [textQuery, setTextQuery] = useState("");
  const [selectedClusterId, setSelectedClusterId] = useState(null);
  const [selfieFile, setSelfieFile] = useState(null);
  const [searchResults, setSearchResults] = useState(null);
  const [searching, setSearching] = useState(false);
  const [lightboxIndex, setLightboxIndex] = useState(-1);

  const selfieRef = useRef(null);

  useEffect(() => {
    let active = true;
    setLoading(true);
    Promise.all([
      api.getSharedTrip(token),
      api.listSharedPhotos(token, 0, 80),
      api.listSharedPeople(token),
    ])
      .then(([tripData, photoPage, peopleData]) => {
        if (!active) return;
        setTrip(tripData);
        setPhotos(photoPage.photos);
        setPeople(peopleData);
        setError("");
      })
      .catch((err) => {
        if (active) setError(err.message);
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [token]);

  async function runSearch(overrides = {}) {
    const nextText = overrides.text !== undefined ? overrides.text : textQuery;
    const nextCluster =
      overrides.clusterId !== undefined ? overrides.clusterId : selectedClusterId;
    const nextSelfie = overrides.selfieFile !== undefined ? overrides.selfieFile : selfieFile;

    if (!nextText.trim() && !nextCluster && !nextSelfie) {
      setSearchResults(null);
      return;
    }

    setSearching(true);
    setError("");
    try {
      const res = nextSelfie
        ? await api.searchSharedTripWithSelfie(token, nextSelfie, nextText)
        : await api.searchSharedTrip(token, {
            text: nextText.trim() || null,
            useMySelfie: false,
            clusterId: nextCluster,
            page: 0,
            size: 80,
          });
      setSearchResults(res.results);
    } catch (err) {
      setError(err.message);
    } finally {
      setSearching(false);
    }
  }

  function clearFilters() {
    setTextQuery("");
    setSelectedClusterId(null);
    setSelfieFile(null);
    setSearchResults(null);
  }

  const displayedPhotos = searchResults !== null ? searchResults : photos;
  const isFiltered = searchResults !== null;

  return (
    <div className="app-shell">
      <header className="topbar">
        <div className="brand-btn" style={{ cursor: "default" }}>
          <span className="brand-dot">
            <ApertureIcon size={14} />
          </span>
          matchme
        </div>
        <span className="pill">Shared view</span>
      </header>

      <main className="page-main">
        {loading ? (
          <p style={{ color: "var(--muted)" }}>Loading shared trip...</p>
        ) : error && !trip ? (
          <div className="empty-box">
            <h2>Link unavailable</h2>
            <p>{error || "This shared trip link may have been turned off by the owner."}</p>
          </div>
        ) : (
          <>
            <div className="section-header">
              <div>
                <h1>{trip?.name}</h1>
                {trip?.description && <p>{trip.description}</p>}
              </div>
              <span className="pill">{trip?.photoCount || 0} photos</span>
            </div>

            {error && (
              <div className="notice notice-error" style={{ marginBottom: 14 }}>
                {error}
              </div>
            )}

            <section className="search-panel">
              <form
                className="search-bar"
                onSubmit={(e) => {
                  e.preventDefault();
                  runSearch();
                }}
              >
                <div className="search-input-wrap">
                  <SearchIcon />
                  <input
                    className="search-input"
                    value={textQuery}
                    onChange={(e) => setTextQuery(e.target.value)}
                    placeholder='Search photos like "sunset" or "group"'
                  />
                </div>

                <input
                  ref={selfieRef}
                  type="file"
                  accept={ACCEPTED_IMAGE_TYPES}
                  hidden
                  onChange={async (e) => {
                    const raw = e.target.files?.[0];
                    e.target.value = "";
                    if (!raw) return;
                    try {
                      const f = await prepareImageForUpload(raw);
                      setSelfieFile(f);
                      setSelectedClusterId(null);
                      runSearch({ selfieFile: f, clusterId: null });
                    } catch (err) {
                      setError(err.message);
                    }
                  }}
                />
                <button
                  type="button"
                  className={`btn ${selfieFile ? "btn-chip-active" : ""}`}
                  onClick={() => selfieRef.current?.click()}
                >
                  <UploadIcon />
                  Find my photos
                </button>
                <button type="submit" className="btn btn-primary" disabled={searching}>
                  {searching ? "Searching..." : "Search"}
                </button>
              </form>

              {people.length > 0 && (
                <div className="people-strip">
                  <span className="people-label">People</span>
                  {people.map((person) => (
                    <button
                      key={person.clusterId}
                      type="button"
                      className={`person-tile ${
                        selectedClusterId === person.clusterId ? "active" : ""
                      }`}
                      onClick={() => {
                        const next =
                          selectedClusterId === person.clusterId ? null : person.clusterId;
                        setSelectedClusterId(next);
                        setSelfieFile(null);
                        runSearch({ clusterId: next, selfieFile: null });
                      }}
                    >
                      <AuthImage src={person.thumbnailUrl} publicSrc alt="Detected person" />
                      <span className="person-count">{person.faceCount}</span>
                    </button>
                  ))}
                </div>
              )}
            </section>

            <div className="filter-summary">
              <span>
                {isFiltered
                  ? `${displayedPhotos.length} matching photo(s)`
                  : `${photos.length} photo(s)`}
              </span>
              {isFiltered && (
                <button type="button" className="link-btn" onClick={clearFilters}>
                  Clear filters
                </button>
              )}
            </div>

            {displayedPhotos.length === 0 ? (
              <div className="empty-box">
                <h2>No matching photos</h2>
                <p>Try uploading a clear selfie or searching with another prompt.</p>
                {isFiltered && (
                  <button type="button" className="btn" onClick={clearFilters}>
                    Show all photos
                  </button>
                )}
              </div>
            ) : (
              <div className="photo-grid">
                {displayedPhotos.map((photo, index) => (
                  <button
                    key={photo.id}
                    type="button"
                    className="photo-tile"
                    onClick={() => setLightboxIndex(index)}
                  >
                    <AuthImage src={photo.thumbnailUrl} publicSrc alt={photo.originalFilename} />
                    {typeof photo.matchScore === "number" && isFiltered && (
                      <span className="score-badge">{Math.round(photo.matchScore * 100)}%</span>
                    )}
                  </button>
                ))}
              </div>
            )}
          </>
        )}
      </main>

      {lightboxIndex >= 0 && (
        <Lightbox
          photos={displayedPhotos}
          index={lightboxIndex}
          publicSrc
          onChangeIndex={setLightboxIndex}
          onClose={() => setLightboxIndex(-1)}
        />
      )}
    </div>
  );
}
