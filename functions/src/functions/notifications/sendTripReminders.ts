/**
 * Two kinds of trip reminders (`NOTIFICATIONS.md` §"Trip reminders"), both
 * timezone-aware using the trip's own `timezone` field: a trip starting
 * tomorrow, and any itinerary item scheduled for "today." Never invents a
 * travel-time reminder (spec) — only the two cases explicitly listed.
 *
 * Not exported from `functions/src/index.ts` yet, not deployed in this
 * environment — see `sendSavedEventReminders.ts`'s doc comment.
 */
import { onSchedule } from "firebase-functions/v2/scheduler";
import { logger } from "firebase-functions/v2";
import { firestore } from "../../config/firebaseAdmin";
import { dispatchNotification } from "../../services/notifications/notificationDispatcher";
import { dateKeyInTimezone } from "../../services/notifications/timezoneUtil";
import type { NotificationPayload } from "../../contracts/notifications/notificationContracts";

export interface SendTripRemindersResult {
  readonly tripsStartingSoon: number;
  readonly itineraryItemsToday: number;
  readonly remindersSent: number;
  readonly remindersSkipped: number;
}

export async function sendTripRemindersHandler(now: Date): Promise<SendTripRemindersResult> {
  let tripsStartingSoon = 0;
  let itineraryItemsToday = 0;
  let remindersSent = 0;
  let remindersSkipped = 0;

  const tripsSnap = await firestore.collection("trips").where("status", "==", "active").get();

  for (const tripDoc of tripsSnap.docs) {
    const trip = tripDoc.data();
    const timezone = (trip.timezone as string | undefined) ?? "UTC";
    const uid = trip.ownerUid as string | undefined;
    if (!uid) continue;

    // Trip starting soon: startDate (date-only) falls "tomorrow" in the
    // trip's own timezone.
    const tomorrowKey = dateKeyInTimezone(new Date(now.getTime() + 24 * 60 * 60 * 1000), timezone);
    if (trip.startDate === tomorrowKey) {
      tripsStartingSoon += 1;
      const outcome = await dispatchNotification({
        uid,
        type: "trip_reminder",
        title: `${(trip.name as string | undefined) ?? "Your trip"} starts tomorrow`,
        body: "Take a look at your itinerary before you go.",
        deepLink: `localbuzz://trips/${tripDoc.id}`,
        data: { tripId: tripDoc.id, reason: "starting_soon" },
        dedupKey: `${uid}_trip_reminder_${tripDoc.id}_startingSoon_${trip.startDate}`,
      } satisfies NotificationPayload);
      if (outcome.status === "sent") remindersSent += 1;
      else remindersSkipped += 1;
    }

    // Upcoming itinerary items scheduled for "today" in the trip's timezone.
    const todayKey = dateKeyInTimezone(now, timezone);
    const itemsSnap = await firestore
      .collection("trips")
      .doc(tripDoc.id)
      .collection("items")
      .where("date", "==", todayKey)
      .get();

    for (const itemDoc of itemsSnap.docs) {
      itineraryItemsToday += 1;
      const item = itemDoc.data();
      const outcome = await dispatchNotification({
        uid,
        type: "trip_reminder",
        title: `Today: ${(item.title as string | undefined) ?? "an itinerary item"}`,
        body: item.startTime ? `Scheduled for ${item.startTime as string}.` : "Scheduled for today.",
        deepLink: `localbuzz://trips/${tripDoc.id}`,
        data: { tripId: tripDoc.id, itemId: itemDoc.id, reason: "itinerary_item" },
        dedupKey: `${uid}_trip_reminder_${tripDoc.id}_item_${itemDoc.id}_${todayKey}`,
      } satisfies NotificationPayload);
      if (outcome.status === "sent") remindersSent += 1;
      else remindersSkipped += 1;
    }
  }

  logger.info("sendTripReminders run complete", { tripsStartingSoon, itineraryItemsToday, remindersSent, remindersSkipped });
  return { tripsStartingSoon, itineraryItemsToday, remindersSent, remindersSkipped };
}

/** Once daily is enough for date-granularity reminders. */
export const sendTripReminders = onSchedule({ schedule: "every day 08:00", timeZone: "Etc/UTC" }, async () => {
  await sendTripRemindersHandler(new Date());
});
