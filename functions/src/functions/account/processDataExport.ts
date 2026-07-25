/**
 * Firestore-triggered processor: the moment a `dataExportRequests/{requestId}`
 * document is created (by `requestDataExport`), builds the export payload
 * and writes it to Storage. **Not deployed in this environment** (Spark
 * plan — see `provisionUserProfile.ts`). Idempotent: re-invocation (e.g. a
 * retried trigger delivery) on a request that's already past `requested` is
 * a safe no-op, checked via a transaction before any work starts.
 */
import { onDocumentCreated } from "firebase-functions/v2/firestore";
import { logger } from "firebase-functions/v2";
import { FieldValue } from "firebase-admin/firestore";
import { firestore, storage } from "../../config/firebaseAdmin";
import { buildDataExportPayload } from "../../services/account/dataExportService";
import {
  DATA_EXPORT_RETENTION_DAYS,
  dataExportStoragePath,
  type DataExportRequestDoc,
} from "../../contracts/account/dataExportContracts";

export async function processDataExportHandler(requestId: string): Promise<void> {
  const requestRef = firestore.collection("dataExportRequests").doc(requestId);

  const claimed = await firestore.runTransaction(async (tx) => {
    const snap = await tx.get(requestRef);
    if (!snap.exists) return false;
    const data = snap.data() as DataExportRequestDoc;
    if (data.status !== "requested") return false;
    tx.update(requestRef, { status: "processing" });
    return true;
  });
  if (!claimed) {
    logger.info("processDataExport: request already processed or missing", { requestId });
    return;
  }

  const snap = await requestRef.get();
  const uid = (snap.data() as DataExportRequestDoc).uid;

  try {
    const payload = await buildDataExportPayload(uid);
    const path = dataExportStoragePath(uid, requestId);
    const file = storage.bucket().file(path);
    await file.save(Buffer.from(JSON.stringify(payload, null, 2)), {
      contentType: "application/json",
      metadata: { metadata: { uid, requestId } },
    });

    const expiresAt = new Date(Date.now() + DATA_EXPORT_RETENTION_DAYS * 24 * 60 * 60 * 1000);
    await requestRef.update({
      status: "ready",
      processedAt: FieldValue.serverTimestamp(),
      expiresAt,
    });
    logger.info("processDataExport succeeded", { requestId, uid });
  } catch (error) {
    logger.error("processDataExport failed", {
      requestId,
      uid,
      message: error instanceof Error ? error.message : "unknown error",
    });
    await requestRef.update({
      status: "failed",
      processedAt: FieldValue.serverTimestamp(),
      failureReason: "Export generation failed.",
    });
  }
}

export const processDataExport = onDocumentCreated(
  "dataExportRequests/{requestId}",
  async (event) => {
    const requestId = event.params.requestId;
    await processDataExportHandler(requestId);
  },
);
