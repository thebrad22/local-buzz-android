/**
 * Admin-only callable: write the public `appConfig/default` document (the
 * remote-config/maintenance-mode/minimum-version values `core/config/`
 * reads on the Android side). The only writer — `firestore.rules` denies
 * every client write to `appConfig` unconditionally
 * (`allow write: if false;`), so this is required for maintenance mode or
 * any other admin-configurable value to ever change. Unknown keys are
 * silently ignored; known keys are type/bounds-validated and numeric
 * values clamped — see `services/config/remoteConfigValidation.ts`.
 * **Not exported from `functions/src/index.ts`** (this chunk's ownership
 * boundary) and **not deployed in this environment** (Firebase Spark
 * plan).
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions/v2";
import { FieldValue } from "firebase-admin/firestore";
import { firestore } from "../../config/firebaseAdmin";
import { environment } from "../../config/environment";
import { AppConfigUpdateSchema, type UpdateAppConfigResponse } from "../../contracts/admin/schemas";
import { actorRolesFromRequest, actorRoleLabels, assertIsAdmin, AdminAuthorizationError } from "../../services/admin/roleChecks";
import { clampAndValidateConfigValues } from "../../services/config/remoteConfigValidation";
import { writeAuditLogInTransaction } from "../../services/admin/auditLog";

export class UpdateAppConfigValidationError extends Error {}

const APP_CONFIG_DOC_ID = "default";

export async function updateAppConfigCallableHandler(
  actorUid: string,
  actorRoleLabelsList: readonly string[],
  rawInput: unknown,
): Promise<UpdateAppConfigResponse> {
  const parsed = AppConfigUpdateSchema.safeParse(rawInput);
  if (!parsed.success) {
    throw new UpdateAppConfigValidationError(parsed.error.issues.map((issue) => issue.message).join("; "));
  }
  const { accepted, rejectedKeys } = clampAndValidateConfigValues(parsed.data.values);

  const ref = firestore.collection("appConfig").doc(APP_CONFIG_DOC_ID);
  await firestore.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const beforeValues = (snap.data()?.values as Record<string, unknown> | undefined) ?? {};

    tx.set(
      ref,
      {
        schemaVersion: 1,
        isPublic: true,
        values: { ...beforeValues, ...accepted },
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true },
    );

    writeAuditLogInTransaction(tx, {
      actorUid,
      actorRoles: actorRoleLabelsList,
      actionType: "app_config_updated",
      entityType: "appConfig",
      entityId: APP_CONFIG_DOC_ID,
      afterSummary: `updated: ${Object.keys(accepted).join(", ") || "(none)"}`,
      reason: rejectedKeys.length > 0 ? `rejected: ${rejectedKeys.join(", ")}` : null,
    });
  });

  return { updatedKeys: Object.keys(accepted), rejectedKeys };
}

export const updateAppConfig = onCall(
  { enforceAppCheck: environment.enforceAppCheck },
  async (request: CallableRequest<unknown>): Promise<UpdateAppConfigResponse> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }
    const roles = actorRolesFromRequest(request);
    try {
      assertIsAdmin(roles);
      const result = await updateAppConfigCallableHandler(request.auth.uid, actorRoleLabels(roles), request.data);
      logger.info("updateAppConfig invoked", { updatedKeys: result.updatedKeys, rejectedKeys: result.rejectedKeys });
      return result;
    } catch (error) {
      if (error instanceof AdminAuthorizationError) {
        throw new HttpsError("permission-denied", error.message);
      }
      if (error instanceof UpdateAppConfigValidationError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      logger.error("updateAppConfig failed", { message: error instanceof Error ? error.message : "unknown error" });
      throw new HttpsError("internal", "Couldn't update app configuration.");
    }
  },
);
