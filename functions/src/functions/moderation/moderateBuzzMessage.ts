/**
 * Post-creation Buzz message moderation (BUZZ.md §4). Runs *after* a
 * message is already created — `firestore.rules`'s message-create rule
 * hard-requires `moderationStatus == 'approved'` on every client create, so
 * there is no pending/pre-post gate to hook into; this retroactively hides
 * disallowed content and queues uncertain content for human review.
 *
 * **Not exported from `functions/src/index.ts`** (explicit brief
 * instruction) and **not deployed in this environment** — same Spark-plan
 * constraint as every other Cloud Function here (`recordEngagement.ts`'s
 * doc comment, `SECURITY.md`'s "Critical platform constraint"). Built and
 * tested against the Firestore emulator so it's ready the moment a future
 * chunk adds the `functions/src/index.ts` export and the project upgrades
 * to Blaze — see `feature/buzz/INTEGRATION_REQUIREMENTS.md`.
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { defineSecret } from "firebase-functions/params";
import { logger } from "firebase-functions/v2";
import { FieldValue } from "firebase-admin/firestore";
import { environment } from "../../config/environment";
import { firestore } from "../../config/firebaseAdmin";
import {
  ModerateBuzzMessageRequestSchema,
  REJECTING_LABELS,
  REJECTION_REASONS,
  type ModerateBuzzMessageResponse,
  type ModerationProvider,
} from "../../contracts/moderation/moderationContracts";
import { FakeModerationProvider } from "../../services/moderation/fakeModerationProvider";
import { GeminiModerationProvider } from "../../services/moderation/geminiModerationProvider";

/** Firebase Secret Manager-backed — never read from `config/environment.ts` (that module is non-secret only). */
export const geminiApiKeySecret = defineSecret("GEMINI_API_KEY");

const RATE_LIMIT_PER_MINUTE = 20;

export class ModerateBuzzMessageValidationError extends Error {}
export class ModerateBuzzMessageNotFoundError extends Error {}
export class ModerateBuzzMessageForbiddenError extends Error {}
export class ModerateBuzzMessageRateLimitError extends Error {}

function rateLimitBucketId(uid: string, now: Date): string {
  const stamp = `${now.toISOString().slice(0, 10).replace(/-/g, "")}${String(now.getUTCHours()).padStart(2, "0")}${String(now.getUTCMinutes()).padStart(2, "0")}`;
  return `${uid}_${stamp}`;
}

async function checkAndConsumeRateLimit(uid: string): Promise<void> {
  const ref = firestore.collection("moderationRateLimits").doc(rateLimitBucketId(uid, new Date()));
  const limited = await firestore.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const currentCount = (snap.data()?.count as number | undefined) ?? 0;
    if (currentCount >= RATE_LIMIT_PER_MINUTE) return true;
    tx.set(ref, { count: currentCount + 1, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    return false;
  });
  if (limited) {
    throw new ModerateBuzzMessageRateLimitError("Too many moderation requests — try again shortly.");
  }
}

/**
 * Exported separately from the callable wrapper (matching
 * `recordEngagementHandler`'s pattern) so it's directly unit-testable
 * against the Firestore emulator, with [provider] injectable — tests use
 * [FakeModerationProvider] and never need a Gemini key.
 */
export async function moderateBuzzMessageHandler(
  uid: string,
  rawInput: unknown,
  provider: ModerationProvider,
  isModerator = false,
): Promise<ModerateBuzzMessageResponse> {
  const parsed = ModerateBuzzMessageRequestSchema.safeParse(rawInput);
  if (!parsed.success) {
    throw new ModerateBuzzMessageValidationError(parsed.error.issues.map((issue) => issue.message).join("; "));
  }
  const { channelId, messageId } = parsed.data;

  const messageRef = firestore
    .collection("buzzChannels")
    .doc(channelId)
    .collection("messages")
    .doc(messageId);
  const messageSnap = await messageRef.get();
  if (!messageSnap.exists) {
    throw new ModerateBuzzMessageNotFoundError(`Message ${messageId} in channel ${channelId} does not exist`);
  }
  const messageData = messageSnap.data() ?? {};

  if (!isModerator && messageData.authorUid !== uid) {
    throw new ModerateBuzzMessageForbiddenError("Only the message's author or a moderator may request a moderation check.");
  }

  await checkAndConsumeRateLimit(uid);

  const result = await provider.moderate({
    text: (messageData.text as string | undefined) ?? null,
    imageUrl: (messageData.imageUrl as string | undefined) ?? null,
  });

  if (result.label === "safe") {
    return { status: "approved", labels: [], rejectionReason: null };
  }

  if (result.label === "uncertain") {
    await firestore.collection("moderationQueue").add({
      channelId,
      messageId,
      label: result.label,
      confidence: result.confidence,
      createdAt: FieldValue.serverTimestamp(),
    });
    return { status: "approved", labels: ["uncertain"], rejectionReason: null };
  }

  if (result.label === "off_topic") {
    await messageRef.update({ moderationLabels: FieldValue.arrayUnion("off_topic") });
    return { status: "approved", labels: ["off_topic"], rejectionReason: null };
  }

  if (REJECTING_LABELS.has(result.label)) {
    await messageRef.update({
      moderationStatus: "hidden",
      moderationLabels: FieldValue.arrayUnion(result.label),
    });
    return {
      status: "hidden",
      labels: [result.label],
      rejectionReason: REJECTION_REASONS[result.label] ?? "This message was hidden by automated moderation.",
    };
  }

  // Unreached given MODERATION_LABELS is exhaustive, but never fail open on an unrecognized label.
  return { status: "approved", labels: [], rejectionReason: null };
}

export const moderateBuzzMessage = onCall(
  {
    enforceAppCheck: environment.enforceAppCheck,
    secrets: [geminiApiKeySecret],
  },
  async (request: CallableRequest<unknown>): Promise<ModerateBuzzMessageResponse> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }

    const isModerator = request.auth.token?.moderator === true;
    const provider = environment.isEmulator
      ? new FakeModerationProvider()
      : new GeminiModerationProvider(geminiApiKeySecret.value());

    try {
      const result = await moderateBuzzMessageHandler(request.auth.uid, request.data, provider, isModerator);
      logger.info("moderateBuzzMessage invoked", { status: result.status, labels: result.labels });
      return result;
    } catch (error) {
      if (error instanceof ModerateBuzzMessageValidationError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      if (error instanceof ModerateBuzzMessageNotFoundError) {
        throw new HttpsError("not-found", "That message no longer exists.");
      }
      if (error instanceof ModerateBuzzMessageForbiddenError) {
        throw new HttpsError("permission-denied", error.message);
      }
      if (error instanceof ModerateBuzzMessageRateLimitError) {
        throw new HttpsError("resource-exhausted", error.message);
      }
      logger.error("moderateBuzzMessage failed", {
        message: error instanceof Error ? error.message : "unknown error",
      });
      throw new HttpsError("internal", "Couldn't check this message.");
    }
  },
);
