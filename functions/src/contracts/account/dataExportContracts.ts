/**
 * `dataExportRequests/{requestId}` document shape and request/response
 * contracts for the Account/Privacy chunk's data-export Cloud Functions.
 * Field names/types are locked to what
 * `app/src/main/java/com/localbuzz/app/data/dto/DataExportRequestDto.kt`
 * reads (Firestore's `DocumentSnapshot.toObject()` ignores unknown fields,
 * so nothing here can break that read path).
 */
import type { Timestamp } from "firebase-admin/firestore";

export const DATA_EXPORT_SCHEMA_VERSION = 1;

export const DATA_EXPORT_STATUSES = [
  "requested",
  "processing",
  "ready",
  "failed",
  "expired",
  "downloaded",
] as const;
export type DataExportStatus = (typeof DATA_EXPORT_STATUSES)[number];

export interface DataExportRequestDoc {
  uid: string;
  schemaVersion: number;
  status: DataExportStatus;
  downloadUrl: string | null;
  failureReason: string | null;
  requestedAt: Timestamp;
  processedAt: Timestamp | null;
  expiresAt: Timestamp | null;
}

/** Deterministic Storage object name within `exports/{uid}/{requestId}/` —
 * lets the download callable resolve the object without persisting a path
 * string on the request document. */
export const DATA_EXPORT_FILE_NAME = "data-export.json";

export function dataExportStoragePath(uid: string, requestId: string): string {
  return `exports/${uid}/${requestId}/${DATA_EXPORT_FILE_NAME}`;
}

/** How long a ready export stays downloadable before `expireDataExports`
 * removes the Storage file and flips the request to `expired`. */
export const DATA_EXPORT_RETENTION_DAYS = 7;

/** How long a single `createDataExportDownload` signed URL stays valid. */
export const DATA_EXPORT_DOWNLOAD_URL_TTL_MINUTES = 15;

/** Minimum gap between two export requests from the same uid — a coarse
 * per-user rate limit distinct from `recordEngagement`'s per-minute one,
 * since export generation is comparatively expensive. */
export const DATA_EXPORT_MIN_INTERVAL_HOURS = 24;

export interface CreateDataExportDownloadRequest {
  requestId: string;
}

export interface CreateDataExportDownloadResponse {
  readonly downloadUrl: string;
  readonly expiresAt: string;
}

export interface DeleteDataExportRequest {
  requestId: string;
}
