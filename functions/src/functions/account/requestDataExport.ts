/**
 * Trusted create for `dataExportRequests/{requestId}` — routed through a
 * callable rather than a direct client Firestore write (unlike
 * `provisionUserProfile`'s Spark-plan-forced client-side fallback, this
 * collection's requirements — per-user rate limiting, idempotency — need
 * real server-side logic a `firestore.rules` create-time check can't
 * express). **Not deployed in this environment** — same Spark-plan
 * constraint as every other Cloud Function in this repo (see
 * `provisionUserProfile.ts`'s doc comment); Android's `DataExportRepositoryImpl`
 * treats a call failure as a normal, user-visible error (not fire-and-forget,
 * unlike `recordEngagement` — a failed export request is a deliberate user
 * action that must be surfaced, not swallowed).
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions/v2";
import { FieldValue } from "firebase-admin/firestore";
import { environment } from "../../config/environment";
import { firestore } from "../../config/firebaseAdmin";
import {
  DATA_EXPORT_MIN_INTERVAL_HOURS,
  DATA_EXPORT_SCHEMA_VERSION,
  type DataExportRequestDoc,
} from "../../contracts/account/dataExportContracts";

export interface RequestDataExportResponse {
  readonly requestId: string;
}

export class RequestDataExportRateLimitError extends Error {}

/**
 * Exported separately from the callable wrapper (matching
 * `recordEngagementHandler`'s pattern) for direct unit testing against the
 * Firestore emulator.
 */
export async function requestDataExportHandler(uid: string): Promise<RequestDataExportResponse> {
  // A single equality filter (`uid`), no second Firestore-level filter — a
  // second where() on `requestedAt`/`status` alongside the `uid` equality
  // filter would need a composite index (`firestore.indexes.json`, out of
  // this chunk's ownership); a single owner's export-request history is
  // always small, so recency/in-flight checks are done in memory instead.
  const existing = await firestore.collection("dataExportRequests").where("uid", "==", uid).get();

  // In-flight check comes first and returns early — a request that's still
  // `requested`/`processing` is itself the most recent one, so it must never
  // also trip the rate limit below (that check only applies to *resolved*
  // requests, where a genuinely new request is being asked for).
  const inFlight = existing.docs.find((doc) => {
    const status = doc.data().status as string;
    return status === "requested" || status === "processing";
  });
  if (inFlight) {
    return { requestId: inFlight.id };
  }

  const recentCutoffMs = Date.now() - DATA_EXPORT_MIN_INTERVAL_HOURS * 60 * 60 * 1000;
  const recent = existing.docs.find((doc) => {
    const requestedAt = doc.data().requestedAt as FirebaseFirestore.Timestamp | undefined;
    return requestedAt !== undefined && requestedAt.toMillis() >= recentCutoffMs;
  });
  if (recent) {
    throw new RequestDataExportRateLimitError(
      `You can request a new export at most once every ${DATA_EXPORT_MIN_INTERVAL_HOURS} hours.`,
    );
  }

  const reference = firestore.collection("dataExportRequests").doc();
  const doc: DataExportRequestDoc = {
    uid,
    schemaVersion: DATA_EXPORT_SCHEMA_VERSION,
    status: "requested",
    downloadUrl: null,
    failureReason: null,
    requestedAt: FieldValue.serverTimestamp() as unknown as DataExportRequestDoc["requestedAt"],
    processedAt: null,
    expiresAt: null,
  };
  await reference.set(doc);
  return { requestId: reference.id };
}

export const requestDataExport = onCall(
  { enforceAppCheck: environment.enforceAppCheck },
  async (request: CallableRequest<unknown>): Promise<RequestDataExportResponse> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }
    try {
      const result = await requestDataExportHandler(request.auth.uid);
      logger.info("requestDataExport invoked", { uid: request.auth.uid, requestId: result.requestId });
      return result;
    } catch (error) {
      if (error instanceof RequestDataExportRateLimitError) {
        throw new HttpsError("resource-exhausted", error.message);
      }
      logger.error("requestDataExport failed", { message: error instanceof Error ? error.message : "unknown error" });
      throw new HttpsError("internal", "Couldn't request a data export.");
    }
  },
);
