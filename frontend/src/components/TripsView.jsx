import { useEffect, useState } from "react";
import { api } from "../api.js";
import { CloseIcon, PlusIcon, ShareIcon } from "./Icons.jsx";

export default function TripsView({ user, onOpenTrip, onOpenSelfie }) {
  const [trips, setTrips] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [showCreate, setShowCreate] = useState(false);
  const [name, setName] = useState("");
  const [description, setDescription] = useState("");
  const [creating, setCreating] = useState(false);

  async function loadTrips() {
    setLoading(true);
    setError("");
    try {
      const data = await api.listTrips();
      setTrips(data);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadTrips();
  }, []);

  async function handleCreate(e) {
    e.preventDefault();
    if (!name.trim()) return;
    setCreating(true);
    setError("");
    try {
      const created = await api.createTrip({ name: name.trim(), description: description.trim() || null });
      setName("");
      setDescription("");
      setShowCreate(false);
      onOpenTrip(created.id);
    } catch (err) {
      setError(err.message);
    } finally {
      setCreating(false);
    }
  }

  return (
    <main className="page-main">
      {!user.hasSelfie && (
        <div className="notice notice-info" style={{ marginBottom: 20 }}>
          <span>Add a reference selfie so you can filter photos of yourself with one click.</span>
          <button type="button" className="btn btn-sm btn-primary" onClick={onOpenSelfie}>
            Add selfie
          </button>
        </div>
      )}

      <div className="section-header">
        <div>
          <h1>Your trips</h1>
          <p>Organize albums by trip, then filter by people or plain text.</p>
        </div>
        <button type="button" className="btn btn-primary" onClick={() => setShowCreate(true)}>
          <PlusIcon />
          New trip
        </button>
      </div>

      {error && (
        <div className="notice notice-error" style={{ marginBottom: 16 }}>
          {error}
        </div>
      )}

      {loading ? (
        <p style={{ color: "var(--muted)" }}>Loading trips...</p>
      ) : trips.length === 0 ? (
        <div className="empty-box">
          <h2>No trips yet</h2>
          <p>Create your first trip album, upload photos, and search them by face or prompt.</p>
          <button type="button" className="btn btn-primary" onClick={() => setShowCreate(true)}>
            <PlusIcon />
            Create first trip
          </button>
        </div>
      ) : (
        <div className="trip-grid">
          {trips.map((trip) => {
            const pending =
              (trip.indexStatusCounts?.PENDING || 0) + (trip.indexStatusCounts?.PROCESSING || 0);
            const failed = trip.indexStatusCounts?.FAILED || 0;
            return (
              <button
                key={trip.id}
                type="button"
                className="trip-card"
                onClick={() => onOpenTrip(trip.id)}
              >
                <div className="trip-card-title">
                  <h2>{trip.name}</h2>
                  {trip.shared && (
                    <span className="pill pill-accent">
                      <ShareIcon size={11} /> Shared
                    </span>
                  )}
                </div>
                {trip.description && <p>{trip.description}</p>}
                <div className="trip-meta">
                  <span>
                    {trip.photoCount} {trip.photoCount === 1 ? "photo" : "photos"}
                  </span>
                  <span>
                    {pending > 0
                      ? `Indexing ${pending}`
                      : failed > 0
                      ? `${failed} need retry`
                      : "Ready"}
                  </span>
                </div>
              </button>
            );
          })}
        </div>
      )}

      {showCreate && (
        <div className="modal-backdrop" onClick={() => setShowCreate(false)}>
          <div className="modal-card" onClick={(e) => e.stopPropagation()}>
            <div className="modal-head">
              <h2>New trip</h2>
              <button
                type="button"
                className="btn btn-ghost btn-sm"
                onClick={() => setShowCreate(false)}
                aria-label="Close"
              >
                <CloseIcon />
              </button>
            </div>
            <form className="auth-form" onSubmit={handleCreate}>
              <div className="field">
                <label htmlFor="trip-name">Trip name</label>
                <input
                  id="trip-name"
                  className="input"
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  placeholder="Goa 2026"
                  required
                  autoFocus
                />
              </div>
              <div className="field">
                <label htmlFor="trip-desc">Description (optional)</label>
                <input
                  id="trip-desc"
                  className="input"
                  value={description}
                  onChange={(e) => setDescription(e.target.value)}
                  placeholder="Beach weekend with college friends"
                />
              </div>
              <div className="modal-actions">
                <button type="button" className="btn" onClick={() => setShowCreate(false)}>
                  Cancel
                </button>
                <button type="submit" className="btn btn-primary" disabled={creating}>
                  {creating ? "Creating..." : "Create trip"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </main>
  );
}
