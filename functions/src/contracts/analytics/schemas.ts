/**
 * Privacy-conscious analytics event allowlist + safe-parameter validation
 * (`ANALYTICS_AND_CONFIG.md`). LocalBuzz's product-analytics events
 * (`feed_item_viewed`, `event_saved`, ...) are logged directly to Firebase
 * Analytics from the Android client (`core/analytics/`) — there is no
 * Cloud Function in the write path, the same way any other Firebase
 * Analytics event works. This module is the single source of truth both
 * sides can validate against: the Android `AnalyticsEvents` allowlist
 * mirrors these exact event names, and `functions/test/analytics/` proves
 * the allowlist/param-safety rules here actually reject what they claim to.
 *
 * Distinct from `analyticsDaily`/`recordEngagement` (Chunk 6) — that's a
 * narrow, server-aggregated *engagement counter* for public discovery
 * content (14 action types, no per-user event stream). This is the general
 * product-analytics event taxonomy from the Admin Operations chunk brief.
 */
import { z } from "zod";

/** The complete, closed set of event names this app ever logs. Adding a new
 * event means adding it here first — nothing else is a "safe" event name. */
export const ANALYTICS_EVENT_NAMES = [
  "onboarding_completed",
  "location_selected",
  "feed_item_viewed",
  "event_saved",
  "event_shared",
  "directions_opened",
  "special_offer_opened",
  "search_submitted",
  "trip_created",
  "external_event_saved",
  "optimization_accepted",
  "business_registered",
  "content_published",
  "buzz_message_sent",
  "paywall_viewed",
  "purchase_outcome",
  "notification_opened",
  "data_export_requested",
  "account_deletion_requested",
] as const;
export type AnalyticsEventName = (typeof ANALYTICS_EVENT_NAMES)[number];

export const AnalyticsEventNameSchema = z.enum(ANALYTICS_EVENT_NAMES);

/** Parameter keys that are always safe to attach — coarse, non-identifying
 * categorical/boolean data only. Any key not on this list is rejected by
 * [AnalyticsEventParamsSchema], closed-allowlist style (deny by default). */
export const ALLOWED_ANALYTICS_PARAM_KEYS = [
  "entityType",
  "category",
  "distanceBucket",
  "verificationState",
  "sponsored",
  "isPro",
  "errorCategory",
  "source",
  "resultCount",
  "screen",
  "method",
  "outcome",
] as const;
export type AllowedAnalyticsParamKey = (typeof ALLOWED_ANALYTICS_PARAM_KEYS)[number];

/** Substrings that flag a parameter *key* as sensitive regardless of the
 * allowlist above — a defense-in-depth check, since a caller could try to
 * smuggle PII under an allowed-looking key name (e.g. `sourceEmail`). */
const SENSITIVE_KEY_PATTERNS = [
  /email/i,
  /phone/i,
  /address/i,
  /dob/i,
  /birth/i,
  /gender/i,
  /name/i,
  /^lat(itude)?$/i,
  /^lng$/i,
  /^lon(gitude)?$/i,
  /token/i,
  /coupon/i,
  /payment/i,
  /card/i,
  /password/i,
  /ssn/i,
];

export function isSensitiveParamKey(key: string): boolean {
  return SENSITIVE_KEY_PATTERNS.some((pattern) => pattern.test(key));
}

const AnalyticsParamValueSchema = z.union([z.string().max(100), z.number(), z.boolean()]);

/** A single event's parameter bag — every key must be on the allowlist
 * (never sensitive by construction, since the allowlist itself excludes
 * anything PII-shaped), every value bounded in length/type. */
export const AnalyticsEventParamsSchema = z
  .record(z.string(), AnalyticsParamValueSchema)
  .refine((params) => Object.keys(params).every((key) => (ALLOWED_ANALYTICS_PARAM_KEYS as readonly string[]).includes(key)), {
    message: "Unknown analytics parameter key — not on the allowlist",
  })
  .refine((params) => Object.keys(params).every((key) => !isSensitiveParamKey(key)), {
    message: "Analytics parameter key looks sensitive and was rejected",
  });

export const AnalyticsEventSchema = z.object({
  name: AnalyticsEventNameSchema,
  params: AnalyticsEventParamsSchema.optional(),
});
export type AnalyticsEvent = z.infer<typeof AnalyticsEventSchema>;

/** Diagnostics that remain enabled regardless of the user's marketing/
 * analytics consent choice — non-fatal crash reporting is operationally
 * necessary to keep the app stable and is not a marketing signal.
 * `ANALYTICS_AND_CONFIG.md`'s "Consent and collection controls" section. */
export const OPERATIONALLY_NECESSARY_DIAGNOSTICS = ["crash_reporting"] as const;
