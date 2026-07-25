/**
 * Shape of a RevenueCat webhook delivery (RevenueCat's "Webhooks V1" event
 * format). Validated loosely with Zod: every field this handler actually
 * branches on is typed strictly; anything else is passed through untyped
 * rather than over-constrained, since RevenueCat adds fields to this
 * payload across API versions and a too-strict schema would start
 * rejecting valid webhooks the moment RevenueCat adds something new.
 */
import { z } from "zod";

export const REVENUECAT_EVENT_TYPES = [
  "TEST",
  "INITIAL_PURCHASE",
  "RENEWAL",
  "CANCELLATION",
  "UNCANCELLATION",
  "NON_RENEWING_PURCHASE",
  "SUBSCRIPTION_PAUSED",
  "EXPIRATION",
  "BILLING_ISSUE",
  "PRODUCT_CHANGE",
  "TRANSFER",
  "SUBSCRIPTION_EXTENDED",
  "TEMPORARY_ENTITLEMENT_GRANT",
  "INVOICE_ISSUANCE",
] as const;
export type RevenueCatEventType = (typeof REVENUECAT_EVENT_TYPES)[number];

export const REVENUECAT_STORES = [
  "PLAY_STORE",
  "APP_STORE",
  "STRIPE",
  "RC_BILLING",
  "MAC_APP_STORE",
  "AMAZON",
  "PROMOTIONAL",
] as const;
export type RevenueCatStore = (typeof REVENUECAT_STORES)[number];

/**
 * `event.type` is validated as a known string but never rejected outright
 * when unrecognized — an unknown/future event type is logged and ignored
 * by the handler rather than failing the whole webhook (RevenueCat expects
 * a 2xx response quickly; failing on an event type we don't yet handle
 * would cause pointless retries).
 */
export const RevenueCatWebhookEventSchema = z
  .object({
    id: z.string().min(1),
    type: z.string().min(1),
    event_timestamp_ms: z.number(),
    app_user_id: z.string().min(1),
    original_app_user_id: z.string().min(1).optional(),
    aliases: z.array(z.string()).optional(),
    product_id: z.string().optional(),
    entitlement_ids: z.array(z.string()).optional(),
    period_type: z.string().optional(),
    purchased_at_ms: z.number().optional(),
    expiration_at_ms: z.number().nullable().optional(),
    environment: z.string().optional(),
    store: z.string().optional(),
    transaction_id: z.string().optional(),
    original_transaction_id: z.string().optional(),
    transferred_from: z.array(z.string()).optional(),
    transferred_to: z.array(z.string()).optional(),
    cancel_reason: z.string().optional(),
    expiration_reason: z.string().optional(),
    new_product_id: z.string().optional(),
  })
  .passthrough();
export type RevenueCatWebhookEvent = z.infer<typeof RevenueCatWebhookEventSchema>;

export const RevenueCatWebhookPayloadSchema = z
  .object({
    api_version: z.string().optional(),
    event: RevenueCatWebhookEventSchema,
  })
  .passthrough();
export type RevenueCatWebhookPayload = z.infer<typeof RevenueCatWebhookPayloadSchema>;

/** RevenueCat's own generated anonymous-ID prefix — never a real Firebase
 * UID. A webhook event carrying one of these as `app_user_id` means the
 * Android client purchased before `RevenueCatIdentityCoordinator` (Chunk G)
 * ever called `configure(..., firebaseUid)` — shouldn't happen given this
 * app requires sign-in before any purchase, but the handler must not create
 * an `entitlements/{$RCAnonymousID:...}` document if it ever does. */
export const RC_ANONYMOUS_ID_PREFIX = "$RCAnonymousID:";
