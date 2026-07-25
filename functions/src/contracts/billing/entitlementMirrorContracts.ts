/**
 * `entitlements/{firebaseUid}` document shape. Field names/types for
 * `schemaVersion` through `lastSyncedAt` are locked to exactly what
 * `app/src/main/java/com/localbuzz/app/data/dto/EntitlementDto.kt` already
 * reads (Chunk 3) — Firestore's `DocumentSnapshot.toObject()` POJO mapping
 * simply ignores any extra field it doesn't know about, so `store`,
 * `environment`, and `latestEventAt` below are additive: written for this
 * chunk's own completeness and any future Android chunk, without risking
 * the existing Android read path.
 */
import type { Timestamp } from "firebase-admin/firestore";

export const ENTITLEMENT_SCHEMA_VERSION = 1;

export type PurchaseSource = "google_play" | "stripe_web" | "revenuecat_web" | "unknown";

export interface EntitlementMirrorDoc {
  schemaVersion: number;
  revenueCatAppUserId: string | null;
  activeEntitlements: string[];
  productIds: string[];
  purchaseSource: PurchaseSource | null;
  latestEventType: string | null;
  expirationDates: Record<string, Timestamp>;
  willRenew: boolean;
  billingIssueDetectedAt: Timestamp | null;
  lastSyncedAt: Timestamp;
  /** Additive field, not read by the current Android `EntitlementDto`. */
  store: string | null;
  /** Additive field, not read by the current Android `EntitlementDto`. */
  environment: "sandbox" | "production" | null;
  /** Additive field — the source event's own timestamp (distinct from
   * `lastSyncedAt`, which is when *this webhook* processed it), used for
   * out-of-order-event detection. Not read by the current Android
   * `EntitlementDto`. */
  latestEventAt: Timestamp | null;
}

/** Per-webhook-event idempotency/ordering record —
 * `billingWebhookEvents/{eventId}` — mirrors `recordEngagement`'s
 * `analyticsDedup` pattern (Chunk 6). Server-only; never exposed to any
 * client (not in this chunk's Firestore-rules requirements since clients
 * never read or write it — see `BILLING_BACKEND.md` §Firestore security). */
export interface BillingWebhookEventRecord {
  source: "revenuecat" | "stripe";
  eventType: string;
  firebaseUid: string | null;
  eventTimestampMs: number;
  processedAt: Timestamp;
}
