/**
 * Moderator/admin-only callable: generic audit-log recorder for admin
 * actions performed by a callable this chunk does not own — today that's
 * `reviewVerificationRequest` (business-management chunk) and the
 * moderator-triggered path of `moderateBuzzMessage` (Buzz-moderation
 * chunk), neither of which writes `adminAuditLogs` itself. Every action
 * this chunk's OWN handlers perform (`resolveReport`, `moderateContent`,
 * `suspendAccount`, `reactivateAccount`, `featureContent`,
 * `unfeatureContent`, `updateAppConfig`) writes its audit entry atomically
 * inside the same Firestore transaction as the mutation — this endpoint is
 * a deliberate, **best-effort, non-atomic** fallback only for those two
 * cross-chunk cases, called by the Android admin UI right after the other
 * callable succeeds. See `ADMIN_OPERATIONS.md`'s "Audit log" section and
 * `feature/admin/FEATURE_STATUS.md`'s known-limitations list for the exact
 * gap this covers and why it isn't (and can't cheaply be) atomic. **Not
 * exported from `functions/src/index.ts`** (this chunk's ownership
 * boundary) and **not deployed in this environment** (Firebase Spark plan).
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions/v2";
import { environment } from "../../config/environment";
import { RecordAdminAuditLogRequestSchema, type RecordAdminAuditLogResponse } from "../../contracts/admin/schemas";
import { actorRolesFromRequest, actorRoleLabels, assertIsModerator, AdminAuthorizationError } from "../../services/admin/roleChecks";
import { writeAuditLog } from "../../services/admin/auditLog";

export class RecordAdminAuditLogValidationError extends Error {}

export const recordAdminAuditLog = onCall(
  { enforceAppCheck: environment.enforceAppCheck },
  async (request: CallableRequest<unknown>): Promise<RecordAdminAuditLogResponse> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }
    const roles = actorRolesFromRequest(request);
    try {
      assertIsModerator(roles);
      const parsed = RecordAdminAuditLogRequestSchema.safeParse(request.data);
      if (!parsed.success) {
        throw new RecordAdminAuditLogValidationError(parsed.error.issues.map((issue) => issue.message).join("; "));
      }
      const logId = await writeAuditLog({
        actorUid: request.auth.uid,
        actorRoles: actorRoleLabels(roles),
        actionType: parsed.data.actionType,
        entityType: parsed.data.entityType,
        entityId: parsed.data.entityId,
        beforeSummary: parsed.data.beforeSummary,
        afterSummary: parsed.data.afterSummary,
        reason: parsed.data.reason,
        requestId: parsed.data.requestId,
      });
      logger.info("recordAdminAuditLog invoked", { actionType: parsed.data.actionType, entityType: parsed.data.entityType });
      return { logId };
    } catch (error) {
      if (error instanceof AdminAuthorizationError) {
        throw new HttpsError("permission-denied", error.message);
      }
      if (error instanceof RecordAdminAuditLogValidationError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      logger.error("recordAdminAuditLog failed", { message: error instanceof Error ? error.message : "unknown error" });
      throw new HttpsError("internal", "Couldn't record that audit entry.");
    }
  },
);
