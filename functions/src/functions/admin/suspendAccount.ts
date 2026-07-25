/**
 * Admin-only callable: suspend a user account. This is the ONLY way
 * `users/{uid}.accountStatus` can change to `suspended` — `firestore.rules`
 * has no admin bypass on `users/{uid}` (unlike businesses/events/specials),
 * see `services/admin/accountSuspension.ts`'s doc comment. **Not exported
 * from `functions/src/index.ts`** (this chunk's ownership boundary) and
 * **not deployed in this environment** (Firebase Spark plan) — see
 * `recordEngagement.ts`'s doc comment for the shared constraint.
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions/v2";
import { environment } from "../../config/environment";
import { SuspendAccountRequestSchema, type SuspendAccountResponse } from "../../contracts/admin/schemas";
import { actorRolesFromRequest, actorRoleLabels, assertIsAdmin, AdminAuthorizationError } from "../../services/admin/roleChecks";
import {
  suspendAccountHandler,
  AccountNotFoundError,
  SelfSuspensionConfirmationRequiredError,
} from "../../services/admin/accountSuspension";

export class SuspendAccountValidationError extends Error {}

/** Exported separately from the callable wrapper so it's directly unit-testable against the Firestore emulator. */
export async function suspendAccountCallableHandler(
  actorUid: string,
  actorRoleLabelsList: readonly string[],
  rawInput: unknown,
): Promise<SuspendAccountResponse> {
  const parsed = SuspendAccountRequestSchema.safeParse(rawInput);
  if (!parsed.success) {
    throw new SuspendAccountValidationError(parsed.error.issues.map((issue) => issue.message).join("; "));
  }
  return suspendAccountHandler({
    actorUid,
    actorRoleLabels: actorRoleLabelsList,
    targetUid: parsed.data.targetUid,
    reason: parsed.data.reason,
    expiresAt: parsed.data.expiresAt,
    note: parsed.data.note,
    confirmSelfSuspension: parsed.data.confirmSelfSuspension,
  });
}

export const suspendAccount = onCall(
  { enforceAppCheck: environment.enforceAppCheck },
  async (request: CallableRequest<unknown>): Promise<SuspendAccountResponse> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }
    const roles = actorRolesFromRequest(request);
    try {
      // Admin-only (not moderator) — suspension is the most consequential
      // account action this chunk exposes; moderator permissions stay
      // narrower than admin's per `ADMIN_OPERATIONS.md`.
      assertIsAdmin(roles);
      const result = await suspendAccountCallableHandler(request.auth.uid, actorRoleLabels(roles), request.data);
      logger.info("suspendAccount invoked", { targetUid: result.targetUid });
      return result;
    } catch (error) {
      if (error instanceof AdminAuthorizationError) {
        throw new HttpsError("permission-denied", error.message);
      }
      if (error instanceof SuspendAccountValidationError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      if (error instanceof AccountNotFoundError) {
        throw new HttpsError("not-found", "That account no longer exists.");
      }
      if (error instanceof SelfSuspensionConfirmationRequiredError) {
        throw new HttpsError("failed-precondition", error.message);
      }
      logger.error("suspendAccount failed", { message: error instanceof Error ? error.message : "unknown error" });
      throw new HttpsError("internal", "Couldn't suspend that account.");
    }
  },
);
