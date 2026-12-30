// Client-side image normalization before upload.
// Converts iPhone HEIC/HEIF images to universal JPEG using a lazy-loaded libheif decoder
// so every browser (Chrome, Firefox, Safari, Edge) and the Java backend handle them seamlessly.

const HEIC_EXT_RE = /\.(heic|heif)$/i;
const HEIC_MIME_RE = /^image\/(heic|heif)(-sequence)?$/i;

export const ACCEPTED_IMAGE_TYPES =
  "image/jpeg,image/png,image/webp,image/heic,image/heif,.heic,.heif";

function looksLikeHeic(file) {
  if (!file) return false;
  if (HEIC_MIME_RE.test(file.type || "")) return true;
  if (HEIC_EXT_RE.test(file.name || "")) return true;
  return false;
}

function toJpgFilename(name) {
  if (!name) return "photo.jpg";
  if (HEIC_EXT_RE.test(name)) {
    return name.replace(HEIC_EXT_RE, ".jpg");
  }
  return `${name}.jpg`;
}

export async function prepareImageForUpload(file) {
  if (!file) return file;

  let shouldConvert = looksLikeHeic(file);
  let heicModule = null;

  // Some browsers leave file.type empty for HEIC files without standard extensions.
  if (!shouldConvert && (!file.type || file.type === "application/octet-stream")) {
    heicModule = await import("heic-to");
    try {
      shouldConvert = await heicModule.isHeic(file);
    } catch {
      shouldConvert = false;
    }
  }

  if (!shouldConvert) {
    return file;
  }

  if (!heicModule) {
    heicModule = await import("heic-to");
  }

  try {
    const jpegBlob = await heicModule.heicTo({
      blob: file,
      type: "image/jpeg",
      quality: 0.9,
    });
    return new File([jpegBlob], toJpgFilename(file.name), {
      type: "image/jpeg",
      lastModified: file.lastModified || Date.now(),
    });
  } catch {
    throw new Error(`Could not convert HEIC image "${file.name}". Try exporting it as JPEG.`);
  }
}

export async function prepareImagesForUpload(files, onProgress) {
  const prepared = [];
  const failed = [];

  for (let i = 0; i < files.length; i += 1) {
    const file = files[i];
    if (onProgress && looksLikeHeic(file)) {
      onProgress(`Converting HEIC photo ${i + 1} of ${files.length}...`);
    }
    try {
      const normalized = await prepareImageForUpload(file);
      prepared.push(normalized);
    } catch (err) {
      failed.push({ filename: file.name || "unknown", reason: err.message });
    }
  }

  return { prepared, failed };
}
