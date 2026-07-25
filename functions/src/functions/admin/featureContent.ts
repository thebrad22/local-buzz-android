/**
 * Admin-only callable: mark an event/special/business as editorially
 * featured. See `services/admin/contentFeature.ts`'s doc comment for the
 * known `featured`-field-on-Kotlin-model gap. **Not exported from
 * `functions/src/index.ts`** (this chunk's ownership boundary) and **not
 * deployed in this environment** (Firebase Spark plan).
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions/v2";
import { environment } from "../../config/environment";
import { FeatureContentRequestSchema, type FeatureContentResponse } from "../../contracts/admin/schemas";
import { actorRolesFromRequest, actorRoleLabels, assertIsAdmin, AdminAuthorizationError } from "../../services/admin/roleChecks";
import { setContentFeaturedHandler, FeaturableEntityNotFoundError } from "../../services/admin/contentFeature";

export class FeatureContentValidationError extends Error {}

export async function featureContentCallableHandler(
  actorUid: string,
  actorRoleLabelsList: readonly string[],
  rawInput: unknown,
): Promise<FeatureContentResponse> {
  const parsed = FeatureContentRequestSchema.safeParse(rawInput);
  if (!parsed.success) {
    throw new FeatureContentValidationError(parsed.error.issues.map((issue) => issue.message).join("; "));
  }
  return setContentFeaturedHandler({
    actorUid,
    actorRoleLabels: actorRoleLabelsList,
    entityType: parsed.data.entityType,
    entityId: parsed.data.entityId,
    featured: true,
  });
}

export const featureContent = onCall(
  { enforceAppCheck: environment.enforceAppCheck },
  async (request: CallableRequest<unknown>): Promise<FeatureContentResponse> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }
    const roles = actorRolesFromRequest(request);
    try {
      assertIsAdmin(roles);
      const result = await featureContentCallableHandler(request.auth.uid, actorRoleLabels(roles), request.data);
      logger.info("featureContent invoked", { entityType: result.entityType, entityId: result.entityId });
      return result;
    } catch (error) {
      if (error instanceof AdminAuthorizationError) {
        throw new HttpsError("permission-denied", error.message);
      }
      if (error instanceof FeatureContentValidationError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      if (error instanceof FeaturableEntityNotFoundError) {
        throw new HttpsError("not-found", "That content no longer exists.");
      }
      logger.error("featureContent failed", { message: error instanceof Error ? error.message : "unknown error" });
      throw new HttpsError("internal", "Couldn't feature that content.");
    }
  },
);
