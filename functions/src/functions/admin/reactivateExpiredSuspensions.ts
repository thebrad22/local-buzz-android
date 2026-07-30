/**
 * Scheduled auto-reactivation for temporary suspensions.
 *
 * `suspendAccount`'s `expiresAt` input (`contracts/admin/schemas.ts`'s
 * `SuspendAccountRequestSchema.expiresAt`) is validated and now persisted as
 * `users/{uid}.suspensionExpiresAt` by `services/admin/accountSuspension.ts`
 * — but persisting the field isn't enough by itself; something has to
 * actually check it and lift the suspension once it's reached, the same way
 * `expireOldEventsAndSpecials.ts` auto-archives past events/specials. This
 * is that function. Without it, a "suspend for 7 days" call would leave the
 * account suspended forever.
 *
 * **Requires a composite Firestore index** (`users`: `accountStatus`
 * ascending + `suspensionExpiresAt` ascending) that does not exist yet —
 * `firestore.indexes.json` is outside this chunk's file ownership (see the
 * "Do not modify" list in this chunk's brief). See
 * `feature/admin/INTEGRATION_REQUIREMENTS.md` for the exact index
 * definition to add. Until that index exists, this function's query throws
 * `FAILED_PRECONDITION` (with a Firebase-provided console link to create the
 * index) rather than silently returning wrong results — a safe failure
 * mode, but one that needs that follow-up before this can run for real.
 *
 * Reactivates at most [BATCH_SIZE] accounts per run rather than the whole
 * backlog — if more than that are due in a single hour, the remainder are
 * picked up on the next scheduled run rather than risked in one giant
 * transaction fan-out.
 *
 * Not exported from `functions/src/index.ts` (this chunk's ownership
 * boundary) and not deployed in this environment (Firebase Spark plan) —
 * see `recordEngagement.ts`'s doc comment for the shared constraint.
 */
import { onSchedule } from "firebase-functions/v2/scheduler";
import { logger } from "firebase-functions/v2";
import { Timestamp } from "firebase-admin/firestore";
import { firestore } from "../../config/firebaseAdmin";
import { reactivateAccountHandler } from "../../services/admin/accountSuspension";

const BATCH_SIZE = 200;

/** Audit-log `actorUid`/`actorRoles` for a reactivation this scheduled
 * function performs itself, rather than one an admin explicitly requested —
 * kept distinct (never `"system"` alone, always this exact sentinel) so
 * `adminAuditLogs` readers can tell the two apart at a glance. */
export const SCHEDULED_REACTIVATION_ACTOR_UID = "system:scheduled-reactivation";
const SCHEDULED_REACTIVATION_ACTOR_ROLE_LABELS = ["system"] as const;

export interface ReactivateExpiredSuspensionsResult {
  readonly reactivatedCount: number;
  readonly failedCount: number;
}

export async function reactivateExpiredSuspensionsHandler(now: Date): Promise<ReactivateExpiredSuspensionsResult> {
  const snap = await firestore
    .collection("users")
    .where("accountStatus", "==", "suspended")
    .where("suspensionExpiresAt", "<=", Timestamp.fromDate(now))
    .limit(BATCH_SIZE)
    .get();

  let reactivatedCount = 0;
  let failedCount = 0;
  for (const doc of snap.docs) {
    try {
      await reactivateAccountHandler({
        actorUid: SCHEDULED_REACTIVATION_ACTOR_UID,
        actorRoleLabels: [...SCHEDULED_REACTIVATION_ACTOR_ROLE_LABELS],
        targetUid: doc.id,
        note: "Automatically reactivated: suspensionExpiresAt reached.",
      });
      reactivatedCount += 1;
    } catch (error) {
      failedCount += 1;
      logger.error("reactivateExpiredSuspensions: failed to reactivate one account", {
        targetUid: doc.id,
        message: error instanceof Error ? error.message : "unknown error",
      });
    }
  }

  logger.info("reactivateExpiredSuspensions run complete", { reactivatedCount, failedCount });
  return { reactivatedCount, failedCount };
}

export const reactivateExpiredSuspensions = onSchedule({ schedule: "every 1 hours", timeZone: "Etc/UTC" }, async () => {
  await reactivateExpiredSuspensionsHandler(new Date());
});
