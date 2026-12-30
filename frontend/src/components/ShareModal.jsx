import { useState } from "react";
import { api } from "../api.js";
import { CloseIcon } from "./Icons.jsx";

export default function ShareModal({ trip, onClose, onUpdated }) {
  const [saving, setSaving] = useState(false);
  const [copied, setCopied] = useState(false);
  const [error, setError] = useState("");

  const shareUrl = trip.shareToken ? `${window.location.origin}/shared/${trip.shareToken}` : "";

  async function toggle(enabled) {
    setSaving(true);
    setError("");
    try {
      const res = await api.toggleShare(trip.id, enabled);
      onUpdated(res);
    } catch (err) {
      setError(err.message);
    } finally {
      setSaving(false);
    }
  }

  async function copyLink() {
    try {
      await navigator.clipboard.writeText(shareUrl);
      setCopied(true);
      setTimeout(() => setCopied(false), 1800);
    } catch {
      setError("Could not copy automatically—select the link and copy it.");
    }
  }

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-card" onClick={(e) => e.stopPropagation()}>
        <div className="modal-head">
          <h2>Share trip</h2>
          <button type="button" className="btn btn-ghost btn-sm" onClick={onClose} aria-label="Close">
            <CloseIcon />
          </button>
        </div>

        <p style={{ margin: 0, color: "var(--muted)", fontSize: 13.5 }}>
          Anyone with the link can browse and filter this trip with a face or text search. Only you
          can upload or delete photos.
        </p>

        {error && <div className="notice notice-error">{error}</div>}

        {trip.shared && trip.shareToken ? (
          <>
            <div className="share-link-row">
              <input className="input" readOnly value={shareUrl} onFocus={(e) => e.target.select()} />
              <button type="button" className="btn btn-primary" onClick={copyLink}>
                {copied ? "Copied" : "Copy"}
              </button>
            </div>
            <div className="modal-actions">
              <button type="button" className="btn btn-danger" disabled={saving} onClick={() => toggle(false)}>
                Turn off link
              </button>
              <button type="button" className="btn" onClick={onClose}>
                Done
              </button>
            </div>
          </>
        ) : (
          <div className="modal-actions">
            <button type="button" className="btn" onClick={onClose}>
              Cancel
            </button>
            <button type="button" className="btn btn-primary" disabled={saving} onClick={() => toggle(true)}>
              {saving ? "Enabling..." : "Create share link"}
            </button>
          </div>
        )}
      </div>
    </div>
  );
}
