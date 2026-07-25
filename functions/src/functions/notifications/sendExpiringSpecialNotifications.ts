/**
 * Reminds saved-special users shortly before the special expires
 * (`NOTIFICATIONS.md` §"Expiring specials"). Single window (default 3h) —
 * unlike events there's no "far out" vs. "imminent" distinction in the
 * spec, just "before expiration." Never fires after expiration: the range
 * query only ever matches specials whose `expiresAt` is still in the
 * future relative to the run.
 *
 * Not exported from `functions/src/index.ts` yet, not deployed in this
 * environment — see `sendSavedEventReminders.ts`'s doc comment.
 */
import { onSchedule } from "firebase-functions/v2/scheduler";
import { logger } from "firebase-functions/v2";
import { firestore } from "../../config/firebaseAdmin";
import { dispatchNotification } from "../../services/notifications/notificationDispatcher";
import type { NotificationPayload } from "../../contracts/notifications/notificationContracts";

export const EXPIRING_SPECIAL_WINDOW_HOURS = 3;
const WINDOW_TOLERANCE_MINUTES = 8;

export interface SendExpiringSpecialNotificationsResult {
  readonly specialsMatched: number;
  readonly remindersSent: number;
  readonly remindersSkipped: number;
}

export async function sendExpiringSpecialNotificationsHandler(now: Date): Promise<SendExpiringSpecialNotificationsResult> {
  const targetMillis = now.getTime() + EXPIRING_SPECIAL_WINDOW_HOURS * 60 * 60 * 1000;
  const toleranceMillis = WINDOW_TOLERANCE_MINUTES * 60 * 1000;
  const rangeStart = new Date(targetMillis - toleranceMillis);
  const rangeEnd = new Date(targetMillis + toleranceMillis);

  const specialsSnap = await firestore
    .collection("specials")
    .where("status", "==", "published")
    .where("expiresAt", ">=", rangeStart)
    .where("expiresAt", "<", rangeEnd)
    .get();

  let remindersSent = 0;
  let remindersSkipped = 0;

  for (const specialDoc of specialsSnap.docs) {
    const special = specialDoc.data();
    const specialId = specialDoc.id;

    const saversSnap = await firestore
      .collectionGroup("savedItems")
      .where("entityType", "==", "special")
      .where("entityId", "==", specialId)
      .get();

    for (const savedDoc of saversSnap.docs) {
      const uid = savedDoc.data().uid as string | undefined;
      if (!uid) continue;

      const payload: NotificationPayload = {
        uid,
        type: "special_expiring",
        title: `${(special.title as string | undefined) ?? "A special"} is ending soon`,
        body: `Expires in about ${EXPIRING_SPECIAL_WINDOW_HOURS} hours.`,
        deepLink: `localbuzz://specials/${specialId}`,
        data: { specialId },
        dedupKey: `${uid}_special_expiring_${specialId}_${EXPIRING_SPECIAL_WINDOW_HOURS}h`,
      };
      const outcome = await dispatchNotification(payload);
      if (outcome.status === "sent") remindersSent += 1;
      else remindersSkipped += 1;
    }
  }

  logger.info("sendExpiringSpecialNotifications run complete", {
    specialsMatched: specialsSnap.size,
    remindersSent,
    remindersSkipped,
  });
  return { specialsMatched: specialsSnap.size, remindersSent, remindersSkipped };
}

export const sendExpiringSpecialNotifications = onSchedule(
  { schedule: "every 15 minutes", timeZone: "Etc/UTC" },
  async () => {
    await sendExpiringSpecialNotificationsHandler(new Date());
  },
);
