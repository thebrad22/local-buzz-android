/**
 * Generates a fresh, short-lived signed download URL for a `ready` export —
 * called on-demand (each time the user taps "Download"), not persisted, so
 * `dataExportRequests.downloadUrl` stays `null` in Firestore (the chunk
 * spec's "short-lived signed URL" requirement wouldn't hold for a URL
 * stored indefinitely). Owner-only: verifies `request.auth.uid` matches the
 * request document's `uid` before ever touching Storage. **Not deployed in
 * this environment** (Spark plan).
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions/v2";
import { environment } from "../../config/environment";
import { firestore, storage } from "../../config/firebaseAdmin";
import {
  DATA_EXPORT_DOWNLOAD_URL_TTL_MINUTES,
  dataExportStoragePath,
  type CreateDataExportDownloadRequest,
  type CreateDataExportDownloadResponse,
  type DataExportRequestDoc,
} from "../../contracts/account/dataExportContracts";

export class CreateDataExportDownloadNotFoundError extends Error {}
export class CreateDataExportDownloadNotReadyError extends Error {}
export class CreateDataExportDownloadForbiddenError extends Error {}

export async function createDataExportDownloadHandler(
  uid: string,
  requestId: string,
): Promise<CreateDataExportDownloadResponse> {
  const snap = await firestore.collection("dataExportRequests").doc(requestId).get();
  if (!snap.exists) {
    throw new CreateDataExportDownloadNotFoundError("Export request not found.");
  }
  const data = snap.data() as DataExportRequestDoc;
  if (data.uid !== uid) {
    throw new CreateDataExportDownloadForbiddenError("This export does not belong to you.");
  }
  if (data.status !== "ready") {
    throw new CreateDataExportDownloadNotReadyError("This export isn't ready yet.");
  }

  const expiresAtMs = Date.now() + DATA_EXPORT_DOWNLOAD_URL_TTL_MINUTES * 60 * 1000;
  const [downloadUrl] = await storage
    .bucket()
    .file(dataExportStoragePath(uid, requestId))
    .getSignedUrl({ action: "read", expires: expiresAtMs });

  return { downloadUrl, expiresAt: new Date(expiresAtMs).toISOString() };
}

export const createDataExportDownload = onCall(
  { enforceAppCheck: environment.enforceAppCheck },
  async (request: CallableRequest<CreateDataExportDownloadRequest>): Promise<CreateDataExportDownloadResponse> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }
    const requestId = request.data?.requestId;
    if (!requestId || typeof requestId !== "string") {
      throw new HttpsError("invalid-argument", "requestId is required.");
    }
    try {
      return await createDataExportDownloadHandler(request.auth.uid, requestId);
    } catch (error) {
      if (error instanceof CreateDataExportDownloadNotFoundError) {
        throw new HttpsError("not-found", error.message);
      }
      if (error instanceof CreateDataExportDownloadForbiddenError) {
        throw new HttpsError("permission-denied", error.message);
      }
      if (error instanceof CreateDataExportDownloadNotReadyError) {
        throw new HttpsError("failed-precondition", error.message);
      }
      logger.error("createDataExportDownload failed", { message: error instanceof Error ? error.message : "unknown error" });
      throw new HttpsError("internal", "Couldn't generate a download link.");
    }
  },
);
