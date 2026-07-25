import { firestore } from "../../src/config/firebaseAdmin";
import {
  requestAccountDeletionHandler,
  isRecentlyAuthenticated,
  RequestAccountDeletionBusinessCoverageError,
  RequestAccountDeletionRecentAuthError,
  RequestAccountDeletionValidationError,
} from "../../src/functions/account/requestAccountDeletion";

const UID = "deletion-request-uid-1";
const nowSeconds = Math.floor(Date.now() / 1000);

async function cleanup() {
  const snap = await firestore.collection("accountDeletionRequests").where("uid", "==", UID).get();
  await Promise.all(snap.docs.map((d) => d.ref.delete()));
  await firestore.collection("users").doc(UID).delete();
  const businesses = await firestore.collection("businesses").where("ownerUid", "==", UID).get();
  await Promise.all(businesses.docs.map((d) => d.ref.delete()));
}

describe("isRecentlyAuthenticated", () => {
  it("accepts an auth_time within the recent window", () => {
    expect(isRecentlyAuthenticated(nowSeconds - 60, nowSeconds * 1000)).toBe(true);
  });

  it("rejects an auth_time outside the recent window", () => {
    expect(isRecentlyAuthenticated(nowSeconds - 3600, nowSeconds * 1000)).toBe(false);
  });

  it("rejects a future auth_time (clock skew abuse)", () => {
    expect(isRecentlyAuthenticated(nowSeconds + 3600, nowSeconds * 1000)).toBe(false);
  });
});

describe("requestAccountDeletionHandler", () => {
  beforeEach(async () => {
    await firestore.collection("users").doc(UID).set({ schemaVersion: 1, accountStatus: "active" });
  });
  afterEach(cleanup);

  it("rejects a stale auth_time", async () => {
    await expect(
      requestAccountDeletionHandler(UID, nowSeconds - 3600, {
        businessDispositions: [],
        acknowledgedSubscriptionWarning: true,
      }),
    ).rejects.toBeInstanceOf(RequestAccountDeletionRecentAuthError);
  });

  it("rejects an unacknowledged subscription warning", async () => {
    await expect(
      requestAccountDeletionHandler(UID, nowSeconds, { businessDispositions: [], acknowledgedSubscriptionWarning: false }),
    ).rejects.toBeInstanceOf(RequestAccountDeletionValidationError);
  });

  it("rejects when an owned business has no disposition", async () => {
    await firestore.collection("businesses").doc("biz-1").set({ ownerUid: UID, name: "Test Biz" });

    await expect(
      requestAccountDeletionHandler(UID, nowSeconds, { businessDispositions: [], acknowledgedSubscriptionWarning: true }),
    ).rejects.toBeInstanceOf(RequestAccountDeletionBusinessCoverageError);
  });

  it("creates a scheduled request and flips accountStatus to deletion_pending when everything is valid", async () => {
    const result = await requestAccountDeletionHandler(UID, nowSeconds, {
      businessDispositions: [],
      acknowledgedSubscriptionWarning: true,
    });
    expect(result.requestId).toBeTruthy();

    const requestSnap = await firestore.collection("accountDeletionRequests").doc(result.requestId).get();
    expect(requestSnap.data()).toMatchObject({ uid: UID, status: "scheduled" });

    const userSnap = await firestore.collection("users").doc(UID).get();
    expect(userSnap.data()?.accountStatus).toBe("deletion_pending");
  });
});
