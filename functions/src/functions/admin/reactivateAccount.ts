/**
 * Admin-only callable: reactivate a suspended user account — the reverse of
 * `suspendAccount.ts`. Never deletes the account; only flips
 * `accountStatus` back to `active`. **Not exported from
 * `functions/src/index.ts`** (this chunk's ownership boundary) and **not
 * deployed in this environment** (Firebase Spark plan) — see
 * `recordEngagement.ts`'s doc comment for the shared constraint.
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions/v2";
import { environment } from "../../config/environment";
import { ReactivateAccountRequestSchema, type ReactivateAccountResponse } from "../../contracts/admin/schemas";
import { actorRolesFromRequest, actorRoleLabels, assertIsAdmin, AdminAuthorizationError } from "../../services/admin/roleChecks";
import { reactivateAccountHandler, AccountNotFoundError } from "../../services/admin/accountSuspension";

export class ReactivateAccountValidationError extends Error {}

/** Exported separately from the callable wrapper so it's directly unit-testable against the Firestore emulator. */
export async function reactivateAccountCallableHandler(
  actorUid: string,
  actorRoleLabelsList: readonly string[],
  rawInput: unknown,
): Promise<ReactivateAccountResponse> {
  const parsed = ReactivateAccountRequestSchema.safeParse(rawInput);
  if (!parsed.success) {
    throw new ReactivateAccountValidationError(parsed.error.issues.map((issue) => issue.message).join("; "));
  }
  return reactivateAccountHandler({
    actorUid,
    actorRoleLabels: actorRoleLabelsList,
    targetUid: parsed.data.targetUid,
    note: parsed.data.note,
  });
}

export const reactivateAccount = onCall(
  { enforceAppCheck: environment.enforceAppCheck },
  async (request: CallableRequest<unknown>): Promise<ReactivateAccountResponse> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }
    const roles = actorRolesFromRequest(request);
    try {
      assertIsAdmin(roles);
      const result = await reactivateAccountCallableHandler(request.auth.uid, actorRoleLabels(roles), request.data);
      logger.info("reactivateAccount invoked", { targetUid: result.targetUid });
      return result;
    } catch (error) {
      if (error instanceof AdminAuthorizationError) {
        throw new HttpsError("permission-denied", error.message);
      }
      if (error instanceof ReactivateAccountValidationError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      if (error instanceof AccountNotFoundError) {
        throw new HttpsError("not-found", "That account no longer exists.");
      }
      logger.error("reactivateAccount failed", { message: error instanceof Error ? error.message : "unknown error" });
      throw new HttpsError("internal", "Couldn't reactivate that account.");
    }
  },
);
