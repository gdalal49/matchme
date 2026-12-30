import { useEffect } from "react";
import AuthImage from "./AuthImage.jsx";
import { ChevronLeftIcon, ChevronRightIcon, CloseIcon, TrashIcon } from "./Icons.jsx";

export default function Lightbox({ photos, index, publicSrc = false, onChangeIndex, onClose, onDelete }) {
  const photo = photos[index];

  useEffect(() => {
    function onKey(e) {
      if (e.key === "Escape") onClose();
      if (e.key === "ArrowLeft" && index > 0) onChangeIndex(index - 1);
      if (e.key === "ArrowRight" && index < photos.length - 1) onChangeIndex(index + 1);
    }
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [index, photos.length, onChangeIndex, onClose]);

  if (!photo) return null;

  return (
    <div className="lightbox" role="dialog" aria-modal="true" onClick={onClose}>
      <div className="lightbox-bar" onClick={(e) => e.stopPropagation()}>
        <div style={{ display: "flex", alignItems: "center", gap: 10, minWidth: 0 }}>
          <span style={{ fontWeight: 500, overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" }}>
            {photo.originalFilename}
          </span>
          {typeof photo.matchScore === "number" && (
            <span className="pill" style={{ background: "rgba(255,255,255,0.16)", color: "#fff" }}>
              {Math.round(photo.matchScore * 100)}% match
            </span>
          )}
        </div>
        <div style={{ display: "flex", alignItems: "center", gap: 8 }}>
          {onDelete && (
            <button type="button" className="btn btn-sm" onClick={() => onDelete(photo.id)}>
              <TrashIcon size={14} />
              Delete
            </button>
          )}
          <button type="button" className="btn btn-sm" onClick={onClose} aria-label="Close">
            <CloseIcon />
          </button>
        </div>
      </div>

      <div className="lightbox-stage" onClick={(e) => e.stopPropagation()}>
        {index > 0 && (
          <button
            type="button"
            className="lightbox-nav prev"
            onClick={() => onChangeIndex(index - 1)}
            aria-label="Previous photo"
          >
            <ChevronLeftIcon />
          </button>
        )}

        <AuthImage src={photo.fileUrl} publicSrc={publicSrc} alt={photo.originalFilename} />

        {index < photos.length - 1 && (
          <button
            type="button"
            className="lightbox-nav next"
            onClick={() => onChangeIndex(index + 1)}
            aria-label="Next photo"
          >
            <ChevronRightIcon />
          </button>
        )}
      </div>
    </div>
  );
}
