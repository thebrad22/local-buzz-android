/**
 * Shared types/constants for the Notifications & FCM backend (`NOTIFICATIONS.md`).
 * Kept separate from `functions/src/functions/notifications/` and
 * `functions/src/services/notifications/` (matching
 * `contracts/moderation/moderationContracts.ts`'s split) so both layers —
 * and their tests — import a single source of truth instead of redeclaring
 * these shapes.
 *
 * [NOTIFICATION_TYPES] and [NOTIFICATION_CATEGORIES] are a contract-by-convention
 * with the Android app's `core.notifications.NotificationTypes` constants and
 * `domain.model.PrivateProfile.NotificationPreferences` field names — there is
 * no shared type system across Kotlin/TypeScript, so these string values must
 * be kept in exact sync by hand. See `NOTIFICATIONS.md` §"Cross-platform type
 * contract".
 */

/** Every notification type this app can create, including two
 * (`data_export_ready`, `account_deletion_update`) that no Function in this
 * chunk emits yet — reserved for a future Account-management chunk, but
 * already part of the Android deep-link allowlist so both sides agree on
 * the full set from day one. */
export const NOTIFICATION_TYPES = [
  "event_reminder",
  "event_updated",
  "event_cancelled",
  "special_expiring",
  "weekend_recommendation",
  "buzz_reply",
  "buzz_reaction",
  "business_verification",
  "business_post_expiring",
  "trip_reminder",
  "data_export_ready",
  "account_deletion_update",
] as const;

export type NotificationType = (typeof NOTIFICATION_TYPES)[number];

/** Mirrors `domain.model.PrivateProfile.NotificationPreferences`'s 9 fields
 * plus `buzzReactions`, which does not exist as its own field on the Android
 * model yet (see `NOTIFICATIONS.md`) — `isCategoryEnabled` falls back to
 * `buzzReplies` for that one category until the Android model gains it. */
export const NOTIFICATION_CATEGORIES = [
  "savedEventReminders",
  "eventChanges",
  "expiringSpecials",
  "weekendRecommendations",
  "buzzReplies",
  "buzzReactions",
  "businessVerification",
  "businessPostExpiration",
  "tripReminders",
  "marketing",
] as const;

export type NotificationCategory = (typeof NOTIFICATION_CATEGORIES)[number];

/** `null` means "not gated by a togglable preference" — mandatory/account
 * notifications (SECURITY.md: "Account/security notifications may remain
 * mandatory when legally or operationally required"). Neither
 * `data_export_ready` nor `account_deletion_update` is sent by this chunk,
 * but both are mapped here for completeness/documentation. */
export const TYPE_TO_CATEGORY: Record<NotificationType, NotificationCategory | null> = {
  event_reminder: "savedEventReminders",
  event_updated: "eventChanges",
  event_cancelled: "eventChanges",
  special_expiring: "expiringSpecials",
  weekend_recommendation: "weekendRecommendations",
  buzz_reply: "buzzReplies",
  buzz_reaction: "buzzReactions",
  business_verification: "businessVerification",
  business_post_expiring: "businessPostExpiration",
  trip_reminder: "tripReminders",
  data_export_ready: null,
  account_deletion_update: null,
};

/** Category defaults — every category defaults "on" except `marketing`
 * (APP_SPEC.md: "Do not send marketing notifications unless the user
 * explicitly enables them"). Used when a private profile document (or its
 * `notificationPreferences` map) is missing/incomplete rather than treating
 * a read failure as "silently skip". */
export const CATEGORY_DEFAULTS: Record<NotificationCategory, boolean> = {
  savedEventReminders: true,
  eventChanges: true,
  expiringSpecials: true,
  weekendRecommendations: true,
  buzzReplies: true,
  buzzReactions: true,
  businessVerification: true,
  businessPostExpiration: true,
  tripReminders: true,
  marketing: false,
};

/** What a Cloud Function hands to the dispatcher — never includes precise
 * coordinates, DOB, gender, full private chat text, report details, billing
 * info, auth tokens, or verification evidence (SECURITY.md's push-payload
 * exclusion list) — every field here must already be safe for both a
 * Firestore `notifications/{uid}/items/*` doc AND an FCM data payload. */
export interface NotificationPayload {
  readonly uid: string;
  readonly type: NotificationType;
  readonly title: string;
  readonly body?: string | null;
  readonly imageUrl?: string | null;
  readonly deepLink?: string | null;
  /** String-only — FCM data payloads only support string values. */
  readonly data?: Record<string, string>;
  readonly expiresAt?: Date | null;
  /** `{uid}_{type}_{entityId}_{scheduledWindow}`-shaped deterministic key
   * (NOTIFICATIONS.md) — becomes the `notifications/{uid}/items/{id}`
   * document ID, which is how duplicate sends (scheduler retries, repeated
   * Firestore trigger delivery) are prevented. */
  readonly dedupKey: string;
}

export type DispatchOutcome =
  | { readonly status: "sent"; readonly pushSent: boolean; readonly tokensDelivered: number }
  | { readonly status: "skipped_preference" }
  | { readonly status: "skipped_duplicate" }
  | { readonly status: "skipped_blocked" }
  | { readonly status: "skipped_no_recipient" };

export interface PushDeliveryOutcome {
  readonly attempted: number;
  readonly succeeded: number;
  readonly staleTokensRemoved: number;
}
