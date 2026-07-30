/**
 * Request/response shapes for every Admin Operations callable this chunk
 * owns (`functions/src/functions/admin/`). Kept separate from the handler
 * files so a provider/UI implementation never has to import the callable
 * itself, and so tests can import just the types — mirrors
 * `contracts/business/schemas.ts` / `contracts/moderation/moderationContracts.ts`.
 *
 * Business-verification review already has a fully-built, exported-ready
 * callable (`functions/src/functions/business/reviewVerificationRequest.ts`,
 * owned by the business-management chunk) — this chunk does not duplicate
 * it. Its request/response types live in `contracts/business/schemas.ts`
 * (`ReviewVerificationRequestSchema`/`ReviewVerificationRequestResponse`);
 * see `ADMIN_OPERATIONS.md` for how the admin UI calls it and records an
 * audit entry via `recordAdminAuditLog` below (that existing callable does
 * not write `adminAuditLogs` itself — a documented gap, see
 * `feature/admin/FEATURE_STATUS.md`).
 */
import { z } from "zod";

// ---------------------------------------------------------------------------
// Shared entity-type vocabulary
// ---------------------------------------------------------------------------

/** Entity types `moderateContent` can act on. */
export const ADMIN_CONTENT_ENTITY_TYPES = ["event", "special", "business", "buzz_message"] as const;
export type AdminContentEntityType = (typeof ADMIN_CONTENT_ENTITY_TYPES)[number];

/** Entity types `featureContent`/`unfeatureContent` can act on — buzz
 * messages are never "featured" (no editorial-placement concept for them). */
export const FEATURABLE_ENTITY_TYPES = ["event", "special", "business"] as const;
export type FeaturableEntityType = (typeof FEATURABLE_ENTITY_TYPES)[number];

/** Every distinct action `adminAuditLogs.actionType` can record — kept as
 * one shared enum so the audit log stays a closed, queryable vocabulary
 * rather than free-form strings (ADMIN_OPERATIONS.md's audit-log
 * requirements: "search/filter by safe fields"). */
export const AdminAuditActionTypeSchema = z.enum([
  "verification_reviewed",
  "report_resolved",
  "content_hidden",
  "content_removed",
  "content_restored",
  "content_featured",
  "content_unfeatured",
  "account_suspended",
  "account_reactivated",
  "app_config_updated",
  /** Written only by `scripts/admin/assign-admin.ts`, never a callable — see that script's doc comment. */
  "role_assignment_script",
]);
export type AdminAuditActionType = z.infer<typeof AdminAuditActionTypeSchema>;

// ---------------------------------------------------------------------------
// resolveReport
// ---------------------------------------------------------------------------

export const ReportResolutionActionSchema = z.enum([
  "dismiss",
  "hide",
  "remove",
  "restore",
  "escalate",
  "suspend_user",
  "reactivate_user",
  "add_note",
  "mark_duplicate",
]);
export type ReportResolutionAction = z.infer<typeof ReportResolutionActionSchema>;

export const ResolveReportRequestSchema = z.object({
  reportId: z.string().min(1).max(200),
  action: ReportResolutionActionSchema,
  note: z.string().max(2000).optional(),
  suspensionExpiresAt: z.string().datetime().optional(),
  duplicateOfReportId: z.string().min(1).max(200).optional(),
  /** Only meaningful for `suspend_user` when the reported user is the caller themselves — see `accountSuspension.ts`. */
  confirmSelfSuspension: z.boolean().optional(),
});
export type ResolveReportRequestInput = z.infer<typeof ResolveReportRequestSchema>;

export interface ResolveReportResponse {
  readonly reportId: string;
  readonly status: string;
  readonly action: ReportResolutionAction;
}

// ---------------------------------------------------------------------------
// moderateContent
// ---------------------------------------------------------------------------

export const ContentModerationActionSchema = z.enum(["hide", "remove", "restore"]);
export type ContentModerationAction = z.infer<typeof ContentModerationActionSchema>;

export const ModerateContentRequestSchema = z
  .object({
    entityType: z.enum(ADMIN_CONTENT_ENTITY_TYPES),
    entityId: z.string().min(1).max(200),
    /** Required only when `entityType === "buzz_message"` — messages are a subcollection of a channel. */
    channelId: z.string().min(1).max(200).optional(),
    action: ContentModerationActionSchema,
    reason: z.string().max(1000).optional(),
  })
  .refine((value) => value.entityType !== "buzz_message" || Boolean(value.channelId), {
    message: "channelId is required when entityType is buzz_message",
    path: ["channelId"],
  });
export type ModerateContentRequestInput = z.infer<typeof ModerateContentRequestSchema>;

export interface ModerateContentResponse {
  readonly entityType: AdminContentEntityType;
  readonly entityId: string;
  readonly newStatus: string;
}

// ---------------------------------------------------------------------------
// suspendAccount / reactivateAccount
// ---------------------------------------------------------------------------

