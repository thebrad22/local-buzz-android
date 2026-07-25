/**
 * Trusted create for `accountDeletionRequests/{requestId}`. Requires a
 * *recently* re-authenticated session — checked via the callable's own
 * verified ID token `auth_time` claim (Firebase's own recent-authentication
 * signal, refreshed only by a real `reauthenticateWithCredential` call),
 * never a client-supplied boolean (chunk spec: "do not trust a client
 * boolean claiming reauthentication succeeded"). **Not deployed in this
 * environment** (Spark plan).
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions/v2";
import { FieldValue } from "firebase-admin/firestore";
import { z } from "zod";
import { environment } from "../../config/environment";
import { firestore } from "../../config/firebaseAdmin";
import {
  ACCOUNT_DELETION_GRACE_PERIOD_HOURS,
  ACCOUNT_DELETION_SCHEMA_VERSION,
  BUSINESS_DISPOSITION_CHOICES,
  type AccountDeletionRequestDoc,
  type RequestAccountDeletionResponse,
} from "../../contracts/account/accountDeletionContracts";

/** Firebase's own recommended "recent" window for sensitive actions. */
const RECENT_AUTH_MAX_AGE_MINUTES = 5;

const RequestAccountDeletionSchema = z.object({
  businessDispositions: z.array(
    z.object({
      businessId: z.string().min(1),
      choice: z.enum(BUSINESS_DISPOSITION_CHOICES),
      transferToUid: z.string().min(1).nullable().optional(),
    }),
  ),
  acknowledgedSubscriptionWarning: z.literal(true),
});

export class RequestAccountDeletionValidationError extends Error {}
export class RequestAccountDeletionRecentAuthError extends Error {}
export class RequestAccountDeletionBusinessCoverageError extends Error {}

export function isRecentlyAuthenticated(authTimeSeconds: number, nowMs: number = Date.now()): boolean {
  const ageMs = nowMs - authTimeSeconds * 1000;
  return ageMs >= 0 && ageMs <= RECENT_AUTH_MAX_AGE_MINUTES * 60 * 1000;
}

export async function requestAccountDeletionHandler(
  uid: string,
  authTimeSeconds: number,
  rawInput: unknown,
): Promise<RequestAccountDeletionResponse> {
  if (!isRecentlyAuthenticated(authTimeSeconds)) {
    throw new RequestAccountDeletionRecentAuthError("Please verify your identity again before continuing.");
  }

  const parsed = RequestAccountDeletionSchema.safeParse(rawInput);
  if (!parsed.success) {
    throw new RequestAccountDeletionValidationError(parsed.error.issues.map((issue) => issue.message).join("; "));
  }
  const { businessDispositions, acknowledgedSubscriptionWarning } = parsed.data;

  const ownedBusinesses = await firestore.collection("businesses").where("ownerUid", "==", uid).get();
  const dispositionedIds = new Set(businessDispositions.map((d) => d.businessId));
  const missing = ownedBusinesses.docs.filter((doc) => !dispositionedIds.has(doc.id));
  if (missing.length > 0) {
    throw new RequestAccountDeletionBusinessCoverageError(
      "Choose what happens to every business you own before continuing.",
    );
  }

  const reference = firestore.collection("accountDeletionRequests").doc();
  const scheduledProcessingAt = new Date(Date.now() + ACCOUNT_DELETION_GRACE_PERIOD_HOURS * 60 * 60 * 1000);
  const doc: AccountDeletionRequestDoc = {
    uid,
    schemaVersion: ACCOUNT_DELETION_SCHEMA_VERSION,
    status: "scheduled",
    businessDispositions: businessDispositions.map((d) => ({
      businessId: d.businessId,
      choice: d.choice,
      transferToUid: d.transferToUid ?? null,
    })),
    acknowledgedSubscriptionWarning,
    failureReason: null,
    requestedAt: FieldValue.serverTimestamp() as unknown as AccountDeletionRequestDoc["requestedAt"],
    processedAt: null,
    scheduledProcessingAt: scheduledProcessingAt as unknown as AccountDeletionRequestDoc["scheduledProcessingAt"],
  };
  await reference.set(doc);

  // Blocks new protected activity immediately, per the chunk spec's
  // "disable new protected activity" step — the Android app's own
  // `AppStartDestination.DELETION_PENDING` routing (built in Chunk 4)
  // already reacts to this status value.
  await firestore.collection("users").doc(uid).update({ accountStatus: "deletion_pending" });

  return { requestId: reference.id, scheduledProcessingAt: scheduledProcessingAt.toISOString() };
}

export const requestAccountDeletion = onCall(
  { enforceAppCheck: environment.enforceAppCheck },
  async (request: CallableRequest<unknown>): Promise<RequestAccountDeletionResponse> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }
    const authTime = request.auth.token.auth_time;
    if (typeof authTime !== "number") {
      throw new HttpsError("failed-precondition", "Couldn't verify your sign-in time.");
    }
    try {
      const result = await requestAccountDeletionHandler(request.auth.uid, authTime, request.data);
      logger.info("requestAccountDeletion invoked", { uid: request.auth.uid, requestId: result.requestId });
      return result;
    } catch (error) {
      if (error instanceof RequestAccountDeletionRecentAuthError) {
        throw new HttpsError("failed-precondition", error.message);
      }
      if (error instanceof RequestAccountDeletionValidationError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      if (error instanceof RequestAccountDeletionBusinessCoverageError) {
        throw new HttpsError("failed-precondition", error.message);
      }
      logger.error("requestAccountDeletion failed", { message: error instanceof Error ? error.message : "unknown error" });
      throw new HttpsError("internal", "Couldn't submit your deletion request.");
    }
  },
);
