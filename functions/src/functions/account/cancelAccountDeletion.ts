/**
 * Cancels a not-yet-processing deletion request — the user's "changed my
 * mind" escape hatch during the grace window
 * (`ACCOUNT_DELETION_GRACE_PERIOD_HOURS`). Routed through a callable since
 * `firestore.rules` denies client `update` on this collection outright.
 * **Not deployed in this environment** (Spark plan).
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions/v2";
import { firestore } from "../../config/firebaseAdmin";
import { environment } from "../../config/environment";
import type { AccountDeletionRequestDoc, CancelAccountDeletionRequest } from "../../contracts/account/accountDeletionContracts";

export class CancelAccountDeletionNotFoundError extends Error {}
export class CancelAccountDeletionForbiddenError extends Error {}
export class CancelAccountDeletionTooLateError extends Error {}

const CANCELLABLE_STATUSES = ["requested", "scheduled"];

export async function cancelAccountDeletionHandler(uid: string, requestId: string): Promise<void> {
  const ref = firestore.collection("accountDeletionRequests").doc(requestId);
  const snap = await ref.get();
  if (!snap.exists) {
    throw new CancelAccountDeletionNotFoundError("Deletion request not found.");
  }
  const data = snap.data() as AccountDeletionRequestDoc;
  if (data.uid !== uid) {
    throw new CancelAccountDeletionForbiddenError("This request does not belong to you.");
  }
  if (!CANCELLABLE_STATUSES.includes(data.status)) {
    throw new CancelAccountDeletionTooLateError("This request can no longer be cancelled.");
  }

  await ref.update({ status: "cancelled" });
  await firestore.collection("users").doc(uid).update({ accountStatus: "active" });
}

export const cancelAccountDeletion = onCall(
  { enforceAppCheck: environment.enforceAppCheck },
  async (request: CallableRequest<CancelAccountDeletionRequest>) => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }
    const requestId = request.data?.requestId;
    if (!requestId || typeof requestId !== "string") {
      throw new HttpsError("invalid-argument", "requestId is required.");
    }
    try {
      await cancelAccountDeletionHandler(request.auth.uid, requestId);
      logger.info("cancelAccountDeletion invoked", { uid: request.auth.uid, requestId });
      return { cancelled: true };
    } catch (error) {
      if (error instanceof CancelAccountDeletionNotFoundError) {
        throw new HttpsError("not-found", error.message);
      }
      if (error instanceof CancelAccountDeletionForbiddenError) {
        throw new HttpsError("permission-denied", error.message);
      }
      if (error instanceof CancelAccountDeletionTooLateError) {
        throw new HttpsError("failed-precondition", error.message);
      }
      logger.error("cancelAccountDeletion failed", { message: error instanceof Error ? error.message : "unknown error" });
      throw new HttpsError("internal", "Couldn't cancel your deletion request.");
    }
  },
);
