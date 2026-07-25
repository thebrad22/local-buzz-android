/**
 * Scheduled processor: after the cancellation grace window elapses, runs
 * the full cleanup sequence (`services/account/accountDeletionService.ts`)
 * and deletes the Firebase Auth account last. **Not deployed in this
 * environment** (Spark plan — scheduled functions need Cloud Scheduler +
 * Blaze). Also picks up requests already `processing` (a crash mid-run),
 * relying on every cleanup step being safely re-appliable — deleting an
 * already-deleted document, or an already-deleted Auth user, is a no-op,
 * not an error (see `runAccountDeletionCleanup`'s `.catch()` guards on the
 * two genuinely non-idempotent Admin SDK calls).
 */
import { onSchedule } from "firebase-functions/v2/scheduler";
import { logger } from "firebase-functions/v2";
import { FieldValue } from "firebase-admin/firestore";
import { firestore } from "../../config/firebaseAdmin";
import { runAccountDeletionCleanup } from "../../services/account/accountDeletionService";
import type { AccountDeletionAuditRecord, AccountDeletionRequestDoc } from "../../contracts/account/accountDeletionContracts";

const PROCESSABLE_STATUSES = ["scheduled", "processing"];

/**
 * The due-time check is enforced *here*, not only in [findDueDeletionRequests]
 * — that helper is just how the scheduled trigger discovers candidate IDs;
 * this handler is the one place that actually decides whether a request may
 * run, so the grace-period/cancellation-window guarantee holds regardless of
 * how a `requestId` reaches it (a direct/manual invocation must never bypass
 * the window a `scheduled`-status request's own `scheduledProcessingAt` sets).
 * A `processing` request (a crash mid-run) is always re-processable — it's
 * already past its due time by definition, having been claimed once before.
 */
export async function processAccountDeletionHandler(requestId: string): Promise<void> {
  const ref = firestore.collection("accountDeletionRequests").doc(requestId);

  const claimed = await firestore.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists) return null;
    const data = snap.data() as AccountDeletionRequestDoc;
    if (!PROCESSABLE_STATUSES.includes(data.status)) return null;
    if (data.status === "scheduled") {
      const scheduledAt = data.scheduledProcessingAt;
      if (scheduledAt === null || scheduledAt.toMillis() > Date.now()) return null;
    }
    tx.update(ref, { status: "processing" });
    return data;
  });
  if (!claimed) {
    return;
  }

  try {
    const outcome = await runAccountDeletionCleanup(claimed.uid, claimed.businessDispositions);

    await ref.update({ status: "completed", processedAt: FieldValue.serverTimestamp() });

    const auditRecord: AccountDeletionAuditRecord = {
      uid: claimed.uid,
      requestId,
      completedAt: FieldValue.serverTimestamp() as unknown as AccountDeletionAuditRecord["completedAt"],
      businessesTransferred: outcome.businessesTransferred,
      businessesDeactivated: outcome.businessesDeactivated,
    };
    await firestore.collection("adminAuditLogs").add({ type: "account_deletion_completed", ...auditRecord });

    logger.info("processAccountDeletion completed", { requestId, uid: claimed.uid });
  } catch (error) {
    logger.error("processAccountDeletion failed", {
      requestId,
      uid: claimed.uid,
      message: error instanceof Error ? error.message : "unknown error",
    });
    await ref.update({
      status: "failed",
      processedAt: FieldValue.serverTimestamp(),
      failureReason: "Account deletion could not be completed — will be retried.",
    });
  }
}

export async function findDueDeletionRequests(): Promise<string[]> {
  // Single equality filter (`status`) — the `scheduledProcessingAt` cutoff
  // check happens in memory (same reasoning as `expireDataExports.ts`).
  const snap = await firestore.collection("accountDeletionRequests").where("status", "==", "scheduled").get();
  const now = Date.now();
  return snap.docs
    .filter((doc) => {
      const data = doc.data() as AccountDeletionRequestDoc;
      const scheduledAt = data.scheduledProcessingAt;
      return scheduledAt !== null && scheduledAt.toMillis() <= now;
    })
    .map((doc) => doc.id);
}

export const processAccountDeletion = onSchedule("every 1 hours", async () => {
  const dueRequestIds = await findDueDeletionRequests();
  for (const requestId of dueRequestIds) {
    await processAccountDeletionHandler(requestId);
  }
});
