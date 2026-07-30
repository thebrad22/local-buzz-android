/**
 * Account suspension/reactivation — the one path that can change
 * `users/{uid}.accountStatus` outside the (owner-excluded) field allowlist
 * `firestore.rules` enforces. Unlike businesses/events/specials, `users`
 * has **no** `isAdmin()` bypass in `firestore.rules` today (`SECURITY.md`
 * §2/§9) — this Admin-SDK callable is therefore the ONLY way this
 * transition can happen at all, not just the trusted/preferred one.
 *
 * Also revokes the target's existing refresh tokens on suspend, forcing
 * every active session to re-authenticate and pick up the new
 * `accountStatus` immediately rather than waiting for its current ID token
 * to expire naturally (~1 hour) — `AccountStatusScreen` (Chunk 4) already
 * blocks a suspended account once it observes the updated document.
 */
import { auth, firestore } from "../../config/firebaseAdmin";
import { logger } from "firebase-functions/v2";
import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { writeAuditLogInTransaction } from "./auditLog";

export class AccountNotFoundError extends Error {}
export class SelfSuspensionConfirmationRequiredError extends Error {}

export interface SuspendAccountInput {
  readonly actorUid: string;
  readonly actorRoleLabels: readonly string[];
  readonly targetUid: string;
  readonly reason: string;
  readonly expiresAt?: string | undefined;
  readonly note?: string | undefined;
  readonly confirmSelfSuspension?: boolean | undefined;
}

export interface ReactivateAccountInput {
  readonly actorUid: string;
  readonly actorRoleLabels: readonly string[];
  readonly targetUid: string;
  readonly note?: string | undefined;
}

export interface AccountStatusResult {
  readonly targetUid: string;
  readonly accountStatus: string;
}

/** Pure — an admin suspending their own account needs an explicit,
 * elevated confirmation flag rather than being silently allowed or
 * silently blocked. Exported for direct unit testing. */
export function assertNotSelfSuspensionWithoutConfirmation(
  actorUid: string,
  targetUid: string,
  confirmed: boolean | undefined,
): void {
  if (actorUid === targetUid && confirmed !== true) {
    throw new SelfSuspensionConfirmationRequiredError(
      "Suspending your own account requires explicit confirmation (confirmSelfSuspension: true).",
    );
  }
}

export async function suspendAccountHandler(input: SuspendAccountInput): Promise<AccountStatusResult> {
  assertNotSelfSuspensionWithoutConfirmation(input.actorUid, input.targetUid, input.confirmSelfSuspension);

  // Parsed once outside the transaction so a malformed value fails fast
  // with a clear error rather than partway through a Firestore write.
  const suspensionExpiresAt = input.expiresAt ? Timestamp.fromDate(new Date(input.expiresAt)) : null;

  const userRef = firestore.collection("users").doc(input.targetUid);
  await firestore.runTransaction(async (tx) => {
    const snap = await tx.get(userRef);
    if (!snap.exists) {
      throw new AccountNotFoundError(`User ${input.targetUid} does not exist`);
    }
    const beforeStatus = (snap.data()?.accountStatus as string | undefined) ?? "unknown";

    tx.update(userRef, {
      accountStatus: "suspended",
      // Persisted (not just decorative audit-log text) so a temporary
      // suspension can actually be auto-lifted — see
      // `reactivateExpiredSuspensions.ts`, the scheduled function that reads
      // this field. `null` for an indefinite suspension.
      suspensionExpiresAt,
      updatedAt: FieldValue.serverTimestamp(),
    });

    writeAuditLogInTransaction(tx, {
      actorUid: input.actorUid,
      actorRoles: input.actorRoleLabels,
      actionType: "account_suspended",
      entityType: "user",
      entityId: input.targetUid,
      beforeSummary: `accountStatus=${beforeStatus}`,
      afterSummary: `accountStatus=suspended${input.expiresAt ? ` until ${input.expiresAt}` : ""}`,
      reason: input.reason,
    });
  });

  // Best-effort — force re-auth everywhere. A transient failure here does
  // NOT roll back the Firestore status change above (that field is the
  // operative gate every rules-based/backend check reads); it just means an
  // already-issued token could remain valid for up to its natural ~1 hour
  // expiry instead of being revoked immediately. Logged (not silently
  // swallowed) so an admin/on-call engineer has a trail to notice a
  // revocation that didn't actually happen.
  await auth.revokeRefreshTokens(input.targetUid).catch((error) => {
    logger.warn("suspendAccount: refresh-token revocation failed, accountStatus write still succeeded", {
      targetUid: input.targetUid,
      message: error instanceof Error ? error.message : "unknown error",
    });
  });

  return { targetUid: input.targetUid, accountStatus: "suspended" };
}

export async function reactivateAccountHandler(input: ReactivateAccountInput): Promise<AccountStatusResult> {
  const userRef = firestore.collection("users").doc(input.targetUid);
  await firestore.runTransaction(async (tx) => {
    const snap = await tx.get(userRef);
    if (!snap.exists) {
      throw new AccountNotFoundError(`User ${input.targetUid} does not exist`);
    }
    const beforeStatus = (snap.data()?.accountStatus as string | undefined) ?? "unknown";

    tx.update(userRef, {
      accountStatus: "active",
      suspensionExpiresAt: null,
      updatedAt: FieldValue.serverTimestamp(),
    });

    writeAuditLogInTransaction(tx, {
      actorUid: input.actorUid,
      actorRoles: input.actorRoleLabels,
      actionType: "account_reactivated",
      entityType: "user",
      entityId: input.targetUid,
      beforeSummary: `accountStatus=${beforeStatus}`,
      afterSummary: "accountStatus=active",
      reason: input.note ?? null,
    });
  });

  return { targetUid: input.targetUid, accountStatus: "active" };
}
