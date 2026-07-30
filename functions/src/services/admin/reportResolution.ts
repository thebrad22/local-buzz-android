/**
 * Report triage — `reports/{reportId}` (`DATA_MODEL.md` §7). `firestore.rules`
 * already lets a moderator/admin update any report field
 * (`allow update: if isModerator();`) and denies delete entirely
 * (`allow delete: if false;`), so a report is only ever resolved by
 * changing its `status`/`resolution`, never removed — this callable is the
 * Admin-SDK path used instead of a direct client write specifically so the
 * same transaction can also (a) act on the reported entity for
 * hide/remove/restore/suspend/reactivate actions and (b) write the
 * `adminAuditLogs` record, neither of which a plain client write could do
 * (both collections are server-only-write).
 *
 * Action -> effect:
 *   dismiss         status=dismissed, no entity change
 *   escalate        status=in_review, no entity change
 *   add_note        status unchanged, appends to `resolution` (see the
 *                   known-limitation note on `planReportResolution` below)
 *   mark_duplicate  status=dismissed, resolution references [duplicateOfReportId]
 *   hide/remove/restore    moderates the reported entity (delegates to
 *                   `contentModeration.ts`'s status-mapping table) — invalid
 *                   when the report's `entityType` is `user`
 *   suspend_user/reactivate_user   suspends/reactivates the reported user
 *                   (delegates to `accountSuspension.ts`) — invalid unless
 *                   the report's `entityType` is `user`
 */
import { firestore } from "../../config/firebaseAdmin";
import { FieldValue, Timestamp } from "firebase-admin/firestore";
import type { AdminContentEntityType, ReportResolutionAction } from "../../contracts/admin/schemas";
import { writeAuditLogInTransaction } from "./auditLog";
import { planContentModerationStatus } from "./contentModeration";
import { assertNotSelfSuspensionWithoutConfirmation } from "./accountSuspension";

export class ReportNotFoundError extends Error {}
export class ReportResolutionValidationError extends Error {}

const ENTITY_MODERATION_STATUS_FIELD: Record<Exclude<AdminContentEntityType, "buzz_message">, string> = {
  event: "status",
  special: "status",
  business: "status",
};

export interface ReportResolutionPlan {
  readonly reportStatus: "resolved" | "dismissed" | "in_review" | "pending";
  readonly resolution: string | null;
  /** Set only for hide/remove/restore actions on a non-user entity. */
  readonly entityStatusUpdate?: { collection: string; field: string; value: string };
  /** Set only for suspend_user/reactivate_user actions. */
  readonly accountStatusUpdate?: "suspended" | "active";
  /** Set only for a `suspend_user` action that included a `suspensionExpiresAt`
   * — mirrors `services/admin/accountSuspension.ts`'s field of the same
   * name so a report-driven suspension can also be temporary, not just a
   * direct `suspendAccount` call. `null` for an indefinite suspension,
   * `undefined` (the field entirely absent) for non-suspend actions. */
  readonly suspensionExpiresAt?: Timestamp | null;
}

const ENTITY_COLLECTION_FOR_MODERATION: Record<string, string> = {
  event: "events",
  special: "specials",
  business: "businesses",
};

/**
 * Pure — decides what the report's own fields should become, and (for
 * entity/account actions) what side-effect update is needed. No I/O, so
 * every branch is directly unit-testable. Throws
 * [ReportResolutionValidationError] for action/entityType mismatches
 * (e.g. `hide` on a `user` report, or `suspend_user` on an `event` report).
 */
