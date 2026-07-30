/**
 * Moderator/admin-only callable: aggregated dashboard counters (pending
 * verifications, open reports, moderation-queue size, suspended-user
 * count, recently-removed content, maintenance status). Read-only — see
 * `services/admin/dashboardMetrics.ts`. **Not exported from
 * `functions/src/index.ts`** (this chunk's ownership boundary) and **not
 * deployed in this environment** (Firebase Spark plan).
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions/v2";
import { environment } from "../../config/environment";
import type { AdminDashboardResponse } from "../../contracts/admin/schemas";
import { actorRolesFromRequest, assertIsModerator, AdminAuthorizationError } from "../../services/admin/roleChecks";
import { getAdminDashboardCounters } from "../../services/admin/dashboardMetrics";

export const getAdminDashboard = onCall(
  { enforceAppCheck: environment.enforceAppCheck },
  async (request: CallableRequest<unknown>): Promise<AdminDashboardResponse> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }
    const roles = actorRolesFromRequest(request);
    try {
      assertIsModerator(roles);
      const counters = await getAdminDashboardCounters();
      logger.info("getAdminDashboard invoked", { actorUid: request.auth.uid });
      return { ...counters, generatedAt: new Date().toISOString() };
    } catch (error) {
      if (error instanceof AdminAuthorizationError) {
        throw new HttpsError("permission-denied", error.message);
      }
      logger.error("getAdminDashboard failed", { message: error instanceof Error ? error.message : "unknown error" });
      throw new HttpsError("internal", "Couldn't load the admin dashboard.");
    }
  },
);
