/**
 * Notifies a business's owner and managers when a verification request's
 * status resolves (`NOTIFICATIONS.md` §"Business verification"). Fires on
 * every `businessVerificationRequests/{requestId}` update, but only acts
 * when `status` actually changed to a terminal value.
 *
 * `reviewReason` is surfaced in the push body only because it's already
 * client-readable by the requester via `firestore.rules`
 * (`resource.data.requesterUid == request.auth.uid`) — this schema has no
 * separate "internal reviewer notes" field, so there's nothing more
 * privileged being exposed here (spec: "Do not expose internal reviewer
 * notes unless specifically approved for the user").
 *
 * Not exported from `functions/src/index.ts` yet, not deployed in this
 * environment — see `sendSavedEventReminders.ts`'s doc comment.
 */
import { onDocumentUpdated } from "firebase-functions/v2/firestore";
import { logger } from "firebase-functions/v2";
import { firestore } from "../../config/firebaseAdmin";
import { dispatchNotification } from "../../services/notifications/notificationDispatcher";
import type { NotificationPayload } from "../../contracts/notifications/notificationContracts";

const TERMINAL_STATUSES = new Set(["approved", "rejected"]);

export interface SendBusinessVerificationNotificationResult {
  readonly notified: number;
}

export async function sendBusinessVerificationNotificationHandler(
  requestId: string,
  before: FirebaseFirestore.DocumentData,
  after: FirebaseFirestore.DocumentData,
): Promise<SendBusinessVerificationNotificationResult> {
  if (before.status === after.status || !TERMINAL_STATUSES.has(after.status as string)) {
    return { notified: 0 };
  }

  const businessId = after.businessId as string | undefined;
  if (!businessId) return { notified: 0 };

  const businessSnap = await firestore.collection("businesses").doc(businessId).get();
  if (!businessSnap.exists) return { notified: 0 };
  const business = businessSnap.data() ?? {};
  const businessName = (business.name as string | undefined) ?? "Your business";

  const managerUids: unknown = business.managerUids;
  const recipients = [business.ownerUid as unknown, ...(Array.isArray(managerUids) ? (managerUids as unknown[]) : [])].filter(
    (uid): uid is string => typeof uid === "string" && uid.length > 0,
  );

  const approved = after.status === "approved";
  const reviewReason = typeof after.reviewReason === "string" && after.reviewReason.length > 0 ? after.reviewReason : null;

  let notified = 0;
  for (const uid of recipients) {
    const payload: NotificationPayload = {
      uid,
      type: "business_verification",
      title: approved ? `${businessName} is verified` : `${businessName} verification update`,
      body: approved
        ? "Your business has been verified."
        : reviewReason
          ? `Your verification request needs attention: ${reviewReason}`
          : "Your verification request was not approved.",
      deepLink: `localbuzz://businesses/${businessId}`,
      data: { businessId, requestId, status: after.status as string },
      dedupKey: `${uid}_business_verification_${requestId}_${after.status as string}`,
    };
    const outcome = await dispatchNotification(payload);
    if (outcome.status === "sent") notified += 1;
  }
  return { notified };
}

export const sendBusinessVerificationNotification = onDocumentUpdated(
  "businessVerificationRequests/{requestId}",
  async (event) => {
    const before = event.data?.before?.data();
    const after = event.data?.after?.data();
    if (!before || !after) return;
    const result = await sendBusinessVerificationNotificationHandler(event.params.requestId, before, after);
    logger.info("sendBusinessVerificationNotification run complete", { requestId: event.params.requestId, ...result });
  },
);
