import { computeEntitlementUpdate, EMPTY_ENTITLEMENT_SNAPSHOT } from "../../src/services/revenuecat/revenueCatEventClassification";
import type { RevenueCatWebhookEvent } from "../../src/contracts/billing/revenueCatWebhookContracts";

function baseEvent(overrides: Partial<RevenueCatWebhookEvent> = {}): RevenueCatWebhookEvent {
  return {
    id: "evt_1",
    type: "INITIAL_PURCHASE",
    event_timestamp_ms: 1_000,
    app_user_id: "uid-1",
    entitlement_ids: ["pro"],
    product_id: "localbuzz_pro_monthly",
    expiration_at_ms: 2_000,
    store: "PLAY_STORE",
    environment: "PRODUCTION",
    ...overrides,
  };
}

describe("computeEntitlementUpdate", () => {
  it("INITIAL_PURCHASE grants the entitlement and sets willRenew", () => {
    const result = computeEntitlementUpdate(EMPTY_ENTITLEMENT_SNAPSHOT, baseEvent());
    expect(result.activeEntitlements).toEqual(["pro"]);
    expect(result.productIds).toEqual(["localbuzz_pro_monthly"]);
    expect(result.willRenew).toBe(true);
    expect(result.expirationDatesMs.pro).toBe(2_000);
    expect(result.purchaseSource).toBe("google_play");
    expect(result.billingIssueDetectedAtMs).toBeNull();
  });

  it("RENEWAL extends expiration and keeps the entitlement active", () => {
    const afterPurchase = computeEntitlementUpdate(EMPTY_ENTITLEMENT_SNAPSHOT, baseEvent());
    const renewed = computeEntitlementUpdate(
      afterPurchase,
      baseEvent({ id: "evt_2", type: "RENEWAL", event_timestamp_ms: 5_000, expiration_at_ms: 10_000 }),
    );
    expect(renewed.activeEntitlements).toEqual(["pro"]);
    expect(renewed.expirationDatesMs.pro).toBe(10_000);
  });

  it("CANCELLATION keeps access but stops renewal", () => {
    const afterPurchase = computeEntitlementUpdate(EMPTY_ENTITLEMENT_SNAPSHOT, baseEvent());
    const cancelled = computeEntitlementUpdate(afterPurchase, baseEvent({ id: "evt_2", type: "CANCELLATION", event_timestamp_ms: 5_000 }));
    expect(cancelled.activeEntitlements).toEqual(["pro"]);
    expect(cancelled.willRenew).toBe(false);
  });

  it("EXPIRATION removes the entitlement from active", () => {
    const afterPurchase = computeEntitlementUpdate(EMPTY_ENTITLEMENT_SNAPSHOT, baseEvent());
    const expired = computeEntitlementUpdate(afterPurchase, baseEvent({ id: "evt_2", type: "EXPIRATION", event_timestamp_ms: 5_000 }));
    expect(expired.activeEntitlements).toEqual([]);
    expect(expired.willRenew).toBe(false);
  });

  it("BILLING_ISSUE keeps the entitlement active through the grace period", () => {
    const afterPurchase = computeEntitlementUpdate(EMPTY_ENTITLEMENT_SNAPSHOT, baseEvent());
    const billingIssue = computeEntitlementUpdate(
      afterPurchase,
      baseEvent({ id: "evt_2", type: "BILLING_ISSUE", event_timestamp_ms: 5_000 }),
    );
    expect(billingIssue.activeEntitlements).toEqual(["pro"]);
    expect(billingIssue.billingIssueDetectedAtMs).toBe(5_000);
  });

  it("UNCANCELLATION clears a prior billing issue and restores willRenew", () => {
    const afterPurchase = computeEntitlementUpdate(EMPTY_ENTITLEMENT_SNAPSHOT, baseEvent());
    const billingIssue = computeEntitlementUpdate(
      afterPurchase,
      baseEvent({ id: "evt_2", type: "BILLING_ISSUE", event_timestamp_ms: 5_000 }),
    );
    const uncancelled = computeEntitlementUpdate(
      billingIssue,
      baseEvent({ id: "evt_3", type: "UNCANCELLATION", event_timestamp_ms: 6_000 }),
    );
    expect(uncancelled.willRenew).toBe(true);
    expect(uncancelled.billingIssueDetectedAtMs).toBeNull();
  });

  it("NON_RENEWING_PURCHASE grants access without willRenew", () => {
    const result = computeEntitlementUpdate(EMPTY_ENTITLEMENT_SNAPSHOT, baseEvent({ type: "NON_RENEWING_PURCHASE" }));
    expect(result.activeEntitlements).toEqual(["pro"]);
    expect(result.willRenew).toBe(false);
  });

  it("SUBSCRIPTION_PAUSED removes access but keeps willRenew (auto-resumes)", () => {
    const afterPurchase = computeEntitlementUpdate(EMPTY_ENTITLEMENT_SNAPSHOT, baseEvent());
    const paused = computeEntitlementUpdate(
      afterPurchase,
      baseEvent({ id: "evt_2", type: "SUBSCRIPTION_PAUSED", event_timestamp_ms: 5_000 }),
    );
    expect(paused.activeEntitlements).toEqual([]);
    expect(paused.willRenew).toBe(true);
  });

  it("TRANSFER grants the entitlement to a fresh (destination) snapshot exactly like a purchase", () => {
    const granted = computeEntitlementUpdate(EMPTY_ENTITLEMENT_SNAPSHOT, baseEvent({ type: "TRANSFER" }));
    expect(granted.activeEntitlements).toEqual(["pro"]);
    expect(granted.willRenew).toBe(true);
  });

  it("PRODUCT_CHANGE swaps the product while keeping the entitlement active", () => {
    const afterPurchase = computeEntitlementUpdate(EMPTY_ENTITLEMENT_SNAPSHOT, baseEvent());
    const changed = computeEntitlementUpdate(
      afterPurchase,
      baseEvent({ id: "evt_2", type: "PRODUCT_CHANGE", event_timestamp_ms: 5_000, product_id: "localbuzz_pro_yearly" }),
    );
    expect(changed.activeEntitlements).toEqual(["pro"]);
    expect(changed.productIds).toEqual(expect.arrayContaining(["localbuzz_pro_monthly", "localbuzz_pro_yearly"]));
  });

  it("an unrecognized event type changes nothing but records the event", () => {
    const afterPurchase = computeEntitlementUpdate(EMPTY_ENTITLEMENT_SNAPSHOT, baseEvent());
    const unknown = computeEntitlementUpdate(
      afterPurchase,
      baseEvent({ id: "evt_2", type: "SOME_FUTURE_EVENT_TYPE", event_timestamp_ms: 5_000 }),
    );
    expect(unknown.activeEntitlements).toEqual(["pro"]);
    expect(unknown.latestEventType).toBe("SOME_FUTURE_EVENT_TYPE");
  });

  it("maps STRIPE and RC_BILLING stores to their purchase-source classification", () => {
    expect(computeEntitlementUpdate(EMPTY_ENTITLEMENT_SNAPSHOT, baseEvent({ store: "STRIPE" })).purchaseSource).toBe("stripe_web");
    expect(computeEntitlementUpdate(EMPTY_ENTITLEMENT_SNAPSHOT, baseEvent({ store: "RC_BILLING" })).purchaseSource).toBe(
      "revenuecat_web",
    );
    expect(computeEntitlementUpdate(EMPTY_ENTITLEMENT_SNAPSHOT, baseEvent({ store: undefined })).purchaseSource).toBe("unknown");
  });
});
