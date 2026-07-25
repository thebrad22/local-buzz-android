/**
 * Pure event-classification logic — no Firestore, no Admin SDK — so it's
 * unit-testable without an emulator. `computeEntitlementUpdate` decides what
 * an `entitlements/{uid}` document should look like *after* a given
 * RevenueCat event, given what it looked like before.
 */
import type { PurchaseSource } from "../../contracts/billing/entitlementMirrorContracts";
import type { RevenueCatEventType, RevenueCatStore, RevenueCatWebhookEvent } from "../../contracts/billing/revenueCatWebhookContracts";

export interface EntitlementSnapshot {
  activeEntitlements: string[];
  productIds: string[];
  expirationDatesMs: Record<string, number>;
  willRenew: boolean;
  billingIssueDetectedAtMs: number | null;
  purchaseSource: PurchaseSource | null;
  store: string | null;
  environment: "sandbox" | "production" | null;
  latestEventType: string | null;
  latestEventAtMs: number | null;
}

export const EMPTY_ENTITLEMENT_SNAPSHOT: EntitlementSnapshot = {
  activeEntitlements: [],
  productIds: [],
  expirationDatesMs: {},
  willRenew: false,
  billingIssueDetectedAtMs: null,
  purchaseSource: null,
  store: null,
  environment: null,
  latestEventType: null,
  latestEventAtMs: null,
};

function mapStoreToPurchaseSource(store: string | undefined): PurchaseSource {
  switch (store as RevenueCatStore | undefined) {
    case "PLAY_STORE":
      return "google_play";
    case "STRIPE":
      return "stripe_web";
    case "RC_BILLING":
      return "revenuecat_web";
    default:
      return "unknown";
  }
}

function withoutEntitlements(list: string[], toRemove: string[]): string[] {
  const removeSet = new Set(toRemove);
  return list.filter((id) => !removeSet.has(id));
}

function withEntitlements(list: string[], toAdd: string[]): string[] {
  const set = new Set(list);
  toAdd.forEach((id) => set.add(id));
  return Array.from(set);
}

/**
 * `EMPTY_ENTITLEMENT_SNAPSHOT`-relative pure transform. Known deliberate
 * simplifications (documented in `BILLING_BACKEND.md` §Known limitations
 * rather than hidden):
 *
 * - `SUBSCRIPTION_PAUSED` clears active entitlements for the pause window
 *   and keeps `willRenew: true` (Play's pause auto-resumes) — RevenueCat's
 *   own `CustomerInfo.entitlements[x].isActive` during a real pause window
 *   was not verified against a live sandbox subscription in this
 *   environment.
 * - `TRANSFER` touches *two* documents (source and destination uid), which
 *   this single-document pure function can't express on its own — the
 *   caller (`entitlementMirror.ts`'s `applyTransferEvent`) removes the
 *   transferred entitlement ids from the source uid's document directly,
 *   and calls this function only for the destination uid, where `TRANSFER`
 *   is treated like a fresh grant (same case group as `INITIAL_PURCHASE`).
 */
export function computeEntitlementUpdate(
  existing: EntitlementSnapshot,
  event: RevenueCatWebhookEvent,
): EntitlementSnapshot {
  const eventType = event.type as RevenueCatEventType;
  const entitlementIds = event.entitlement_ids ?? [];
  const productId = event.product_id;
  const expirationMs = event.expiration_at_ms ?? null;
  const store = event.store ?? existing.store ?? undefined;
  const environment = event.environment === "SANDBOX" ? "sandbox" : event.environment === "PRODUCTION" ? "production" : existing.environment;

  const base: EntitlementSnapshot = {
    ...existing,
    productIds: productId ? withEntitlements(existing.productIds, [productId]) : existing.productIds,
    purchaseSource: mapStoreToPurchaseSource(event.store),
    store: store ?? null,
    environment,
    latestEventType: eventType,
    latestEventAtMs: event.event_timestamp_ms,
  };

  const expirationDatesMs =
    expirationMs !== null && entitlementIds.length > 0
      ? { ...base.expirationDatesMs, ...Object.fromEntries(entitlementIds.map((id) => [id, expirationMs])) }
      : base.expirationDatesMs;

  switch (eventType) {
    // TRANSFER's destination uid is granted the transferred entitlement ids
    // exactly like a fresh purchase — the source uid's removal is handled
    // separately by the caller (`entitlementMirror.ts`'s `applyTransferEvent`,
    // which calls this function only for the destination side).
    case "INITIAL_PURCHASE":
    case "RENEWAL":
    case "UNCANCELLATION":
    case "PRODUCT_CHANGE":
    case "SUBSCRIPTION_EXTENDED":
    case "TEMPORARY_ENTITLEMENT_GRANT":
    case "TRANSFER":
      return {
        ...base,
        activeEntitlements: withEntitlements(base.activeEntitlements, entitlementIds),
        expirationDatesMs,
        willRenew: true,
        billingIssueDetectedAtMs: null,
      };

    case "NON_RENEWING_PURCHASE":
      return {
        ...base,
        activeEntitlements: withEntitlements(base.activeEntitlements, entitlementIds),
        expirationDatesMs,
        willRenew: false,
        billingIssueDetectedAtMs: null,
      };

    case "CANCELLATION":
      // Still entitled until the period actually ends — EXPIRATION handles
      // the revocation. Only the renewal intent changes here.
      return { ...base, expirationDatesMs, willRenew: false };

    case "BILLING_ISSUE":
      // RevenueCat keeps the entitlement active through its grace period —
      // do not remove from activeEntitlements here.
      return { ...base, expirationDatesMs, billingIssueDetectedAtMs: event.event_timestamp_ms };

    case "EXPIRATION":
      return {
        ...base,
        activeEntitlements: withoutEntitlements(base.activeEntitlements, entitlementIds),
        expirationDatesMs,
        willRenew: false,
      };

    case "SUBSCRIPTION_PAUSED":
      return {
        ...base,
        activeEntitlements: withoutEntitlements(base.activeEntitlements, entitlementIds),
        willRenew: true,
      };

    case "INVOICE_ISSUANCE":
    case "TEST":
      // Informational only — no entitlement state change, just bookkeeping
      // of the latest-seen event for observability.
      return base;

    default:
      // Unknown/future event type — record it was seen, change nothing else.
      return base;
  }
}
