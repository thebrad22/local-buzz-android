/**
 * Deletes FCM token documents that haven't been "seen" (app foreground
 * touch, per `FcmTokenRepository.touchLastSeen`) in
 * [STALE_TOKEN_THRESHOLD_DAYS] days (`NOTIFICATIONS.md` §"FCM token
 * registration" — "stale-token removal"). Tokens with no `lastSeenAt` at
 * all are never matched by the range filter, so they're conservatively
 * left alone rather than guessed at.
 *
 * Not exported from `functions/src/index.ts` yet, not deployed in this
 * environment — see `sendSavedEventReminders.ts`'s doc comment.
 */
import { onSchedule } from "firebase-functions/v2/scheduler";
import { logger } from "firebase-functions/v2";
import { firestore } from "../../config/firebaseAdmin";

export const STALE_TOKEN_THRESHOLD_DAYS = 60;
const DELETE_BATCH_SIZE = 400;

export interface RemoveStaleFcmTokensResult {
  readonly removed: number;
}

function chunk<T>(items: readonly T[], size: number): T[][] {
  const chunks: T[][] = [];
  for (let i = 0; i < items.length; i += size) {
    chunks.push(items.slice(i, i + size));
  }
  return chunks;
}

export async function removeStaleFcmTokensHandler(now: Date): Promise<RemoveStaleFcmTokensResult> {
  const cutoff = new Date(now.getTime() - STALE_TOKEN_THRESHOLD_DAYS * 24 * 60 * 60 * 1000);
  const staleSnap = await firestore.collectionGroup("tokens").where("lastSeenAt", "<", cutoff).get();

  let removed = 0;
  for (const batchDocs of chunk(staleSnap.docs, DELETE_BATCH_SIZE)) {
    const writeBatch = firestore.batch();
    batchDocs.forEach((doc) => writeBatch.delete(doc.ref));
    await writeBatch.commit();
    removed += batchDocs.length;
  }

  logger.info("removeStaleFcmTokens run complete", { removed });
  return { removed };
}

export const removeStaleFcmTokens = onSchedule({ schedule: "every day 03:00", timeZone: "Etc/UTC" }, async () => {
  await removeStaleFcmTokensHandler(new Date());
});
