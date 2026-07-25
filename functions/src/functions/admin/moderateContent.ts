/**
 * Moderator/admin-only callable: hide/remove/restore an event, special,
 * business, or buzz message — see `services/admin/contentModeration.ts`
 * for the exact status-mapping table. **Not exported from
 * `functions/src/index.ts`** (this chunk's ownership boundary) and **not
 * deployed in this environment** (Firebase Spark plan) — see
 * `recordEngagement.ts`'s doc comment for the shared constraint every
 * callable in this repo carries today.
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions/v2";
import { environment } from "../../config/environment";
import { ModerateContentRequestSchema, type ModerateContentResponse } from "../../contracts/admin/schemas";
import { actorRolesFromRequest, actorRoleLabels, assertIsModerator, AdminAuthorizationError } from "../../services/admin/roleChecks";
import {
  moderateContentHandler,
  ContentEntityNotFoundError,
  ContentModerationValidationError,
} from "../../services/admin/contentModeration";

export class ModerateContentValidationError extends Error {}

/** Exported separately from the callable wrapper so it's directly unit-testable against the Firestore emulator. */
export async function moderateContentCallableHandler(
  actorUid: string,
  actorRoleLabelsList: readonly string[],
  rawInput: unknown,
): Promise<ModerateContentResponse> {
  const parsed = ModerateContentRequestSchema.safeParse(rawInput);
  if (!parsed.success) {
    throw new ModerateContentValidationError(parsed.error.issues.map((issue) => issue.message).join("; "));
  }
  return moderateContentHandler({
    actorUid,
    actorRoleLabels: actorRoleLabelsList,
    entityType: parsed.data.entityType,
    entityId: parsed.data.entityId,
    channelId: parsed.data.channelId,
    action: parsed.data.action,
    reason: parsed.data.reason,
  });
}

export const moderateContent = onCall(
  { enforceAppCheck: environment.enforceAppCheck },
  async (request: CallableRequest<unknown>): Promise<ModerateContentResponse> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }
    const roles = actorRolesFromRequest(request);
    try {
      assertIsModerator(roles);
      const result = await moderateContentCallableHandler(request.auth.uid, actorRoleLabels(roles), request.data);
      logger.info("moderateContent invoked", { entityType: result.entityType, newStatus: result.newStatus });
      return result;
    } catch (error) {
      if (error instanceof AdminAuthorizationError) {
        throw new HttpsError("permission-denied", error.message);
      }
      if (error instanceof ModerateContentValidationError || error instanceof ContentModerationValidationError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      if (error instanceof ContentEntityNotFoundError) {
        throw new HttpsError("not-found", "That content no longer exists.");
      }
      logger.error("moderateContent failed", { message: error instanceof Error ? error.message : "unknown error" });
      throw new HttpsError("internal", "Couldn't moderate that content.");
    }
  },
);
