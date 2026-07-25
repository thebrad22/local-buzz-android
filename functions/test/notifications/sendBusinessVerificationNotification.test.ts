import { firestore } from "../../src/config/firebaseAdmin";
import { sendBusinessVerificationNotificationHandler } from "../../src/functions/notifications/sendBusinessVerificationNotification";

const BUSINESS_ID = "verify-test-business";
const OWNER_UID = "verify-owner";
const MANAGER_UID = "verify-manager";
const REQUEST_ID = "verify-request-1";

async function cleanup() {
  await firestore.collection("businesses").doc(BUSINESS_ID).delete();
  for (const uid of [OWNER_UID, MANAGER_UID]) {
    const snap = await firestore.collection("notifications").doc(uid).collection("items").get();
    await Promise.all(snap.docs.map((doc) => doc.ref.delete()));
  }
}

describe("sendBusinessVerificationNotificationHandler", () => {
  afterEach(cleanup);

  it("notifies both the owner and every manager when a request is approved", async () => {
    await firestore.collection("businesses").doc(BUSINESS_ID).set({
      name: "Test Biz",
      ownerUid: OWNER_UID,
      managerUids: [MANAGER_UID],
    });
    const before = { status: "pending" };
    const after = { status: "approved", businessId: BUSINESS_ID };
    const result = await sendBusinessVerificationNotificationHandler(REQUEST_ID, before, after);
    expect(result.notified).toBe(2);
  });

  it("does nothing when the status did not change", async () => {
    await firestore.collection("businesses").doc(BUSINESS_ID).set({ name: "Test Biz", ownerUid: OWNER_UID, managerUids: [] });
    const before = { status: "pending", businessId: BUSINESS_ID };
    const after = { status: "pending", businessId: BUSINESS_ID, notes: "edited" };
    const result = await sendBusinessVerificationNotificationHandler(REQUEST_ID, before, after);
    expect(result.notified).toBe(0);
  });

  it("does nothing for a non-terminal status transition (e.g. cancelled)", async () => {
    await firestore.collection("businesses").doc(BUSINESS_ID).set({ name: "Test Biz", ownerUid: OWNER_UID, managerUids: [] });
    const before = { status: "pending", businessId: BUSINESS_ID };
    const after = { status: "cancelled", businessId: BUSINESS_ID };
    const result = await sendBusinessVerificationNotificationHandler(REQUEST_ID, before, after);
    expect(result.notified).toBe(0);
  });

  it("surfaces reviewReason in a rejection", async () => {
    await firestore.collection("businesses").doc(BUSINESS_ID).set({ name: "Test Biz", ownerUid: OWNER_UID, managerUids: [] });
    const before = { status: "pending" };
    const after = { status: "rejected", businessId: BUSINESS_ID, reviewReason: "Address could not be verified." };
    const result = await sendBusinessVerificationNotificationHandler(REQUEST_ID, before, after);
    expect(result.notified).toBe(1);

    const snap = await firestore.collection("notifications").doc(OWNER_UID).collection("items").get();
    const body = snap.docs[0]?.data().body as string | undefined;
    expect(body).toContain("Address could not be verified.");
  });
});
