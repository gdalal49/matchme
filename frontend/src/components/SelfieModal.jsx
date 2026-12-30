import { useRef, useState } from "react";
import { api } from "../api.js";
import { ACCEPTED_IMAGE_TYPES, prepareImageForUpload } from "../imageUtils.js";
import AuthImage from "./AuthImage.jsx";
import CameraCapture from "./CameraCapture.jsx";
import { CameraIcon, CloseIcon, UploadIcon, UserIcon } from "./Icons.jsx";

export default function SelfieModal({ user, onClose, onSaved }) {
  const [mode, setMode] = useState("preview"); // "preview" | "camera"
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState("");
  const [note, setNote] = useState("");
  const [version, setVersion] = useState(Date.now());
  const fileRef = useRef(null);

  async function submitSelfieFile(file) {
    setUploading(true);
    setError("");
    setNote("");
    try {
      const updated = await api.uploadSelfie(file);
      setVersion(Date.now());
      onSaved(updated);
      setMode("preview");
      setNote(
        updated.hasSelfieEmbedding
          ? "Selfie saved and face reference is ready."
          : "Selfie saved. Face indexing will be ready once the AI service is running."
      );
    } catch (err) {
      setError(err.message);
      setMode("preview");
    } finally {
      setUploading(false);
    }
  }

  async function handleFile(e) {
    const file = e.target.files?.[0];
    if (!file) return;
    setUploading(true);
    setError("");
    setNote("");
    try {
      const normalized = await prepareImageForUpload(file);
      await submitSelfieFile(normalized);
    } catch (err) {
      setError(err.message);
      setUploading(false);
    } finally {
      e.target.value = "";
    }
  }

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-card" onClick={(e) => e.stopPropagation()}>
        <div className="modal-head">
          <h2>Reference selfie</h2>
          <button type="button" className="btn btn-ghost btn-sm" onClick={onClose} aria-label="Close">
            <CloseIcon />
          </button>
        </div>

        {mode === "camera" ? (
          <CameraCapture
            saving={uploading}
            onCapture={submitSelfieFile}
            onCancel={() => setMode("preview")}
          />
        ) : (
          <>
            <div className="selfie-preview">
              {user.hasSelfie ? (
                <AuthImage src={`/api/auth/me/selfie?v=${version}`} alt="Your reference selfie" />
              ) : (
                <UserIcon size={40} />
              )}
            </div>

            <p style={{ margin: 0, textAlign: "center", color: "var(--muted)", fontSize: 13.5 }}>
              Take a live photo or upload a clear picture of your face so "Find me" works across
              all your trips.
            </p>

            {error && <div className="notice notice-error">{error}</div>}
            {note && <div className="notice notice-info">{note}</div>}

            <input
              ref={fileRef}
              type="file"
              accept={ACCEPTED_IMAGE_TYPES}
              hidden
              onChange={handleFile}
            />

            <div className="selfie-action-row">
              <button
                type="button"
                className="btn btn-primary"
                disabled={uploading}
                onClick={() => {
                  setError("");
                  setNote("");
                  setMode("camera");
                }}
              >
                <CameraIcon />
                Take live photo
              </button>
              <button
                type="button"
                className="btn"
                disabled={uploading}
                onClick={() => fileRef.current?.click()}
              >
                <UploadIcon />
                {uploading ? "Uploading..." : user.hasSelfie ? "Replace file" : "Upload file"}
              </button>
            </div>

            <div className="modal-actions">
              <button type="button" className="btn btn-ghost" onClick={onClose}>
                {note ? "Done" : "Close"}
              </button>
            </div>
          </>
        )}
      </div>
    </div>
  );
}
