// Thin REST client talking strictly to the Spring Boot API.

const TOKEN_KEY = "matchme_jwt";

export function getToken() {
  return localStorage.getItem(TOKEN_KEY);
}

export function setToken(token) {
  if (token) {
    localStorage.setItem(TOKEN_KEY, token);
  } else {
    localStorage.removeItem(TOKEN_KEY);
  }
}

export class ApiError extends Error {
  constructor(status, message, fieldErrors = {}) {
    super(message);
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}

async function request(path, options = {}) {
  const { auth = true, headers = {}, body, ...rest } = options;
  const finalHeaders = { ...headers };

  if (auth) {
    const token = getToken();
    if (token) {
      finalHeaders.Authorization = `Bearer ${token}`;
    }
  }

  let finalBody = body;
  if (body && !(body instanceof FormData) && typeof body === "object") {
    finalHeaders["Content-Type"] = "application/json";
    finalBody = JSON.stringify(body);
  }

  const res = await fetch(path, {
    ...rest,
    headers: finalHeaders,
    body: finalBody,
  });

  if (res.status === 204) {
    return null;
  }

  const text = await res.text();
  let data = null;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = null;
  }

  if (!res.ok) {
    const msg = data?.message || `Request failed (${res.status})`;
    throw new ApiError(res.status, msg, data?.fieldErrors || {});
  }

  return data;
}

export const api = {
  // Auth
  register: (payload) => request("/api/auth/register", { method: "POST", body: payload, auth: false }),
  login: (payload) => request("/api/auth/login", { method: "POST", body: payload, auth: false }),
  me: () => request("/api/auth/me"),
  uploadSelfie: (file) => {
    const form = new FormData();
    form.append("file", file);
    return request("/api/auth/me/selfie", { method: "POST", body: form });
  },

  // Trips
  listTrips: () => request("/api/trips"),
  createTrip: (payload) => request("/api/trips", { method: "POST", body: payload }),
  getTrip: (tripId) => request(`/api/trips/${tripId}`),
  updateTrip: (tripId, payload) => request(`/api/trips/${tripId}`, { method: "PATCH", body: payload }),
  deleteTrip: (tripId) => request(`/api/trips/${tripId}`, { method: "DELETE" }),
  toggleShare: (tripId, enabled) =>
    request(`/api/trips/${tripId}/share`, { method: "PATCH", body: { enabled } }),

  // Photos & Indexing
  listPhotos: (tripId, page = 0, size = 60) =>
    request(`/api/trips/${tripId}/photos?page=${page}&size=${size}`),
  uploadPhotos: (tripId, files) => {
    const form = new FormData();
    for (const file of files) {
      form.append("files", file);
    }
    return request(`/api/trips/${tripId}/photos`, { method: "POST", body: form });
  },
  deletePhoto: (tripId, photoId) =>
    request(`/api/trips/${tripId}/photos/${photoId}`, { method: "DELETE" }),
  reindexTrip: (tripId) => request(`/api/trips/${tripId}/reindex`, { method: "POST" }),

  // People & Search (owner)
  listPeople: (tripId) => request(`/api/trips/${tripId}/people`),
  searchTrip: (tripId, payload) =>
    request(`/api/trips/${tripId}/search`, { method: "POST", body: payload }),
  searchTripWithSelfie: (tripId, file, text) => {
    const form = new FormData();
    form.append("referenceImage", file);
    if (text && text.trim()) form.append("text", text.trim());
    return request(`/api/trips/${tripId}/search/selfie`, { method: "POST", body: form });
  },

  // Shared read-only endpoints (no JWT required)
  getSharedTrip: (token) => request(`/api/shared/${token}`, { auth: false }),
  listSharedPhotos: (token, page = 0, size = 60) =>
    request(`/api/shared/${token}/photos?page=${page}&size=${size}`, { auth: false }),
  listSharedPeople: (token) => request(`/api/shared/${token}/people`, { auth: false }),
  searchSharedTrip: (token, payload) =>
    request(`/api/shared/${token}/search`, { method: "POST", body: payload, auth: false }),
  searchSharedTripWithSelfie: (token, file, text) => {
    const form = new FormData();
    form.append("referenceImage", file);
    if (text && text.trim()) form.append("text", text.trim());
    return request(`/api/shared/${token}/search/selfie`, {
      method: "POST",
      body: form,
      auth: false,
    });
  },
};

export function formatBytes(bytes = 0) {
  if (bytes <= 0) return "0 MB";
  const mb = bytes / (1024 * 1024);
  if (mb >= 1024) return `${(mb / 1024).toFixed(2)} GB`;
  if (mb >= 10) return `${mb.toFixed(0)} MB`;
  return `${mb.toFixed(1)} MB`;
}
