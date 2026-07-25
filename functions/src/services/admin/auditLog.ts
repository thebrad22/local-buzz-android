/**
 * Immutable admin audit trail writer (`adminAuditLogs/{logId}` —
 * `ADMIN_OPERATIONS.md`'s "Audit log" section). Every admin mutation this
 * chunk's own handlers perform writes exactly one of these *inside the same
 * transaction* as the mutation itself, so the audit record and the change
 * it describes can never disagree or be silently skipped. `firestore.rules`
 * denies every client write to this collection (`allow write: if false;`,
 * matching `entitlements`/`analyticsDaily`'s server-only-write pattern) —
 * the Admin SDK is the only writer, ever.
 */
import { firestore } from "../../config/firebaseAdmin";
import { FieldValue, type Transaction } from "firebase-admin/firestore";
import type { AdminAuditActionType } from "../../contracts/admin/schemas";

const SCHEMA_VERSION = 1;

export interface AuditLogEntryInput {
  readonly actorUid: string;
  readonly actorRoles: readonly string[];
  readonly actionType: AdminAuditActionType;
  readonly entityType: string;
  readonly entityId: string;
  readonly beforeSummary?: string | null | undefined;
  readonly afterSummary?: string | null | undefined;
  readonly reason?: string | null | undefined;
  readonly requestId?: string | null | undefined;
}

/** Pure — builds the plain-object doc body, no I/O, so its exact shape is
 * directly unit-testable without a Firestore emulator. */
export function buildAuditLogDoc(input: AuditLogEntryInput): Record<string, unknown> {
  return {
    schemaVersion: SCHEMA_VERSION,
    actorUid: input.actorUid,
    actorRoles: input.actorRoles,
    actionType: input.actionType,
    entityType: input.entityType,
    entityId: input.entityId,
    beforeSummary: input.beforeSummary ?? null,
    afterSummary: input.afterSummary ?? null,
    reason: input.reason ?? null,
    requestId: input.requestId ?? null,
    createdAt: FieldValue.serverTimestamp(),
  };
}

/** Writes inside an existing transaction — use this from every transactional admin handler. */
export function writeAuditLogInTransaction(tx: Transaction, input: AuditLogEntryInput): void {
  const ref = firestore.collection("adminAuditLogs").doc();
  tx.set(ref, buildAuditLogDoc(input));
}

/** Non-transactional variant — used only by the standalone
 * `recordAdminAuditLog` callable for actions performed by a callable this
 * chunk doesn't own (see that callable's doc comment for why this is a
 * best-effort, non-atomic fallback rather than the norm). */
export async function writeAuditLog(input: AuditLogEntryInput): Promise<string> {
  const ref = firestore.collection("adminAuditLogs").doc();
  await ref.set(buildAuditLogDoc(input));
  return ref.id;
}
