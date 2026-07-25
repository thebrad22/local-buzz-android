/**
 * Auto-archives past `published` events/specials to `status: 'expired'`
 * (`NOTIFICATIONS.md` — listed alongside the notification-sending Functions
 * because `sendExpiringSpecialNotifications`/`sendSavedEventReminders`'s
 * "never fires after expiration" guarantee, and the detail-screen
 * availability states from `DETAIL_SCREENS.md` §3, both assume `status`
 * genuinely transitions to `expired` once content is over — nothing else in
 * this codebase currently performs that transition. An event with no
 * `endAt` treats `startAt` as its own end (single-moment/no-explicit-end
 * events).
 *
 * Not exported from `functions/src/index.ts` yet, not deployed in this
 * environment — see `sendSavedEventReminders.ts`'s doc comment.
 */
import { onSchedule } from "firebase-functions/v2/scheduler";
import { logger } from "firebase-functions/v2";
import { FieldValue } from "firebase-admin/firestore";
import { firestore } from "../../config/firebaseAdmin";

const UPDATE_BATCH_SIZE = 400;

export interface ExpireOldEventsAndSpecialsResult {
  readonly eventsExpired: number;
  readonly specialsExpired: number;
}

function chunk<T>(items: readonly T[], size: number): T[][] {
  const chunks: T[][] = [];
  for (let i = 0; i < items.length; i += size) {
    chunks.push(items.slice(i, i + size));
  }
  return chunks;
}

export async function expireOldEventsAndSpecialsHandler(now: Date): Promise<ExpireOldEventsAndSpecialsResult> {
  const eventsSnap = await firestore.collection("events").where("status", "==", "published").where("startAt", "<", now).get();
  const eventsToExpire = eventsSnap.docs.filter((doc) => {
    const data = doc.data();
    const endAt = data.endAt as FirebaseFirestore.Timestamp | undefined;
    const cutoff = endAt ? endAt.toDate() : (data.startAt as FirebaseFirestore.Timestamp).toDate();
    return cutoff < now;
  });

  let eventsExpired = 0;
  for (const batchDocs of chunk(eventsToExpire, UPDATE_BATCH_SIZE)) {
    const writeBatch = firestore.batch();
    batchDocs.forEach((doc) => writeBatch.update(doc.ref, { status: "expired", updatedAt: FieldValue.serverTimestamp() }));
    await writeBatch.commit();
    eventsExpired += batchDocs.length;
  }

  const specialsSnap = await firestore
    .collection("specials")
    .where("status", "==", "published")
    .where("expiresAt", "<", now)
    .get();

  let specialsExpired = 0;
  for (const batchDocs of chunk(specialsSnap.docs, UPDATE_BATCH_SIZE)) {
    const writeBatch = firestore.batch();
    batchDocs.forEach((doc) => writeBatch.update(doc.ref, { status: "expired", updatedAt: FieldValue.serverTimestamp() }));
    await writeBatch.commit();
    specialsExpired += batchDocs.length;
  }

  logger.info("expireOldEventsAndSpecials run complete", { eventsExpired, specialsExpired });
  return { eventsExpired, specialsExpired };
}

export const expireOldEventsAndSpecials = onSchedule({ schedule: "every day 04:00", timeZone: "Etc/UTC" }, async () => {
  await expireOldEventsAndSpecialsHandler(new Date());
});
