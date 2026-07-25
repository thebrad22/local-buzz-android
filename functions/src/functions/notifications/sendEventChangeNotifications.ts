/**
 * Notifies saved-event users when a published (or just-cancelled) event's
 * meaningful fields change (`NOTIFICATIONS.md` §"Event changes"). Trivial
 * formatting edits (e.g. `normalizedTitle` recompute, `updatedAt` alone)
 * never trigger a notification — only [MEANINGFUL_FIELDS].
 *
 * Not exported from `functions/src/index.ts` yet, not deployed in this
 * environment — see `sendSavedEventReminders.ts`'s doc comment for why.
 */
import { onDocumentUpdated } from "firebase-functions/v2/firestore";
import { logger } from "firebase-functions/v2";
import { firestore } from "../../config/firebaseAdmin";
import { dispatchNotification } from "../../services/notifications/notificationDispatcher";
import type { NotificationPayload, NotificationType } from "../../contracts/notifications/notificationContracts";

/** `status` is included so a cancellation is itself detected as a
 * meaningful change (handled specially below) — ticket status isn't a
 * distinct stored field on `Event` yet (only `ticketUrl`), so "ticket
 * status where supported" is represented by watching `ticketUrl` instead. */
const MEANINGFUL_FIELDS = ["startAt", "endAt", "venueName", "status", "ticketUrl"] as const;

export interface EventChangeDetectionResult {
  readonly changed: boolean;
  readonly cancelled: boolean;
  readonly changedFields: string[];
}

function timestampsEqual(a: unknown, b: unknown): boolean {
  const aMillis = (a as FirebaseFirestore.Timestamp | undefined)?.toMillis?.();
  const bMillis = (b as FirebaseFirestore.Timestamp | undefined)?.toMillis?.();
  return aMillis === bMillis;
}

export function detectMeaningfulEventChange(
  before: FirebaseFirestore.DocumentData,
  after: FirebaseFirestore.DocumentData,
): EventChangeDetectionResult {
  const changedFields: string[] = [];
  for (const field of MEANINGFUL_FIELDS) {
    const beforeVal: unknown = before[field];
    const afterVal: unknown = after[field];
    const equal = field === "startAt" || field === "endAt" ? timestampsEqual(beforeVal, afterVal) : beforeVal === afterVal;
    if (!equal) changedFields.push(field);
  }

  const cancelled = after.status === "cancelled" && before.status !== "cancelled";
  // A draft flipping fields before its first publish isn't a "change" to
  // anyone — nobody could have saved a draft (drafts aren't publicly
  // readable, firestore.rules). Only published events (or a fresh
  // cancellation of a formerly-published event) are worth notifying about.
  const relevant = after.status === "published" || cancelled;

  return { changed: relevant && changedFields.length > 0, cancelled, changedFields };
}

export interface SendEventChangeNotificationsResult {
  readonly notified: number;
  readonly skipped: number;
}

export async function sendEventChangeNotificationsHandler(
  eventId: string,
  before: FirebaseFirestore.DocumentData,
  after: FirebaseFirestore.DocumentData,
): Promise<SendEventChangeNotificationsResult> {
  const detection = detectMeaningfulEventChange(before, after);
  if (!detection.changed) {
    return { notified: 0, skipped: 0 };
  }

  const type: NotificationType = detection.cancelled ? "event_cancelled" : "event_updated";
  const changeStamp = (after.updatedAt as FirebaseFirestore.Timestamp | undefined)?.toMillis?.() ?? Date.now();

  const saversSnap = await firestore
    .collectionGroup("savedItems")
    .where("entityType", "==", "event")
    .where("entityId", "==", eventId)
    .get();

  let notified = 0;
  let skipped = 0;
  for (const savedDoc of saversSnap.docs) {
    const uid = savedDoc.data().uid as string | undefined;
    if (!uid) continue;

    const payload: NotificationPayload = {
      uid,
      type,
      title: detection.cancelled
        ? `${(after.title as string | undefined) ?? "An event"} was cancelled`
        : `${(after.title as string | undefined) ?? "An event"} changed`,
      body: detection.cancelled ? "This event has been cancelled." : `Updated: ${detection.changedFields.join(", ")}.`,
      deepLink: `localbuzz://events/${eventId}`,
      data: { eventId, changedFields: detection.changedFields.join(",") },
      dedupKey: `${uid}_${type}_${eventId}_${changeStamp}`,
    };
    const outcome = await dispatchNotification(payload);
    if (outcome.status === "sent") notified += 1;
    else skipped += 1;
  }
  return { notified, skipped };
}

export const sendEventChangeNotifications = onDocumentUpdated("events/{eventId}", async (event) => {
  const before = event.data?.before?.data();
  const after = event.data?.after?.data();
  if (!before || !after) return;
  const result = await sendEventChangeNotificationsHandler(event.params.eventId, before, after);
  logger.info("sendEventChangeNotifications run complete", { eventId: event.params.eventId, ...result });
});
