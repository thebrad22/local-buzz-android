/**
 * Reminds users who saved an event, before it starts (`NOTIFICATIONS.md`
 * §"Saved-event reminders"). Two configurable windows: 24h and 2h before
 * `startAt`. Only `status == 'published'` events ever match, so cancelled
 * events never generate a reminder — no separate cancellation check needed.
 *
 * Not exported from `functions/src/index.ts` yet — see
 * `feature/notifications/INTEGRATION_REQUIREMENTS.md`. Not deployed in this
 * environment (Firebase Spark plan, same constraint as every other Cloud
 * Function here — `recordEngagement.ts`'s doc comment / SECURITY.md).
 */
import { onSchedule } from "firebase-functions/v2/scheduler";
import { logger } from "firebase-functions/v2";
import { firestore } from "../../config/firebaseAdmin";
import { dispatchNotification } from "../../services/notifications/notificationDispatcher";
import type { NotificationPayload } from "../../contracts/notifications/notificationContracts";

export const SAVED_EVENT_REMINDER_WINDOWS: ReadonlyArray<{ readonly label: string; readonly hoursBefore: number }> = [
  { label: "24h", hoursBefore: 24 },
  { label: "2h", hoursBefore: 2 },
];

/** Half the scheduler's own run interval (`every 15 minutes` below) — an
 * event whose `startAt` falls within this many minutes of a window's exact
 * mark is "due" on this run. Wide enough that no event slips between two
 * runs, narrow enough that an event isn't matched twice by adjacent runs. */
const WINDOW_TOLERANCE_MINUTES = 8;

export interface SendSavedEventRemindersResult {
  readonly eventsMatched: number;
  readonly remindersSent: number;
  readonly remindersSkipped: number;
}

export async function sendSavedEventRemindersHandler(now: Date): Promise<SendSavedEventRemindersResult> {
  let eventsMatched = 0;
  let remindersSent = 0;
  let remindersSkipped = 0;

  for (const window of SAVED_EVENT_REMINDER_WINDOWS) {
    const targetMillis = now.getTime() + window.hoursBefore * 60 * 60 * 1000;
    const toleranceMillis = WINDOW_TOLERANCE_MINUTES * 60 * 1000;
    const rangeStart = new Date(targetMillis - toleranceMillis);
    const rangeEnd = new Date(targetMillis + toleranceMillis);

    const eventsSnap = await firestore
      .collection("events")
      .where("status", "==", "published")
      .where("startAt", ">=", rangeStart)
      .where("startAt", "<", rangeEnd)
      .get();

    for (const eventDoc of eventsSnap.docs) {
      eventsMatched += 1;
      const event = eventDoc.data();
      const eventId = eventDoc.id;

      const saversSnap = await firestore
        .collectionGroup("savedItems")
        .where("entityType", "==", "event")
        .where("entityId", "==", eventId)
        .get();

      for (const savedDoc of saversSnap.docs) {
        const uid = savedDoc.data().uid as string | undefined;
        if (!uid) continue;

        const payload: NotificationPayload = {
          uid,
          type: "event_reminder",
          title: `${(event.title as string | undefined) ?? "An event"} is coming up`,
          body: window.label === "24h" ? "Starts tomorrow — don't miss it." : "Starts in about 2 hours.",
          deepLink: `localbuzz://events/${eventId}`,
          data: { eventId, window: window.label },
          dedupKey: `${uid}_event_reminder_${eventId}_${window.label}`,
        };
        const outcome = await dispatchNotification(payload);
        if (outcome.status === "sent") {
          remindersSent += 1;
        } else {
          remindersSkipped += 1;
        }
      }
    }
  }

  logger.info("sendSavedEventReminders run complete", { eventsMatched, remindersSent, remindersSkipped });
  return { eventsMatched, remindersSent, remindersSkipped };
}

export const sendSavedEventReminders = onSchedule(
  { schedule: "every 15 minutes", timeZone: "Etc/UTC" },
  async () => {
    await sendSavedEventRemindersHandler(new Date());
  },
);
