/**
 * Moderator/admin-only callable: triage a `reports/{reportId}` document
 * (dismiss/hide/remove/restore/escalate/suspend user/reactivate user/add
 * note/mark duplicate) — see `services/admin/reportResolution.ts` for the
 * full action semantics. **Not exported from `functions/src/index.ts`**
 * (this chunk's ownership boundary — see
 * `feature/admin/INTEGRATION_REQUIREMENTS.md` for the exact export line)
 * and **not deployed in this environment** (Firebase Spark plan — same
 * constraint as every other callable in this repo, see
 * `recordEngagement.ts`'s doc comment). Built and tested against the
 * Firestore emulator so it's ready to deploy the moment both an admin UI
 * ships and the project upgrades to Blaze.
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions/v2";
import { environment } from "../../config/environment";
import { ResolveReportRequestSchema, type ResolveReportResponse } from "../../contracts/admin/schemas";
import {
  actorRolesFromRequest,
  actorRoleLabels,
  assertIsModerator,
  assertIsAdmin,
  AdminAuthorizationError,
} from "../../services/admin/roleChecks";
import {
  resolveReportHandler,
  ReportNotFoundError,
  ReportResolutionValidationError,
} from "../../services/admin/reportResolution";
import { SelfSuspensionConfirmationRequiredError } from "../../services/admin/accountSuspension";

export class ResolveReportValidationError extends Error {}

/** Exported separately from the callable wrapper so it's directly unit-testable against the Firestore emulator. */
export async function resolveReportCallableHandler(
  actorUid: string,
  actorRoleLabelsList: readonly string[],
  rawInput: unknown,
): Promise<ResolveReportResponse> {
  const parsed = ResolveReportRequestSchema.safeParse(rawInput);
  if (!parsed.success) {
    throw new ResolveReportValidationError(parsed.error.issues.map((issue) => issue.message).join("; "));
  }
  return resolveReportHandler({
    actorUid,
    actorRoleLabels: actorRoleLabelsList,
    reportId: parsed.data.reportId,
    action: parsed.data.action,
    note: parsed.data.note,
    duplicateOfReportId: parsed.data.duplicateOfReportId,
    suspensionExpiresAt: parsed.data.suspensionExpiresAt,
    confirmSelfSuspension: parsed.data.confirmSelfSuspension,
  });
}

export const resolveReport = onCall(
  { enforceAppCheck: environment.enforceAppCheck },
  async (request: CallableRequest<unknown>): Promise<ResolveReportResponse> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }
    const roles = actorRolesFromRequest(request);
    try {
      assertIsModerator(roles);
      // Suspending/reactivating a reported user is the most consequential
      // report action — require admin here too, matching the standalone
      // `suspendAccount`/`reactivateAccount` callables' own gate, even
      // though every other report action only needs moderator
      // (ADMIN_OPERATIONS.md: "Moderator permissions may be narrower than
      // admin permissions").
      const requestData = request.data as { action?: string } | null;
      if (requestData?.action === "suspend_user" || requestData?.action === "reactivate_user") {
        assertIsAdmin(roles);
      }
      const result = await resolveReportCallableHandler(request.auth.uid, actorRoleLabels(roles), request.data);
      logger.info("resolveReport invoked", { reportId: result.reportId, action: result.action });
      return result;
    } catch (error) {
      if (error instanceof AdminAuthorizationError) {
        throw new HttpsError("permission-denied", error.message);
      }
      if (error instanceof ResolveReportValidationError || error instanceof ReportResolutionValidationError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      if (error instanceof ReportNotFoundError) {
        throw new HttpsError("not-found", "That report no longer exists.");
      }
      if (error instanceof SelfSuspensionConfirmationRequiredError) {
        throw new HttpsError("failed-precondition", error.message);
      }
      logger.error("resolveReport failed", { message: error instanceof Error ? error.message : "unknown error" });
      throw new HttpsError("internal", "Couldn't resolve that report.");
    }
  },
);
