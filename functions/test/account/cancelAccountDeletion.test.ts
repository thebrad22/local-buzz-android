import { firestore } from "../../src/config/firebaseAdmin";
import {
  cancelAccountDeletionHandler,
  CancelAccountDeletionForbiddenError,
  CancelAccountDeletionNotFoundError,
  CancelAccountDeletionTooLateError,
} from "../../src/functions/account/cancelAccountDeletion";

const UID = "cancel-deletion-uid-1";

async function seedRequest(status: string): Promise<string> {
  const ref = firestore.collection("accountDeletionRequests").doc();
  await ref.set({
    uid: UID,
    schemaVersion: 1,
    status,
    businessDispositions: [],
    acknowledgedSubscriptionWarning: true,
    failureReason: null,
    requestedAt: new Date(),
    processedAt: null,
    scheduledProcessingAt: new Date(Date.now() + 60 * 60 * 1000),
  });
  return ref.id;
}

describe("cancelAccountDeletionHandler", () => {
  beforeEach(async () => {
    await firestore.collection("users").doc(UID).set({ schemaVersion: 1, accountStatus: "deletion_pending" });
  });
  afterEach(async () => {
    const snap = await firestore.collection("accountDeletionRequests").where("uid", "==", UID).get();
    await Promise.all(snap.docs.map((d) => d.ref.delete()));
    await firestore.collection("users").doc(UID).delete();
  });

  it("rejects an unknown request", async () => {
    await expect(cancelAccountDeletionHandler(UID, "does-not-exist")).rejects.toBeInstanceOf(CancelAccountDeletionNotFoundError);
  });

  it("rejects a request owned by a different uid", async () => {
    const requestId = await seedRequest("scheduled");
    await expect(cancelAccountDeletionHandler("someone-else", requestId)).rejects.toBeInstanceOf(CancelAccountDeletionForbiddenError);
  });

  it("rejects cancelling a request already processing", async () => {
    const requestId = await seedRequest("processing");
    await expect(cancelAccountDeletionHandler(UID, requestId)).rejects.toBeInstanceOf(CancelAccountDeletionTooLateError);
  });

  it("cancels a scheduled request and restores accountStatus", async () => {
    const requestId = await seedRequest("scheduled");
    await cancelAccountDeletionHandler(UID, requestId);

    const requestSnap = await firestore.collection("accountDeletionRequests").doc(requestId).get();
    expect(requestSnap.data()?.status).toBe("cancelled");
    const userSnap = await firestore.collection("users").doc(UID).get();
    expect(userSnap.data()?.accountStatus).toBe("active");
  });
});
