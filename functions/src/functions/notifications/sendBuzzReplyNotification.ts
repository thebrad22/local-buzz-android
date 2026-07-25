/**
 * Notifies a Buzz message's author when someone replies to it
 * (`NOTIFICATIONS.md` §"Buzz replies and reactions"). Fires on every new
 * message create, but only acts when [replyToMessageId] is set (the
 * `firestore.rules` create rule already requires the parent to exist).
 *
 * Not exported from `functions/src/index.ts` yet, not deployed in this
 * environment — see `sendSavedEventReminders.ts`'s doc comment.
 */
import { onDocumentCreated } from "firebase-functions/v2/firestore";
import { logger } from "firebase-functions/v2";
import { firestore } from "../../config/firebaseAdmin";
import { dispatchNotification } from "../../services/notifications/notificationDispatcher";
import { isBlocked } from "../../services/notifications/preferenceGate";
import type { NotificationPayload } from "../../contracts/notifications/notificationContracts";

function truncate(text: string, maxLength: number): string {
  return text.length <= maxLength ? text : `${text.slice(0, maxLength - 1)}…`;
}

export interface SendBuzzReplyNotificationResult {
  readonly notified: boolean;
  readonly reason?: string;
}

export async function sendBuzzReplyNotificationHandler(
  channelId: string,
  messageId: string,
  message: FirebaseFirestore.DocumentData,
): Promise<SendBuzzReplyNotificationResult> {
  const replyToMessageId = message.replyToMessageId as string | undefined | null;
  if (!replyToMessageId) {
    return { notified: false, reason: "not_a_reply" };
  }
  if (message.moderationStatus && message.moderationStatus !== "approved") {
    return { notified: false, reason: "not_approved" };
  }

  const parentSnap = await firestore
    .collection("buzzChannels")
    .doc(channelId)
    .collection("messages")
    .doc(replyToMessageId)
    .get();
  if (!parentSnap.exists) {
    return { notified: false, reason: "parent_missing" };
  }
  const parent = parentSnap.data() ?? {};
  if (parent.deletedAt) {
    return { notified: false, reason: "parent_deleted" };
  }

  const recipientUid = parent.authorUid as string | undefined;
  const senderUid = message.authorUid as string | undefined;
  if (!recipientUid || !senderUid) {
    return { notified: false, reason: "missing_author" };
  }
  if (recipientUid === senderUid) {
    return { notified: false, reason: "self_reply" };
  }
  if (await isBlocked(recipientUid, senderUid)) {
    return { notified: false, reason: "blocked" };
  }

  const payload: NotificationPayload = {
    uid: recipientUid,
    type: "buzz_reply",
    title: "New reply to your message",
    body: typeof message.text === "string" ? truncate(message.text, 120) : "Someone replied to your message.",
    deepLink: `localbuzz://buzz/${channelId}/${messageId}`,
    data: { channelId, messageId },
    dedupKey: `${recipientUid}_buzz_reply_${messageId}`,
  };
  const outcome = await dispatchNotification(payload);
  return outcome.status === "sent" ? { notified: true } : { notified: false, reason: outcome.status };
}

export const sendBuzzReplyNotification = onDocumentCreated(
  "buzzChannels/{channelId}/messages/{messageId}",
  async (event) => {
    const message = event.data?.data();
    if (!message) return;
    const result = await sendBuzzReplyNotificationHandler(event.params.channelId, event.params.messageId, message);
    logger.info("sendBuzzReplyNotification run complete", {
      channelId: event.params.channelId,
      messageId: event.params.messageId,
      ...result,
    });
  },
);
