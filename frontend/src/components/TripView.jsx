import { useCallback, useEffect, useRef, useState } from "react";
import { api } from "../api.js";
import {
  ACCEPTED_IMAGE_TYPES,
  prepareImageForUpload,
  prepareImagesForUpload,
} from "../imageUtils.js";
import AuthImage from "./AuthImage.jsx";
import {
  ArrowLeftIcon,
  SearchIcon,
  ShareIcon,
  TrashIcon,
  UploadIcon,
  UserIcon,
} from "./Icons.jsx";
import Lightbox from "./Lightbox.jsx";
import ShareModal from "./ShareModal.jsx";

export default function TripView({ tripId, user, onBack, onUserChanged, onOpenSelfie }) {
  const [trip, setTrip] = useState(null);
  const [photos, setPhotos] = useState([]);
  const [statusCounts, setStatusCounts] = useState({});
  const [people, setPeople] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [info, setInfo] = useState("");

  // Upload state
  const [uploading, setUploading] = useState(false);
  const [dragging, setDragging] = useState(false);
  const fileInputRef = useRef(null);
  const selfieSearchRef = useRef(null);

  // Filter / search state
  const [textQuery, setTextQuery] = useState("");
  const [useMySelfie, setUseMySelfie] = useState(false);
  const [selectedClusterId, setSelectedClusterId] = useState(null);
  const [adHocSelfie, setAdHocSelfie] = useState(null);
  const [searchResults, setSearchResults] = useState(null);
  const [searching, setSearching] = useState(false);

  // Overlays
  const [showShare, setShowShare] = useState(false);
  const [lightboxIndex, setLightboxIndex] = useState(-1);

  const loadAll = useCallback(async () => {
    try {
      const [tripData, photoPage, peopleData] = await Promise.all([
        api.getTrip(tripId),
        api.listPhotos(tripId, 0, 80),
        api.listPeople(tripId),
      ]);
      setTrip(tripData);
      setPhotos(photoPage.photos);
      setStatusCounts(photoPage.indexStatusCounts || {});
      setPeople(peopleData);
      setError("");
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [tripId]);

  useEffect(() => {
    setLoading(true);
    loadAll();
  }, [loadAll]);

  // Poll gently while photos are still indexing.
  const activeIndexing = (statusCounts.PENDING || 0) + (statusCounts.PROCESSING || 0);
  useEffect(() => {
    if (activeIndexing === 0) return undefined;
    const timer = setInterval(() => {
      loadAll();
    }, 3000);
    return () => clearInterval(timer);
  }, [activeIndexing, loadAll]);

  async function runSearch(overrides = {}) {
    const nextText = overrides.text !== undefined ? overrides.text : textQuery;
    const nextMe = overrides.useMySelfie !== undefined ? overrides.useMySelfie : useMySelfie;
    const nextCluster =
      overrides.clusterId !== undefined ? overrides.clusterId : selectedClusterId;
    const nextAdHoc = overrides.adHocSelfie !== undefined ? overrides.adHocSelfie : adHocSelfie;

    const hasAnyFilter = Boolean(nextText.trim() || nextMe || nextCluster || nextAdHoc);
    if (!hasAnyFilter) {
      setSearchResults(null);
      return;
    }

    setSearching(true);
    setError("");
    try {
      const res = nextAdHoc
        ? await api.searchTripWithSelfie(tripId, nextAdHoc, nextText)
        : await api.searchTrip(tripId, {
            text: nextText.trim() || null,
            useMySelfie: nextMe,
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
    setUseMySelfie(false);
    setSelectedClusterId(null);
    setAdHocSelfie(null);
    setSearchResults(null);
    setError("");
  }

  function toggleMySelfie() {
    if (!user.hasSelfieEmbedding) {
      onOpenSelfie();
      return;
    }
    const next = !useMySelfie;
    setUseMySelfie(next);
    setSelectedClusterId(null);
    setAdHocSelfie(null);
    runSearch({ useMySelfie: next, clusterId: null, adHocSelfie: null });
  }

  function toggleCluster(clusterId) {
    const next = selectedClusterId === clusterId ? null : clusterId;
    setSelectedClusterId(next);
    setUseMySelfie(false);
    setAdHocSelfie(null);
    runSearch({ clusterId: next, useMySelfie: false, adHocSelfie: null });
  }

  async function handleFiles(fileList) {
    const files = Array.from(fileList || []);
    if (files.length === 0) return;

    setUploading(true);
    setError("");
    setInfo("");
    try {
      const { prepared, failed: convertFailed } = await prepareImagesForUpload(files, setInfo);
      if (prepared.length === 0) {
        setInfo("");
        setError(convertFailed[0]?.reason || "No supported images were selected.");
        return;
      }

      setInfo(`Uploading ${prepared.length} photo(s)...`);
      const res = await api.uploadPhotos(tripId, prepared);
      const totalFailed = (res.failed?.length || 0) + convertFailed.length;
      const firstReason = res.failed?.[0]?.reason || convertFailed[0]?.reason;
      const msg =
        totalFailed > 0
          ? `Uploaded ${res.uploaded.length} photo(s); ${totalFailed} skipped (${firstReason}).`
          : `Uploaded ${res.uploaded.length} photo(s). Indexing started in the background.`;
      setInfo(msg);
      await loadAll();
      const freshUser = await api.me();
      onUserChanged(freshUser);
    } catch (err) {
      setInfo("");
      setError(err.message);
    } finally {
      setUploading(false);
      if (fileInputRef.current) fileInputRef.current.value = "";
    }
  }

  async function handleReindex() {
    setError("");
    try {
      const res = await api.reindexTrip(tripId);
      setInfo(`Queued ${res.queued} photo(s) for indexing.`);
      await loadAll();
    } catch (err) {
      setError(err.message);
    }
  }

  async function handleDeletePhoto(photoId) {
    if (!window.confirm("Delete this photo and reclaim its storage?")) return;
    try {
      await api.deletePhoto(tripId, photoId);
      setLightboxIndex(-1);
      setSearchResults((prev) => (prev ? prev.filter((p) => p.id !== photoId) : null));
      await loadAll();
      const freshUser = await api.me();
      onUserChanged(freshUser);
    } catch (err) {
      setError(err.message);
    }
  }

  async function handleDeleteTrip() {
    if (!window.confirm(`Delete "${trip?.name}" and all photos inside it?`)) return;
    try {
      await api.deleteTrip(tripId);
      const freshUser = await api.me();
      onUserChanged(freshUser);
      onBack();
    } catch (err) {
      setError(err.message);
    }
  }

  const displayedPhotos = searchResults !== null ? searchResults : photos;
  const failedCount = statusCounts.FAILED || 0;
  const pendingCount = (statusCounts.PENDING || 0) + (statusCounts.PROCESSING || 0);
  const isFiltered = searchResults !== null;

  if (loading && !trip) {
    return (
      <main className="page-main">
        <p style={{ color: "var(--muted)" }}>Loading trip...</p>
      </main>
    );
  }

  return (
    <main
      className="page-main"
      onDragOver={(e) => {
        e.preventDefault();
        setDragging(true);
      }}
      onDragLeave={() => setDragging(false)}
      onDrop={(e) => {
        e.preventDefault();
        setDragging(false);
        handleFiles(e.dataTransfer.files);
      }}
    >
      <div className="trip-head">
        <div>
          <button
            type="button"
            className="btn btn-ghost btn-sm"
            style={{ marginBottom: 8, paddingLeft: 0 }}
            onClick={onBack}
          >
            <ArrowLeftIcon />
            Back to trips
          </button>
          <div className="trip-title-row">
            <h1>{trip?.name}</h1>
            {trip?.shared && <span className="pill pill-accent">Shared</span>}
          </div>
          {trip?.description && (
            <p style={{ margin: "4px 0 0", color: "var(--muted)" }}>{trip.description}</p>
          )}
        </div>

        <div className="trip-actions">
          <input
            ref={fileInputRef}
            type="file"
            accept={ACCEPTED_IMAGE_TYPES}
            multiple
            hidden
            onChange={(e) => handleFiles(e.target.files)}
          />
          <button type="button" className="btn" onClick={() => setShowShare(true)}>
            <ShareIcon />
            Share
          </button>
          <button
            type="button"
            className="btn btn-primary"
            disabled={uploading}
            onClick={() => fileInputRef.current?.click()}
          >
            <UploadIcon />
            {uploading ? "Uploading..." : "Upload photos"}
          </button>
          <button
            type="button"
            className="btn btn-danger btn-sm"
            onClick={handleDeleteTrip}
            title="Delete trip"
            aria-label="Delete trip"
          >
            <TrashIcon />
          </button>
        </div>
      </div>

      {error && (
        <div className="notice notice-error" style={{ marginBottom: 14 }}>
          <span>{error}</span>
          <button type="button" className="link-btn" onClick={() => setError("")}>
            Dismiss
          </button>
        </div>
      )}

      {info && (
        <div className="notice notice-info" style={{ marginBottom: 14 }}>
          <span>{info}</span>
          <button type="button" className="link-btn" onClick={() => setInfo("")}>
            Dismiss
          </button>
        </div>
      )}

      {(pendingCount > 0 || failedCount > 0) && (
        <div className="notice notice-neutral" style={{ marginBottom: 14 }}>
          <span>
            {pendingCount > 0 && `Indexing ${pendingCount} photo(s) in background. `}
            {failedCount > 0 && `${failedCount} photo(s) could not be indexed yet.`}
          </span>
          {failedCount > 0 && (
            <button type="button" className="btn btn-sm" onClick={handleReindex}>
              Retry indexing
            </button>
          )}
        </div>
      )}

      <section className="search-panel" aria-label="Search and filters">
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
              type="text"
              value={textQuery}
              onChange={(e) => setTextQuery(e.target.value)}
              placeholder='Search by scene, like "sunset", "beach", or "cars"'
            />
          </div>

          <button
            type="button"
            className={`btn ${useMySelfie ? "btn-chip-active" : ""}`}
            onClick={toggleMySelfie}
          >
            <UserIcon />
            Find me
          </button>

          <input
            ref={selfieSearchRef}
            type="file"
            accept={ACCEPTED_IMAGE_TYPES}
            hidden
            onChange={async (e) => {
              const raw = e.target.files?.[0];
              e.target.value = "";
              if (!raw) return;
              try {
                const f = await prepareImageForUpload(raw);
                setAdHocSelfie(f);
                setUseMySelfie(false);
                setSelectedClusterId(null);
                runSearch({ adHocSelfie: f, useMySelfie: false, clusterId: null });
              } catch (err) {
                setError(err.message);
              }
            }}
          />
          <button
            type="button"
            className={`btn ${adHocSelfie ? "btn-chip-active" : ""}`}
            onClick={() => selfieSearchRef.current?.click()}
          >
            Match selfie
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
                className={`person-tile ${selectedClusterId === person.clusterId ? "active" : ""}`}
                onClick={() => toggleCluster(person.clusterId)}
                title={`${person.faceCount} detected face(s)`}
              >
                <AuthImage src={person.thumbnailUrl} alt="Detected person" />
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
            : `${photos.length} photo(s) in this trip`}
        </span>
        {isFiltered && (
          <button type="button" className="link-btn" onClick={clearFilters}>
            Clear filters
          </button>
        )}
      </div>

      {displayedPhotos.length === 0 ? (
        <div className={`empty-box ${dragging ? "dropzone-active" : ""}`}>
          <h2>{isFiltered ? "No matching photos" : "Drop trip photos here"}</h2>
          <p>
            {isFiltered
              ? "Try a broader prompt or pick another person above."
              : "Supports JPEG, PNG, WebP, and iPhone HEIC photos. Photos are indexed automatically after upload."}
          </p>
          {isFiltered ? (
            <button type="button" className="btn" onClick={clearFilters}>
              Show all photos
            </button>
          ) : (
            <button
              type="button"
              className="btn btn-primary"
              onClick={() => fileInputRef.current?.click()}
            >
              <UploadIcon />
              Choose photos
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
              <AuthImage src={photo.thumbnailUrl} alt={photo.originalFilename} />
              {(photo.indexStatus === "PENDING" || photo.indexStatus === "PROCESSING") && (
                <span className="status-badge">Indexing</span>
              )}
              {photo.indexStatus === "FAILED" && (
                <span className="status-badge failed">Retry needed</span>
              )}
              {typeof photo.matchScore === "number" && isFiltered && (
                <span className="score-badge">{Math.round(photo.matchScore * 100)}%</span>
              )}
              <span className="photo-overlay">
                <span style={{ overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" }}>
                  {photo.originalFilename}
                </span>
              </span>
            </button>
          ))}
        </div>
      )}

      {showShare && (
        <ShareModal
          trip={trip}
          onClose={() => setShowShare(false)}
          onUpdated={(status) =>
            setTrip((prev) => ({
              ...prev,
              shared: status.shared,
              shareToken: status.shareToken,
            }))
          }
        />
      )}

      {lightboxIndex >= 0 && (
        <Lightbox
          photos={displayedPhotos}
          index={lightboxIndex}
          onChangeIndex={setLightboxIndex}
          onClose={() => setLightboxIndex(-1)}
          onDelete={handleDeletePhoto}
        />
      )}
    </main>
  );
}
