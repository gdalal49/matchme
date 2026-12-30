import { useEffect, useState } from "react";
import { getToken } from "../api.js";

/**
 * Renders an image from an authenticated Spring Boot endpoint by fetching with the
 * Bearer JWT header (avoids exposing tokens inside URL query strings).
 * When {@code publicSrc} is true (shared trip links), renders a plain <img> directly.
 */
export default function AuthImage({ src, alt, publicSrc = false, className = "" }) {
  const [objectUrl, setObjectUrl] = useState(publicSrc ? src : null);

  useEffect(() => {
    if (publicSrc) {
      setObjectUrl(src);
      return undefined;
    }
    if (!src) {
      setObjectUrl(null);
      return undefined;
    }

    let active = true;
    let createdUrl = null;
    const controller = new AbortController();

    fetch(src, {
      headers: { Authorization: `Bearer ${getToken()}` },
      signal: controller.signal,
    })
      .then((res) => (res.ok ? res.blob() : null))
      .then((blob) => {
        if (!active || !blob) return;
        createdUrl = URL.createObjectURL(blob);
        setObjectUrl(createdUrl);
      })
      .catch(() => {
        if (active) setObjectUrl(null);
      });

    return () => {
      active = false;
      controller.abort();
      if (createdUrl) URL.revokeObjectURL(createdUrl);
    };
  }, [src, publicSrc]);

  if (!objectUrl) {
    return null;
  }
  return <img src={objectUrl} alt={alt} className={className} loading="lazy" />;
}
