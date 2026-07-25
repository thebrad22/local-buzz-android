/**
 * Notifies a Buzz message's author when it receives a new reaction
 * (`NOTIFICATIONS.md` §"Buzz replies and reactions").
 *
 * **Known limitation** (documented in `feature/notifications/FEATURE_STATUS.md`,
 * repeated here since it materially affects this Function's correctness):
 * `BuzzMessage.reactionCounts` (`domain/model/BuzzMessage.kt`, out of this
 * chunk's ownership) stores only aggregate per-emoji counts, never the
 * individual reactor's uid. That means this Function can detect *that* a
 * reaction was added, but not *who* added it — so the spec's "Recipient is
 * not the actor" (self-reaction) and "has not blocked the sender"
 * requirements, both trivially checkable for replies (which have a real
 * per-message `authorUid`), cannot be fully verified for reactions with the
 * current schema. Only the recipient's own category preference is
 * enforced. A real fix needs a per-user reactions subcollection (e.g.
 * `buzzChannels/{channelId}/messages/{messageId}/reactions/{uid}`) — see
 * `feature/notifications/INTEGRATION_REQUIREMENTS.md`.
 *
 * Not exported from `functions/src/index.ts` yet, not deployed in this
 * environment — see `sendSavedEventReminders.ts`'s doc comment.
 */
import { onDocumentUpdated } from "firebase-functions/v2/firestore";
import { logger } from "firebase-functions/v2";
import { dispatchNotification } from "../../services/notifications/notificationDispatcher";
import type { NotificationPayload } from "../../contracts/notifications/notificationContracts";

export function detectReactionIncrease(
  before: Record<string, number> | undefined,
  after: Record<string, number> | undefined,
): boolean {
  const beforeCounts = before ?? {};
  const afterCounts = after ?? {};
  return Object.keys(afterCounts).some((emoji) => (afterCounts[emoji] ?? 0) > (beforeCounts[emoji] ?? 0));
}

function totalReactionCount(counts: Record<string, number> | undefined): number {
  return Object.values(counts ?? {}).reduce((sum: number, n) => sum + (n ?? 0), 0);
}

export interface SendBuzzReactionNotificationResult {
  readonly notified: boolean;
  readonly reason?: string;
}

export async function sendBuzzReactionNotificationHandler(
  channelId: string,
  messageId: string,
  before: FirebaseFirestore.DocumentData,
  after: FirebaseFirestore.DocumentData,
): Promise<SendBuzzReactionNotificationResult> {
  const beforeReactionCounts = before.reactionCounts as Record<string, number> | undefined;
  const afterReactionCounts = after.reactionCounts as Record<string, number> | undefined;
  if (!detectReactionIncrease(beforeReactionCounts, afterReactionCounts)) {
    return { notified: false, reason: "no_increase" };
  }
  if (after.deletedAt) {
    return { notified: false, reason: "message_deleted" };
  }
  const recipientUid = after.authorUid as string | undefined;
  if (!recipientUid) {
    return { notified: false, reason: "missing_author" };
  }

  const payload: NotificationPayload = {
    uid: recipientUid,
    type: "buzz_reaction",
    title: "New reaction to your message",
    body: "Someone reacted to your message.",
    deepLink: `localbuzz://buzz/${channelId}/${messageId}`,
    data: { channelId, messageId },
    dedupKey: `${recipientUid}_buzz_reaction_${messageId}_${totalReactionCount(afterReactionCounts)}`,
  };
  const outcome = await dispatchNotification(payload);
  return outcome.status === "sent" ? { notified: true } : { notified: false, reason: outcome.status };
}

export const sendBuzzReactionNotification = onDocumentUpdated(
  "buzzChannels/{channelId}/messages/{messageId}",
  async (event) => {
    const before = event.data?.before?.data();
    const after = event.data?.after?.data();
    if (!before || !after) return;
    const result = await sendBuzzReactionNotificationHandler(event.params.channelId, event.params.messageId, before, after);
    logger.info("sendBuzzReactionNotification run complete", {
      channelId: event.params.channelId,
      messageId: event.params.messageId,
      ...result,
    });
  },
);
