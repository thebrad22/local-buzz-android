/**
 * Protected engagement-analytics callable (`ENGAGEMENT_ANALYTICS.md`). The
 * Android client never writes `analyticsDaily` directly (denied by
 * `firestore.rules`) — this is the only writer, always through the Admin
 * SDK. **Not deployed in this environment**: this project runs on the
 * Firebase Spark plan, which cannot host any Cloud Function at all (the
 * same situation as `provisionUserProfile.ts` — see that file's doc
 * comment and SECURITY.md §1.1). Built and tested here so it's ready to
 * deploy the moment the project upgrades to Blaze; until then, Android's
 * `EngagementRepositoryImpl` calls fail with `UNAVAILABLE`/network errors
 * in production, which every call site treats as non-fatal, fire-and-forget
 * (`domain/repository/EngagementRepository.kt`'s doc comment).
 *
 * Validated with Zod (this is the first callable in this project to need
 * real external-shaped input validation — `provisionUserProfile` only
 * takes an optional display name string, sanitized by hand).
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions/v2";
import { FieldValue } from "firebase-admin/firestore";
import { z } from "zod";
import { environment } from "../../config/environment";
import { firestore } from "../../config/firebaseAdmin";

const ENTITY_TYPES = ["event", "special", "business"] as const;
type EntityType = (typeof ENTITY_TYPES)[number];

const ACTION_TYPES = [
  "detail_view", "save", "unsave", "share", "directions", "calendar_open",
  "ticket_open", "source_open", "offer_open", "coupon_copy", "phone_open",
  "website_open", "social_open", "report_submitted",
] as const;
type ActionType = (typeof ACTION_TYPES)[number];

const ENTITY_COLLECTION: Record<EntityType, string> = {
  event: "events",
  special: "specials",
  business: "businesses",
};

/** Maps each protected action to the exact `AnalyticsDailyDoc` counter
 * field it increments — see `types/backendCollections.ts`. */
const AGGREGATE_FIELD: Record<ActionType, string> = {
  detail_view: "detailViews",
  save: "saves",
  unsave: "unsaves",
  share: "shares",
  directions: "directions",
  calendar_open: "calendarOpens",
  ticket_open: "ticketOpens",
  source_open: "sourceOpens",
  offer_open: "offerOpens",
  coupon_copy: "couponCopies",
  phone_open: "phoneOpens",
  website_open: "websiteOpens",
  social_open: "socialOpens",
  report_submitted: "reports",
};

const RATE_LIMIT_PER_MINUTE = 60;

const RecordEngagementRequestSchema = z.object({
  entityType: z.enum(ENTITY_TYPES),
  entityId: z.string().min(1).max(200),
  actionType: z.enum(ACTION_TYPES),
  businessId: z.string().min(1).max(200).optional(),
  idempotencyKey: z.string().min(1).max(300).optional(),
});

export type RecordEngagementRequest = z.infer<typeof RecordEngagementRequestSchema>;

export interface RecordEngagementResponse {
  /** False only when [idempotencyKey] matched an already-processed call —
   * the aggregate was NOT incremented a second time, but this still isn't
   * an error (the accompanying user-visible action already happened once). */
  readonly recorded: boolean;
}

export class RecordEngagementValidationError extends Error {}
export class RecordEngagementNotFoundError extends Error {}
export class RecordEngagementRateLimitError extends Error {}

function yyyyMmDdUtc(date: Date): string {
  return date.toISOString().slice(0, 10); // yyyy-MM-dd
}

/**
 * Exported separately from the callable wrapper (matching
 * `provisionUserProfileHandler`'s pattern) so it's directly unit-testable
 * against the Firestore emulator without needing the Functions emulator.
 */
export async function recordEngagementHandler(uid: string, rawInput: unknown): Promise<RecordEngagementResponse> {
  const parsed = RecordEngagementRequestSchema.safeParse(rawInput);
  if (!parsed.success) {
    throw new RecordEngagementValidationError(parsed.error.issues.map((issue) => issue.message).join("; "));
  }
  const { entityType, entityId, actionType, businessId, idempotencyKey } = parsed.data;

  const entitySnap = await firestore.collection(ENTITY_COLLECTION[entityType]).doc(entityId).get();
  if (!entitySnap.exists) {
    throw new RecordEngagementNotFoundError(`${entityType} ${entityId} does not exist`);
  }

  const now = new Date();
  const dateKey = yyyyMmDdUtc(now);
  const aggregateId = `${entityType}_${entityId}_${dateKey.replace(/-/g, "")}`;
  const aggregateRef = firestore.collection("analyticsDaily").doc(aggregateId);

  const rateLimitBucket = `${uid}_${dateKey.replace(/-/g, "")}${String(now.getUTCHours()).padStart(2, "0")}${String(now.getUTCMinutes()).padStart(2, "0")}`;
  const rateLimitRef = firestore.collection("engagementRateLimits").doc(rateLimitBucket);

  const dedupRef = idempotencyKey ? firestore.collection("analyticsDedup").doc(idempotencyKey) : null;

  const outcome = await firestore.runTransaction(async (tx) => {
    const [rateLimitSnap, dedupSnap] = await Promise.all([
      tx.get(rateLimitRef),
      dedupRef ? tx.get(dedupRef) : Promise.resolve(null),
    ]);

    const currentCount = (rateLimitSnap.data()?.count as number | undefined) ?? 0;
    if (currentCount >= RATE_LIMIT_PER_MINUTE) {
      return { rateLimited: true, deduped: false };
    }
    tx.set(rateLimitRef, { count: currentCount + 1, updatedAt: FieldValue.serverTimestamp() }, { merge: true });

    if (dedupRef && dedupSnap?.exists) {
      return { rateLimited: false, deduped: true };
    }
    if (dedupRef) {
      tx.set(dedupRef, { createdAt: FieldValue.serverTimestamp() });
    }

    tx.set(
      aggregateRef,
      {
        entityType,
        entityId,
        businessId: businessId ?? null,
        date: dateKey,
        [AGGREGATE_FIELD[actionType]]: FieldValue.increment(1),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true },
    );
    return { rateLimited: false, deduped: false };
  });

  if (outcome.rateLimited) {
    throw new RecordEngagementRateLimitError("Too many engagement events — try again shortly.");
  }
  return { recorded: !outcome.deduped };
}

export const recordEngagement = onCall(
  {
    enforceAppCheck: environment.enforceAppCheck,
  },
  async (request: CallableRequest<unknown>): Promise<RecordEngagementResponse> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }

    try {
      const result = await recordEngagementHandler(request.auth.uid, request.data);
      logger.info("recordEngagement invoked", { recorded: result.recorded });
      return result;
    } catch (error) {
      if (error instanceof RecordEngagementValidationError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      if (error instanceof RecordEngagementNotFoundError) {
        throw new HttpsError("not-found", "That item no longer exists.");
      }
      if (error instanceof RecordEngagementRateLimitError) {
        throw new HttpsError("resource-exhausted", error.message);
      }
      logger.error("recordEngagement failed", {
        message: error instanceof Error ? error.message : "unknown error",
      });
      throw new HttpsError("internal", "Couldn't record engagement.");
    }
  },
);
