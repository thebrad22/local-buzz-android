import { firestore } from "../../../src/config/firebaseAdmin";
import { applyRevenueCatWebhookEvent } from "../../../src/services/revenuecat/entitlementMirror";
import type { RevenueCatWebhookEvent } from "../../../src/contracts/billing/revenueCatWebhookContracts";

const UID_A = "rc-mirror-uid-a";
const UID_B = "rc-mirror-uid-b";

function baseEvent(overrides: Partial<RevenueCatWebhookEvent> = {}): RevenueCatWebhookEvent {
  return {
    id: "evt-mirror-1",
    type: "INITIAL_PURCHASE",
    event_timestamp_ms: 1_000,
    app_user_id: UID_A,
    entitlement_ids: ["pro"],
    product_id: "localbuzz_pro_monthly",
    expiration_at_ms: 2_000,
    store: "PLAY_STORE",
    environment: "PRODUCTION",
    ...overrides,
  };
}

async function cleanup() {
  await Promise.all([
    firestore.collection("entitlements").doc(UID_A).delete(),
    firestore.collection("entitlements").doc(UID_B).delete(),
  ]);
  const events = await firestore.collection("billingWebhookEvents").where("firebaseUid", "in", [UID_A, UID_B]).get();
  await Promise.all(events.docs.map((doc) => doc.ref.delete()));
  // Explicit ids used across tests below, in case the `in` query above misses one.
  await Promise.all(
    ["evt-mirror-1", "evt-mirror-2", "evt-mirror-3", "evt-mirror-stale", "evt-mirror-transfer"].map((id) =>
      firestore.collection("billingWebhookEvents").doc(id).delete(),
    ),
  );
}

describe("applyRevenueCatWebhookEvent", () => {
  afterEach(cleanup);

  it("writes a new entitlements/{uid} document on first purchase", async () => {
    const outcome = await applyRevenueCatWebhookEvent(baseEvent());
    expect(outcome).toEqual({ status: "applied", firebaseUid: UID_A });

    const snap = await firestore.collection("entitlements").doc(UID_A).get();
    const data = snap.data();
    expect(data?.activeEntitlements).toEqual(["pro"]);
    expect(data?.productIds).toEqual(["localbuzz_pro_monthly"]);
    expect(data?.willRenew).toBe(true);
    expect(data?.schemaVersion).toBe(1);
    expect(data?.revenueCatAppUserId).toBe(UID_A);
  });

  it("re-delivering the exact same event id is a no-op (idempotent)", async () => {
    await applyRevenueCatWebhookEvent(baseEvent());
    const secondOutcome = await applyRevenueCatWebhookEvent(baseEvent());
    expect(secondOutcome.status).toBe("duplicate");
  });

  it("ignores a stale (out-of-order) event without regressing state", async () => {
    await applyRevenueCatWebhookEvent(baseEvent({ id: "evt-mirror-2", event_timestamp_ms: 5_000 }));
    const staleOutcome = await applyRevenueCatWebhookEvent(
      baseEvent({ id: "evt-mirror-stale", type: "EXPIRATION", event_timestamp_ms: 1_000 }),
    );
    expect(staleOutcome.status).toBe("stale");

    const snap = await firestore.collection("entitlements").doc(UID_A).get();
    // The later (in time) purchase should still be active — the stale
    // EXPIRATION must not have revoked it.
    expect(snap.data()?.activeEntitlements).toEqual(["pro"]);
  });

  it("never creates an entitlements document for a RevenueCat anonymous user id", async () => {
    const outcome = await applyRevenueCatWebhookEvent(baseEvent({ app_user_id: "$RCAnonymousID:abc123" }));
    expect(outcome).toEqual({ status: "ignored_anonymous_user" });

    const snap = await firestore.collection("entitlements").doc("$RCAnonymousID:abc123").get();
    expect(snap.exists).toBe(false);
  });

  it("TRANSFER moves the entitlement from the source uid to the destination uid", async () => {
    await applyRevenueCatWebhookEvent(baseEvent({ id: "evt-mirror-3", event_timestamp_ms: 1_000 }));

    const transferOutcome = await applyRevenueCatWebhookEvent(
      baseEvent({
        id: "evt-mirror-transfer",
        type: "TRANSFER",
        event_timestamp_ms: 2_000,
        transferred_from: [UID_A],
        transferred_to: [UID_B],
      }),
    );
    expect(transferOutcome.status).toBe("applied");

    const [fromSnap, toSnap] = await Promise.all([
      firestore.collection("entitlements").doc(UID_A).get(),
      firestore.collection("entitlements").doc(UID_B).get(),
    ]);
    expect(fromSnap.data()?.activeEntitlements).toEqual([]);
    expect(toSnap.data()?.activeEntitlements).toEqual(["pro"]);
  });
});