export const SuspendAccountRequestSchema = z.object({
  targetUid: z.string().min(1).max(200),
  reason: z.string().min(1).max(1000),
  /** ISO-8601 timestamp — omit for an indefinite suspension. */
  expiresAt: z.string().datetime().optional(),
  note: z.string().max(2000).optional(),
  /** Must be explicitly `true` when `targetUid` is the caller's own uid — see
   * `services/admin/accountSuspension.ts`'s self-suspension guard. */
  confirmSelfSuspension: z.boolean().optional(),
});
export type SuspendAccountRequestInput = z.infer<typeof SuspendAccountRequestSchema>;

export interface SuspendAccountResponse {
  readonly targetUid: string;
  readonly accountStatus: string;
}

export const ReactivateAccountRequestSchema = z.object({
  targetUid: z.string().min(1).max(200),
  note: z.string().max(2000).optional(),
});
export type ReactivateAccountRequestInput = z.infer<typeof ReactivateAccountRequestSchema>;

export interface ReactivateAccountResponse {
  readonly targetUid: string;
  readonly accountStatus: string;
}

// ---------------------------------------------------------------------------
// featureContent / unfeatureContent
// ---------------------------------------------------------------------------

export const FeatureContentRequestSchema = z.object({
  entityType: z.enum(FEATURABLE_ENTITY_TYPES),
  entityId: z.string().min(1).max(200),
});
export type FeatureContentRequestInput = z.infer<typeof FeatureContentRequestSchema>;

export interface FeatureContentResponse {
  readonly entityType: FeaturableEntityType;
  readonly entityId: string;
  readonly featured: boolean;
}

// ---------------------------------------------------------------------------
// recordAdminAuditLog — generic recorder for admin actions performed by a
// callable this chunk doesn't own (currently just `reviewVerificationRequest`
// and `moderateBuzzMessage`'s moderator-triggered path). Every action this
// chunk's OWN handlers perform writes its audit entry atomically inside the
// same transaction instead — this generic endpoint is a best-effort,
// non-atomic fallback only for cross-chunk actions. See
// `ADMIN_OPERATIONS.md`'s "Audit log" section.
// ---------------------------------------------------------------------------

export const RecordAdminAuditLogRequestSchema = z.object({
  actionType: AdminAuditActionTypeSchema,
  entityType: z.string().min(1).max(50),
  entityId: z.string().min(1).max(200),
  beforeSummary: z.string().max(500).optional(),
  afterSummary: z.string().max(500).optional(),
  reason: z.string().max(1000).optional(),
  requestId: z.string().max(200).optional(),
});
export type RecordAdminAuditLogRequestInput = z.infer<typeof RecordAdminAuditLogRequestSchema>;

export interface RecordAdminAuditLogResponse {
  readonly logId: string;
}

// ---------------------------------------------------------------------------
// getAdminDashboard / getOperationalMetrics
// ---------------------------------------------------------------------------

export interface AdminDashboardResponse {
  readonly pendingVerificationCount: number;
  readonly openReportCount: number;
  readonly moderationQueueCount: number;
  readonly suspendedUserCount: number;
  readonly recentlyRemovedContentCount: number;
  readonly maintenanceEnabled: boolean;
  readonly generatedAt: string;
}

export const OperationalMetricsRequestSchema = z.object({
  /** Inclusive lookback window in days for the counters that need one (new
   * accounts, published content, trips, searches...). Bounded to keep the
   * underlying Firestore range queries small. */
  days: z.number().int().min(1).max(30).optional(),
});
export type OperationalMetricsRequestInput = z.infer<typeof OperationalMetricsRequestSchema>;

export interface OperationalMetricsResponse {
  readonly windowDays: number;
  readonly newAccounts: number;
  readonly publishedEvents: number;
  readonly publishedSpecials: number;
  readonly activeBusinesses: number;
  readonly tripsCreated: number;
  readonly buzzMessagesSent: number;
  readonly reportsFiled: number;
  readonly verificationBacklog: number;
  /** `null` — no Cloud Logging/FCM-delivery-receipt sink is wired up in this
   * environment; see `ANALYTICS_AND_CONFIG.md`'s known-limitations section. */
  readonly pushDeliveryFailureRate: number | null;
  readonly functionErrorRate: number | null;
  readonly generatedAt: string;
}

// ---------------------------------------------------------------------------
// updateAppConfig — admin-authored `appConfig` document write (validated +
// clamped server-side; see `services/config/remoteConfigValidation.ts`).
// ---------------------------------------------------------------------------

export const AppConfigUpdateSchema = z.object({
  values: z
    .record(z.string(), z.union([z.string(), z.number(), z.boolean(), z.array(z.number())]))
    .refine((v) => Object.keys(v).length > 0, {
      message: "values must contain at least one key",
    }),
});
export type AppConfigUpdateInput = z.infer<typeof AppConfigUpdateSchema>;

export interface UpdateAppConfigResponse {
  readonly updatedKeys: readonly string[];
  readonly rejectedKeys: readonly string[];
}
