/**
 * FCM push-sending abstraction (`NOTIFICATIONS.md` §"Push delivery
 * service"). Loads a user's tokens from `fcmTokens/{uid}/tokens`, batches
 * within FCM's 500-token-per-call limit, records nothing beyond a uid +
 * error code on failure (never a full token or payload), and removes tokens
 * FCM reports as permanently invalid. Never retries a permanent token
 * failure (that token is deleted instead) — transient failures are simply
 * left for the next scheduled/triggered send to retry naturally, since
 * every caller here is itself idempotent via `notificationWriter`'s dedup.
 */
import { logger } from "firebase-functions/v2";
import { messaging, firestore } from "../../config/firebaseAdmin";
import type { PushDeliveryOutcome } from "../../contracts/notifications/notificationContracts";

export interface PushNotificationContent {
  readonly title: string;
  readonly body?: string | null | undefined;
  readonly imageUrl?: string | null | undefined;
}

export interface PushDeliveryService {
  sendToUser(uid: string, content: PushNotificationContent, data: Record<string, string>): Promise<PushDeliveryOutcome>;
}

const MAX_TOKENS_PER_BATCH = 500;

/** FCM error codes that mean "this token will never work again" — see
 * https://firebase.google.com/docs/cloud-messaging/manage-tokens. Anything
 * else (network, internal, unavailable) is treated as transient and the
 * token is kept. */
const PERMANENTLY_INVALID_TOKEN_ERROR_CODES = new Set([
  "messaging/registration-token-not-registered",
  "messaging/invalid-registration-token",
  "messaging/invalid-argument",
]);

function chunk<T>(items: readonly T[], size: number): T[][] {
  const chunks: T[][] = [];
  for (let i = 0; i < items.length; i += size) {
    chunks.push(items.slice(i, i + size));
  }
  return chunks;
}

export class FcmPushDeliveryService implements PushDeliveryService {
  async sendToUser(
    uid: string,
    content: PushNotificationContent,
    data: Record<string, string>,
  ): Promise<PushDeliveryOutcome> {
    const tokensSnap = await firestore.collection("fcmTokens").doc(uid).collection("tokens").get();
    if (tokensSnap.empty) {
      return { attempted: 0, succeeded: 0, staleTokensRemoved: 0 };
    }

    let succeeded = 0;
    let staleTokensRemoved = 0;
    let attempted = 0;

    for (const batch of chunk(tokensSnap.docs, MAX_TOKENS_PER_BATCH)) {
      const validDocs = batch.filter((doc) => {
        const token: unknown = doc.data().token;
        return typeof token === "string" && token.length > 0;
      });
      const tokens = validDocs.map((doc) => doc.data().token as string);
      if (tokens.length === 0) {
        continue;
      }
      attempted += tokens.length;

      const response = await messaging.sendEachForMulticast({
        tokens,
        notification: {
          title: content.title,
          ...(content.body ? { body: content.body } : {}),
          ...(content.imageUrl ? { imageUrl: content.imageUrl } : {}),
        },
        data,
        android: { priority: "high" },
      });
      succeeded += response.successCount;

      const staleRefs: FirebaseFirestore.DocumentReference[] = [];
      response.responses.forEach((result, index) => {
        if (result.success) return;
        const code = result.error?.code ?? "unknown";
        const doc = validDocs[index];
        if (!doc) return;
        if (PERMANENTLY_INVALID_TOKEN_ERROR_CODES.has(code)) {
          staleRefs.push(doc.ref);
        } else {
          // Transient — never log the token itself, only enough to debug delivery health.
          logger.warn("push delivery failed for one token (transient, kept)", { uid, errorCode: code });
        }
      });

      if (staleRefs.length > 0) {
        const writeBatch = firestore.batch();
        staleRefs.forEach((ref) => writeBatch.delete(ref));
        await writeBatch.commit();
        staleTokensRemoved += staleRefs.length;
        logger.info("removed permanently invalid FCM tokens", { uid, count: staleRefs.length });
      }
    }

    return { attempted, succeeded, staleTokensRemoved };
  }
}
