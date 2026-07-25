/**
 * Hide/remove/restore for events, specials, businesses, and buzz messages —
 * `ADMIN_OPERATIONS.md`'s content-operations model:
 *   hidden  = temporarily removed from public discovery (reversible)
 *   removed = moderation removal (reversible only via an explicit restore)
 *   restore = returns the entity to its normal publicly-visible status
 * Reuses each entity's EXISTING status enum rather than adding new boolean
 * fields — events/specials already have `unpublished`/`removed` status
 * values, businesses have `inactive`/`suspended`, and buzz messages already
 * have a dedicated `moderationStatus` field with `hidden`/`removed` values
 * (`DATA_MODEL.md` §7). `firestore.rules` already lets an admin bypass
 * every owner/manager field allowlist on businesses/events/specials
 * (`allow update: if isAdmin() || (...)`); buzz-message `moderationStatus`
 * is excluded from every client allowlist entirely. Either way the Admin
 * SDK bypasses rules regardless, so this is the only path admin-initiated
 * moderation takes for any of these four entity types.
 */
import { firestore } from "../../config/firebaseAdmin";
import { FieldValue } from "firebase-admin/firestore";
import type { AdminContentEntityType, ContentModerationAction } from "../../contracts/admin/schemas";
import { writeAuditLogInTransaction } from "./auditLog";

export class ContentEntityNotFoundError extends Error {}
export class ContentModerationValidationError extends Error {}

const ENTITY_COLLECTION: Record<Exclude<AdminContentEntityType, "buzz_message">, string> = {
  event: "events",
  special: "specials",
  business: "businesses",
};

const STATUS_FIELD: Record<AdminContentEntityType, string> = {
  event: "status",
  special: "status",
  business: "status",
  buzz_message: "moderationStatus",
};

/** action -> new status value, per entity type. Pure lookup table — the one
 * source of truth for the hide/remove/restore mapping documented above. */
const TARGET_STATUS: Record<AdminContentEntityType, Record<ContentModerationAction, string>> = {
  event: { hide: "unpublished", remove: "removed", restore: "published" },
  special: { hide: "unpublished", remove: "removed", restore: "published" },
  business: { hide: "inactive", remove: "suspended", restore: "active" },
  buzz_message: { hide: "hidden", remove: "removed", restore: "approved" },
};

/** Pure — resolves the target status for an action. Exported for direct
 * unit testing without Firestore. */
export function planContentModerationStatus(entityType: AdminContentEntityType, action: ContentModerationAction): string {
  return TARGET_STATUS[entityType][action];
}

function auditActionType(action: ContentModerationAction): "content_hidden" | "content_removed" | "content_restored" {
  if (action === "hide") return "content_hidden";
  if (action === "remove") return "content_removed";
  return "content_restored";
}

function entityDocRef(entityType: AdminContentEntityType, entityId: string, channelId: string | undefined) {
  if (entityType === "buzz_message") {
    if (!channelId) {
      throw new ContentModerationValidationError("channelId is required for buzz_message moderation");
    }
    return firestore.collection("buzzChannels").doc(channelId).collection("messages").doc(entityId);
  }
  return firestore.collection(ENTITY_COLLECTION[entityType]).doc(entityId);
}

export interface ModerateContentInput {
  readonly actorUid: string;
  readonly actorRoleLabels: readonly string[];
  readonly entityType: AdminContentEntityType;
  readonly entityId: string;
  readonly channelId?: string | undefined;
  readonly action: ContentModerationAction;
  readonly reason?: string | undefined;
}

export interface ModerateContentResult {
  readonly entityType: AdminContentEntityType;
  readonly entityId: string;
  readonly newStatus: string;
}

export async function moderateContentHandler(input: ModerateContentInput): Promise<ModerateContentResult> {
  const ref = entityDocRef(input.entityType, input.entityId, input.channelId);
  const statusField = STATUS_FIELD[input.entityType];
  const newStatus = planContentModerationStatus(input.entityType, input.action);

  await firestore.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists) {
      throw new ContentEntityNotFoundError(`${input.entityType} ${input.entityId} does not exist`);
    }
    const beforeStatus = (snap.data()?.[statusField] as string | undefined) ?? "unknown";

    const update: Record<string, unknown> = { [statusField]: newStatus, updatedAt: FieldValue.serverTimestamp() };
    if (input.entityType === "buzz_message" && input.action !== "restore") {
      update.moderationLabels = FieldValue.arrayUnion(`admin_${input.action}`);
    }
    tx.update(ref, update);

    writeAuditLogInTransaction(tx, {
      actorUid: input.actorUid,
      actorRoles: input.actorRoleLabels,
      actionType: auditActionType(input.action),
      entityType: input.entityType,
      entityId: input.entityId,
      beforeSummary: `${statusField}=${beforeStatus}`,
      afterSummary: `${statusField}=${newStatus}`,
      reason: input.reason ?? null,
    });
  });

  return { entityType: input.entityType, entityId: input.entityId, newStatus };
}
