/**
 * Owner-initiated deletion of a completed export — the client's "Delete"
 * action in the export history list. Routed through a callable since
 * `firestore.rules` denies client `delete` on `dataExportRequests/{id}`
 * outright. **Not deployed in this environment** (Spark plan).
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions/v2";
import { firestore, storage } from "../../config/firebaseAdmin";
import { environment } from "../../config/environment";
import { dataExportStoragePath, type DataExportRequestDoc } from "../../contracts/account/dataExportContracts";
import type { DeleteDataExportRequest } from "../../contracts/account/dataExportContracts";

export class DeleteDataExportNotFoundError extends Error {}
export class DeleteDataExportForbiddenError extends Error {}

export async function deleteDataExportHandler(uid: string, requestId: string): Promise<void> {
  const ref = firestore.collection("dataExportRequests").doc(requestId);
  const snap = await ref.get();
  if (!snap.exists) {
    throw new DeleteDataExportNotFoundError("Export request not found.");
  }
  const data = snap.data() as DataExportRequestDoc;
  if (data.uid !== uid) {
    throw new DeleteDataExportForbiddenError("This export does not belong to you.");
  }

  await storage.bucket().file(dataExportStoragePath(uid, requestId)).delete({ ignoreNotFound: true });
  await ref.delete();
}

export const deleteDataExport = onCall(
  { enforceAppCheck: environment.enforceAppCheck },
  async (request: CallableRequest<DeleteDataExportRequest>) => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }
    const requestId = request.data?.requestId;
    if (!requestId || typeof requestId !== "string") {
      throw new HttpsError("invalid-argument", "requestId is required.");
    }
    try {
      await deleteDataExportHandler(request.auth.uid, requestId);
      return { deleted: true };
    } catch (error) {
      if (error instanceof DeleteDataExportNotFoundError) {
        throw new HttpsError("not-found", error.message);
      }
      if (error instanceof DeleteDataExportForbiddenError) {
        throw new HttpsError("permission-denied", error.message);
      }
      logger.error("deleteDataExport failed", { message: error instanceof Error ? error.message : "unknown error" });
      throw new HttpsError("internal", "Couldn't delete this export.");
    }
  },
);
