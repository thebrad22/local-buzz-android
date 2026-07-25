/**
 * Owner/manager-only callable: summed engagement counters for one event or
 * special over a date window. The callable-based alternative to a
 * `firestore.rules` change for `analyticsDaily` reads (see
 * `analyticsAggregation.ts`'s doc comment) — works the moment this project
 * can deploy Cloud Functions, no rules change required. **Not exported from
 * `functions/src/index.ts`** and **not deployed** in this environment (Spark
 * plan — see `reviewVerificationRequest.ts`'s doc comment for the same
 * constraint). The Android app's `BusinessAnalyticsDataSource` currently
 * reads `analyticsDaily` directly instead (see
 * `feature/business/INTEGRATION_REQUIREMENTS.md` for which of the two paths
 * — a rules change, or deploying this callable — the project should pick).
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions/v2";
import { environment } from "../../config/environment";
import { AnalyticsSummaryRequestSchema, type AnalyticsSummaryResponse } from "../../contracts/business/schemas";
import { getBusinessAnalyticsSummaryHandler } from "../../services/business/analyticsAggregation";
import { BusinessAuthorizationError, BusinessNotFoundError } from "../../services/business/businessAuthorization";

export class GetBusinessAnalyticsSummaryValidationError extends Error {}

/** Exported separately from the callable wrapper so it's directly unit-testable against the Firestore emulator. */
export async function getBusinessAnalyticsSummaryCallableHandler(
  uid: string,
  rawInput: unknown,
): Promise<AnalyticsSummaryResponse> {
  const parsed = AnalyticsSummaryRequestSchema.safeParse(rawInput);
  if (!parsed.success) {
    throw new GetBusinessAnalyticsSummaryValidationError(parsed.error.issues.map((issue) => issue.message).join("; "));
  }
  return getBusinessAnalyticsSummaryHandler(uid, parsed.data);
}

export const getBusinessAnalyticsSummary = onCall(
  { enforceAppCheck: environment.enforceAppCheck },
  async (request: CallableRequest<unknown>): Promise<AnalyticsSummaryResponse> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }

    try {
      const result = await getBusinessAnalyticsSummaryCallableHandler(request.auth.uid, request.data);
      logger.info("getBusinessAnalyticsSummary invoked", { entityType: result.entityType, entityId: result.entityId });
      return result;
    } catch (error) {
      if (error instanceof GetBusinessAnalyticsSummaryValidationError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      if (error instanceof BusinessNotFoundError) {
        throw new HttpsError("not-found", "That item no longer exists.");
      }
      if (error instanceof BusinessAuthorizationError) {
        throw new HttpsError("permission-denied", "You don't manage this business.");
      }
      logger.error("getBusinessAnalyticsSummary failed", {
        message: error instanceof Error ? error.message : "unknown error",
      });
      throw new HttpsError("internal", "Couldn't load analytics.");
    }
  },
);
