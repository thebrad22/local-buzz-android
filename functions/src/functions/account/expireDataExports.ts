/**
 * Scheduled cleanup: finds `ready` exports past their `expiresAt`, deletes
 * the Storage file, and flips the request to `expired`. **Not deployed in
 * this environment** (Spark plan — scheduled functions need Cloud
 * Scheduler + Blaze, same constraint as every other Function here).
 */
import { onSchedule } from "firebase-functions/v2/scheduler";
import { logger } from "firebase-functions/v2";
import { firestore, storage } from "../../config/firebaseAdmin";
import { dataExportStoragePath, type DataExportRequestDoc } from "../../contracts/account/dataExportContracts";

export async function expireDataExportsHandler(): Promise<number> {
  // Single equality filter on `status` only — see `requestDataExport.ts`'s
  // doc comment for why a second filter (`expiresAt`) is done in memory
  // instead of a composite-index-requiring query.
  const readySnap = await firestore.collection("dataExportRequests").where("status", "==", "ready").get();

  const now = Date.now();
  const expired = readySnap.docs.filter((doc) => {
    const data = doc.data() as DataExportRequestDoc;
    const expiresAt = data.expiresAt;
    return expiresAt !== null && expiresAt.toMillis() <= now;
  });

  await Promise.all(
    expired.map(async (doc) => {
      const data = doc.data() as DataExportRequestDoc;
      const path = dataExportStoragePath(data.uid, doc.id);
      await storage.bucket().file(path).delete({ ignoreNotFound: true });
      await doc.ref.update({ status: "expired" });
    }),
  );

  logger.info("expireDataExports ran", { expiredCount: expired.length });
  return expired.length;
}

export const expireDataExports = onSchedule("every 24 hours", async () => {
  await expireDataExportsHandler();
});
