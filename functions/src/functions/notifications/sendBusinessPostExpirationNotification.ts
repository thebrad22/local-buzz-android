/**
 * Notifies a business's owner and managers when one of their published
 * events or specials is about to expire (`NOTIFICATIONS.md`
 * §"Business-content expiration"). Runs before `expireOldEventsAndSpecials`
 * actually flips the content to `expired`, so the business still has time
 * to act (e.g. republish/extend).
 *
 * Not exported from `functions/src/index.ts` yet, not deployed in this
 * environment — see `sendSavedEventReminders.ts`'s doc comment.
 */
import { onSchedule } from "firebase-functions/v2/scheduler";
import { logger } from "firebase-functions/v2";
import { firestore } from "../../config/firebaseAdmin";
import { dispatchNotification } from "../../services/notifications/notificationDispatcher";
import type { NotificationPayload, NotificationType } from "../../contracts/notifications/notificationContracts";

export const BUSINESS_POST_EXPIRATION_WINDOW_HOURS = 24;

async function notifyBusinessContacts(
  businessId: string,
  type: NotificationType,
  title: string,
  body: string,
  data: Record<string, string>,
  dedupSuffix: string,
): Promise<number> {
  const businessSnap = await firestore.collection("businesses").doc(businessId).get();
  if (!businessSnap.exists) return 0;
  const business = businessSnap.data() ?? {};
  const managerUids: unknown = business.managerUids;
  const recipients = [business.ownerUid as unknown, ...(Array.isArray(managerUids) ? (managerUids as unknown[]) : [])].filter(
    (uid): uid is string => typeof uid === "string" && uid.length > 0,
  );

  let notified = 0;
  for (const uid of recipients) {
    const payload: NotificationPayload = {
      uid,
      type,
      title,
      body,
      deepLink: `localbuzz://businesses/${businessId}`,
      data: { businessId, ...data },
      dedupKey: `${uid}_business_post_expiring_${dedupSuffix}`,
    };
    const outcome = await dispatchNotification(payload);
    if (outcome.status === "sent") notified += 1;
  }
  return notified;
}

export interface SendBusinessPostExpirationNotificationResult {
  readonly notified: number;
}

export async function sendBusinessPostExpirationNotificationsHandler(
  now: Date,
): Promise<SendBusinessPostExpirationNotificationResult> {
  const rangeEnd = new Date(now.getTime() + BUSINESS_POST_EXPIRATION_WINDOW_HOURS * 60 * 60 * 1000);
  let notified = 0;

  const eventsSnap = await firestore
    .collection("events")
    .where("status", "==", "published")
    .where("endAt", ">=", now)
    .where("endAt", "<", rangeEnd)
    .get();
  for (const doc of eventsSnap.docs) {
    const event = doc.data();
    const businessId = event.businessId as string | undefined;
    if (!businessId) continue;
    notified += await notifyBusinessContacts(
      businessId,
      "business_post_expiring",
      `${(event.title as string | undefined) ?? "Your event"} is ending soon`,
      `This event listing expires within ${BUSINESS_POST_EXPIRATION_WINDOW_HOURS} hours.`,
      { entityType: "event", entityId: doc.id },
      `event_${doc.id}`,
    );
  }

  const specialsSnap = await firestore
    .collection("specials")
    .where("status", "==", "published")
    .where("expiresAt", ">=", now)
    .where("expiresAt", "<", rangeEnd)
    .get();
  for (const doc of specialsSnap.docs) {
    const special = doc.data();
    const businessId = special.businessId as string | undefined;
    if (!businessId) continue;
    notified += await notifyBusinessContacts(
      businessId,
      "business_post_expiring",
      `${(special.title as string | undefined) ?? "Your special"} is ending soon`,
      `This special expires within ${BUSINESS_POST_EXPIRATION_WINDOW_HOURS} hours.`,
      { entityType: "special", entityId: doc.id },
      `special_${doc.id}`,
    );
  }

  logger.info("sendBusinessPostExpirationNotification run complete", { notified });
  return { notified };
}

export const sendBusinessPostExpirationNotification = onSchedule(
  { schedule: "every day 09:00", timeZone: "Etc/UTC" },
  async () => {
    await sendBusinessPostExpirationNotificationsHandler(new Date());
  },
);