export function planReportResolution(
  entityType: string,
  action: ReportResolutionAction,
  note: string | undefined,
  duplicateOfReportId: string | undefined,
  suspensionExpiresAt?: string | undefined,
): ReportResolutionPlan {
  switch (action) {
    case "dismiss":
      return { reportStatus: "dismissed", resolution: note ?? null };
    case "escalate":
      return { reportStatus: "in_review", resolution: note ?? null };
    case "add_note":
      // No dedicated internal-notes field exists on `Report` yet (a real
      // schema gap, not silently worked around — see
      // `feature/admin/FEATURE_STATUS.md`): this reuses `resolution`, which
      // `firestore.rules` also lets the reporter themselves read. Treat
      // `add_note` text as NOT private from the reporter until a real
      // `internalNotes` field is added.
      return { reportStatus: "pending", resolution: note ?? null };
    case "mark_duplicate":
      if (!duplicateOfReportId) {
        throw new ReportResolutionValidationError("duplicateOfReportId is required for mark_duplicate");
      }
      return {
        reportStatus: "dismissed",
        resolution: `Duplicate of report ${duplicateOfReportId}${note ? `: ${note}` : ""}`,
      };
    case "hide":
    case "remove":
    case "restore": {
      if (entityType === "user" || entityType === "buzz_message") {
        // buzz_message moderation intentionally goes through `moderateContent`
        // directly (it needs `channelId`, which a report document doesn't
        // carry) rather than through report resolution.
        throw new ReportResolutionValidationError(`${action} is not valid for a ${entityType} report`);
      }
      const collection = ENTITY_COLLECTION_FOR_MODERATION[entityType];
      if (!collection) {
        throw new ReportResolutionValidationError(`Unknown reportable entityType: ${entityType}`);
      }
      const field = ENTITY_MODERATION_STATUS_FIELD[entityType as Exclude<AdminContentEntityType, "buzz_message">];
      const value = planContentModerationStatus(entityType as AdminContentEntityType, action);
      return {
        reportStatus: "resolved",
        resolution: note ?? null,
        entityStatusUpdate: { collection, field, value },
      };
    }
    case "suspend_user":
    case "reactivate_user":
      if (entityType !== "user") {
        throw new ReportResolutionValidationError(`${action} is only valid for a user report`);
      }
      return {
        reportStatus: "resolved",
        resolution: note ?? null,
        accountStatusUpdate: action === "suspend_user" ? "suspended" : "active",
        ...(action === "suspend_user"
          ? { suspensionExpiresAt: suspensionExpiresAt ? Timestamp.fromDate(new Date(suspensionExpiresAt)) : null }
          : {}),
      };
    default:
      throw new ReportResolutionValidationError(`Unhandled report resolution action: ${action as string}`);
  }
}

export interface ResolveReportInput {
  readonly actorUid: string;
  readonly actorRoleLabels: readonly string[];
  readonly reportId: string;
  readonly action: ReportResolutionAction;
  readonly note?: string | undefined;
  readonly duplicateOfReportId?: string | undefined;
  readonly suspensionExpiresAt?: string | undefined;
  readonly confirmSelfSuspension?: boolean | undefined;
}

export interface ResolveReportResult {
  readonly reportId: string;
  readonly status: string;
  readonly action: ReportResolutionAction;
}

export async function resolveReportHandler(input: ResolveReportInput): Promise<ResolveReportResult> {
  const reportRef = firestore.collection("reports").doc(input.reportId);

  await firestore.runTransaction(async (tx) => {
    const reportSnap = await tx.get(reportRef);
    if (!reportSnap.exists) {
      throw new ReportNotFoundError(`Report ${input.reportId} does not exist`);
    }
    const reportData = reportSnap.data() ?? {};
    const entityType = reportData.entityType as string;
    const entityId = reportData.entityId as string;

    const plan = planReportResolution(entityType, input.action, input.note, input.duplicateOfReportId, input.suspensionExpiresAt);

    if (plan.accountStatusUpdate === "suspended") {
      assertNotSelfSuspensionWithoutConfirmation(input.actorUid, entityId, input.confirmSelfSuspension);
    }

    tx.update(reportRef, {
      status: plan.reportStatus,
      resolution: plan.resolution,
      assignedModeratorUid: input.actorUid,
      updatedAt: FieldValue.serverTimestamp(),
      ...(plan.reportStatus === "resolved" || plan.reportStatus === "dismissed"
        ? { resolvedAt: FieldValue.serverTimestamp() }
        : {}),
    });

    if (plan.entityStatusUpdate) {
      const entityRef = firestore.collection(plan.entityStatusUpdate.collection).doc(entityId);
      tx.update(entityRef, {
        [plan.entityStatusUpdate.field]: plan.entityStatusUpdate.value,
        updatedAt: FieldValue.serverTimestamp(),
      });
    }

    if (plan.accountStatusUpdate) {
      const userRef = firestore.collection("users").doc(entityId);
      tx.update(userRef, {
        accountStatus: plan.accountStatusUpdate,
        // `undefined` (non-suspend actions never set this) leaves the
        // existing field alone; suspending always writes `Timestamp | null`,
        // reactivating always clears it — matches
        // `services/admin/accountSuspension.ts`'s direct-suspend behavior so
        // `reactivateExpiredSuspensions.ts` treats both paths identically.
        ...(plan.suspensionExpiresAt !== undefined ? { suspensionExpiresAt: plan.suspensionExpiresAt } : {}),
        ...(plan.accountStatusUpdate === "active" ? { suspensionExpiresAt: null } : {}),
        updatedAt: FieldValue.serverTimestamp(),
      });
    }

    writeAuditLogInTransaction(tx, {
      actorUid: input.actorUid,
      actorRoles: input.actorRoleLabels,
      actionType: "report_resolved",
      entityType: "report",
      entityId: input.reportId,
      beforeSummary: `status=${reportData.status as string}`,
      afterSummary: `status=${plan.reportStatus}, action=${input.action}`,
      reason: input.note ?? null,
    });
  });

  const finalSnap = await reportRef.get();
  return { reportId: input.reportId, status: (finalSnap.data()?.status as string) ?? "unknown", action: input.action };
}
