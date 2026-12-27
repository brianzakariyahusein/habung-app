/**
 * Multipart upload limit shared by the service checks and multer interceptors.
 * Vercel Functions cap request bodies at 4.5 MB, so the default stays at 4 MB
 * (multipart boundaries and form fields need some headroom).
 */
export const DEFAULT_UPLOAD_MAX_BYTES = 4 * 1024 * 1024;

export function resolveUploadMaxBytes(): number {
  const raw = process.env.UPLOAD_MAX_BYTES;
  if (!raw) return DEFAULT_UPLOAD_MAX_BYTES;
  const parsed = Number.parseInt(raw, 10);
  return Number.isFinite(parsed) && parsed > 0 ? parsed : DEFAULT_UPLOAD_MAX_BYTES;
}
