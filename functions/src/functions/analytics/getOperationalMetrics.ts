/**
 * Admin-only callable: aggregated, privacy-safe operational metrics over a
 * bounded lookback window (default 7 days) — see
 * `services/analytics/operationalMetrics.ts`. **Not exported from
 * `functions/src/index.ts`** (this chunk's ownership boundary) and **not
 * deployed in this environment** (Firebase Spark plan).
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions/v2";
import { environment } from "../../config/environment";
import { OperationalMetricsRequestSchema, type OperationalMetricsResponse } from "../../contracts/admin/schemas";
import { actorRolesFromRequest, assertIsAdmin, AdminAuthorizationError } from "../../services/admin/roleChecks";
import { getOperationalMetricsCounters } from "../../services/analytics/operationalMetrics";

export class GetOperationalMetricsValidationError extends Error {}

const DEFAULT_WINDOW_DAYS = 7;

export const getOperationalMetrics = onCall(
  { enforceAppCheck: environment.enforceAppCheck },
  async (request: CallableRequest<unknown>): Promise<OperationalMetricsResponse> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }
    const roles = actorRolesFromRequest(request);
    try {
      assertIsAdmin(roles);
      const parsed = OperationalMetricsRequestSchema.safeParse(request.data ?? {});
      if (!parsed.success) {
        throw new GetOperationalMetricsValidationError(parsed.error.issues.map((issue) => issue.message).join("; "));
      }
      const windowDays = parsed.data.days ?? DEFAULT_WINDOW_DAYS;
      const counters = await getOperationalMetricsCounters(windowDays);
      return { windowDays, ...counters, generatedAt: new Date().toISOString() };
    } catch (error) {
      if (error instanceof AdminAuthorizationError) {
        throw new HttpsError("permission-denied", error.message);
      }
      if (error instanceof GetOperationalMetricsValidationError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      logger.error("getOperationalMetrics failed", { message: error instanceof Error ? error.message : "unknown error" });
      throw new HttpsError("internal", "Couldn't load operational metrics.");
    }
  },
);
