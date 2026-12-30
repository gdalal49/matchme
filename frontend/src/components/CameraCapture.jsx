import { useEffect, useRef, useState } from "react";
import { CameraIcon } from "./Icons.jsx";

/**
 * Reusable live webcam selfie capture component.
 * Handles React StrictMode double-mounts safely and stops media tracks on close/cancel/capture.
 */
export default function CameraCapture({ onCapture, onCancel, saving = false }) {
  const videoRef = useRef(null);
  const streamRef = useRef(null);
  const mountedRef = useRef(true);
  const requestIdRef = useRef(0);

  const [ready, setReady] = useState(false);
  const [error, setError] = useState("");
  const [previewUrl, setPreviewUrl] = useState(null);
  const [capturedFile, setCapturedFile] = useState(null);

  function stopCamera() {
    requestIdRef.current += 1;
    if (streamRef.current) {
      streamRef.current.getTracks().forEach((track) => track.stop());
      streamRef.current = null;
    }
    if (videoRef.current) {
      videoRef.current.srcObject = null;
    }
    if (mountedRef.current) {
      setReady(false);
    }
  }

  async function requestCameraStream() {
    try {
      return await navigator.mediaDevices.getUserMedia({
        video: { facingMode: "user", width: { ideal: 640 }, height: { ideal: 480 } },
        audio: false,
      });
    } catch (err) {
      // Some laptop / virtual webcams reject facingMode or resolution hints.
      if (err?.name === "OverconstrainedError" || err?.name === "ConstraintNotSatisfiedError") {
        return navigator.mediaDevices.getUserMedia({ video: true, audio: false });
      }
      throw err;
    }
  }

  async function startCamera() {
    stopCamera();
    const myRequestId = requestIdRef.current;

    setError("");
    setReady(false);

    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
      setError("Camera access is not available in this browser or context. Use localhost/HTTPS or upload a photo instead.");
      return;
    }

    try {
      const stream = await requestCameraStream();

      // If unmounted or restarted while awaiting permission, release this stream immediately.
      if (!mountedRef.current || requestIdRef.current !== myRequestId) {
        stream.getTracks().forEach((track) => track.stop());
        return;
      }

      streamRef.current = stream;
      const video = videoRef.current;
      if (!video) {
        stream.getTracks().forEach((track) => track.stop());
        return;
      }

      video.srcObject = stream;
      try {
        await video.play();
      } catch (playErr) {
        // Ignore AbortError caused by StrictMode remounts or rapid cancel/retake.
        if (playErr?.name === "AbortError") {
          return;
        }
        throw playErr;
      }

      if (mountedRef.current && requestIdRef.current === myRequestId) {
        setReady(true);
      }
    } catch (err) {
      if (!mountedRef.current || requestIdRef.current !== myRequestId) {
        return;
      }
      if (err?.name === "AbortError") {
        return;
      }
      if (err?.name === "NotAllowedError" || err?.name === "PermissionDeniedError") {
        setError("Camera permission was denied. Allow camera access in your browser address bar, or upload a photo instead.");
      } else if (err?.name === "NotFoundError" || err?.name === "DevicesNotFoundError") {
        setError("No camera was found on this device. Upload a photo instead.");
      } else if (err?.name === "NotReadableError" || err?.name === "TrackStartError") {
        setError("Camera is in use by another app. Close it and click Retry.");
      } else if (err?.name === "SecurityError") {
        setError("Camera is blocked in this context. Open the app via localhost/HTTPS or upload a photo instead.");
      } else {
        const detail = err?.name ? ` (${err.name}${err?.message ? `: ${err.message}` : ""})` : "";
        setError(`Could not start the camera${detail}. Upload a photo instead.`);
      }
    }
  }

  useEffect(() => {
    mountedRef.current = true;
    startCamera();
    return () => {
      mountedRef.current = false;
      stopCamera();
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    return () => {
      if (previewUrl) URL.revokeObjectURL(previewUrl);
    };
  }, [previewUrl]);

  function handleSnap() {
    const video = videoRef.current;
    if (!video || !video.videoWidth || !video.videoHeight) return;

    const canvas = document.createElement("canvas");
    canvas.width = video.videoWidth;
    canvas.height = video.videoHeight;
    const ctx = canvas.getContext("2d");

    // Mirror horizontally to match the live selfie preview.
    ctx.translate(canvas.width, 0);
    ctx.scale(-1, 1);
    ctx.drawImage(video, 0, 0, canvas.width, canvas.height);

    canvas.toBlob(
      (blob) => {
        if (!blob) {
          setError("Could not capture image. Please try again.");
          return;
        }
        const file = new File([blob], "selfie.jpg", { type: "image/jpeg" });
        const url = URL.createObjectURL(blob);
        setCapturedFile(file);
        setPreviewUrl(url);
        stopCamera();
      },
      "image/jpeg",
      0.92
    );
  }

  function handleRetake() {
    if (previewUrl) URL.revokeObjectURL(previewUrl);
    setPreviewUrl(null);
    setCapturedFile(null);
    startCamera();
  }

  return (
    <div className="camera-capture">
      <div className="camera-frame">
        {previewUrl ? (
          <img src={previewUrl} alt="Captured selfie preview" className="camera-media" />
        ) : (
          <video ref={videoRef} playsInline muted autoPlay className="camera-media camera-mirror" />
        )}
        {!ready && !previewUrl && !error && (
          <span className="camera-status">Starting camera...</span>
        )}
      </div>

      {error && <div className="notice notice-error">{error}</div>}

      <div className="modal-actions" style={{ justifyContent: "space-between", flexWrap: "wrap" }}>
        <button
          type="button"
          className="btn"
          disabled={saving}
          onClick={() => {
            stopCamera();
            onCancel();
          }}
        >
          Back
        </button>

        {capturedFile ? (
          <div style={{ display: "flex", gap: 8 }}>
            <button type="button" className="btn" disabled={saving} onClick={handleRetake}>
              Retake
            </button>
            <button
              type="button"
              className="btn btn-primary"
              disabled={saving}
              onClick={() => onCapture(capturedFile)}
            >
              {saving ? "Saving..." : "Use photo"}
            </button>
          </div>
        ) : error ? (
          <button type="button" className="btn btn-primary" onClick={startCamera}>
            Retry
          </button>
        ) : (
          <button
            type="button"
            className="btn btn-primary"
            disabled={!ready}
            onClick={handleSnap}
          >
            <CameraIcon />
            Capture photo
          </button>
        )}
      </div>
    </div>
  );
}
