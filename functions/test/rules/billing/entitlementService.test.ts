import { Timestamp } from "firebase-admin/firestore";
import { firestore } from "../../../src/config/firebaseAdmin";
import { entitlementService, FREE_STATUS } from "../../../src/services/revenuecat/entitlementService";

const UID = "entitlement-service-uid";

async function cleanup() {
  await firestore.collection("entitlements").doc(UID).delete();
}

describe("entitlementService", () => {
  afterEach(cleanup);

  it("reports Free for a user with no entitlements document", async () => {
    const status = await entitlementService.getProStatus(UID);
    expect(status).toEqual(FREE_STATUS);
    expect(await entitlementService.getAiQuotaTier(UID)).toBe("free");
  });

  it("reports Free for a user whose document has no active pro entitlement", async () => {
    await firestore.collection("entitlements").doc(UID).set({ activeEntitlements: [] });
    const status = await entitlementService.getProStatus(UID);
    expect(status.isPro).toBe(false);
  });

  it("reports Pro with expiration/renewal/source for an active subscriber", async () => {
    await firestore
      .collection("entitlements")
      .doc(UID)
      .set({
        activeEntitlements: ["pro"],
        expirationDates: { pro: Timestamp.fromMillis(123_456_000) },
        willRenew: true,
        purchaseSource: "google_play",
        billingIssueDetectedAt: null,
      });

    const status = await entitlementService.getProStatus(UID);
    expect(status.isPro).toBe(true);
    expect(status.willRenew).toBe(true);
    expect(status.purchaseSource).toBe("google_play");
    expect(status.hasBillingIssue).toBe(false);
    expect(status.expiresAt?.getTime()).toBe(123_456_000);
    expect(await entitlementService.getAiQuotaTier(UID)).toBe("pro");
  });

  it("still reports Pro (quota tier 'pro') during a billing-issue grace period", async () => {
    await firestore
      .collection("entitlements")
      .doc(UID)
      .set({
        activeEntitlements: ["pro"],
        billingIssueDetectedAt: Timestamp.now(),
      });

    const status = await entitlementService.getProStatus(UID);
    expect(status.isPro).toBe(true);
    expect(status.hasBillingIssue).toBe(true);
    expect(await entitlementService.getAiQuotaTier(UID)).toBe("pro");
  });
});
