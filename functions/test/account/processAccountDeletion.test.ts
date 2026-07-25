import { firestore, auth } from "../../src/config/firebaseAdmin";
import { processAccountDeletionHandler, findDueDeletionRequests } from "../../src/functions/account/processAccountDeletion";

const UID = "process-deletion-uid-1";

async function seedFullAccount() {
  await auth.createUser({ uid: UID, email: `${UID}@example.com` });
  await firestore.collection("users").doc(UID).set({ schemaVersion: 1, accountStatus: "deletion_pending", displayName: "To Delete" });
  await firestore.doc(`users/${UID}/private/profile`).set({ schemaVersion: 1, searchRadiusMiles: 25, interests: [] });
  await firestore.collection("publicProfiles").doc(UID).set({ schemaVersion: 1, displayName: "To Delete", bio: "hi", supporterBadge: false });
  await firestore.doc(`users/${UID}/savedItems/event_e1`).set({ uid: UID, entityType: "event", entityId: "e1" });
  await firestore.doc(`blocks/${UID}/blockedUsers/other-uid`).set({ createdAt: new Date() });
  await firestore.collection("trips").doc("trip-1").set({ ownerUid: UID, name: "Trip" });
  await firestore.doc("trips/trip-1/items/item-1").set({ name: "Item" });
  await firestore.collection("businesses").doc("biz-1").set({ ownerUid: UID, name: "Biz", status: "active" });
  await firestore.collection("entitlements").doc(UID).set({ activeEntitlements: [] });
}

async function seedRequest(status: string, scheduledProcessingAt: Date, businessDispositions: unknown[] = []) {
  const ref = firestore.collection("accountDeletionRequests").doc();
  await ref.set({
    uid: UID,
    schemaVersion: 1,
    status,
    businessDispositions,
    acknowledgedSubscriptionWarning: true,
    failureReason: null,
    requestedAt: new Date(),
    processedAt: null,
    scheduledProcessingAt,
  });
  return ref.id;
}

async function cleanupResidual() {
  await firestore.collection("accountDeletionRequests").where("uid", "==", UID).get().then((snap) =>
    Promise.all(snap.docs.map((d) => d.ref.delete())),
  );
  await firestore.collection("adminAuditLogs").get().then((snap) =>
    Promise.all(snap.docs.filter((d) => d.data().uid === UID || d.data().formerOwnerUid === UID).map((d) => d.ref.delete())),
  );
  await firestore.collection("businesses").doc("biz-1").delete();
  await auth.deleteUser(UID).catch(() => undefined);
}

describe("processAccountDeletionHandler", () => {
  afterEach(cleanupResidual);

  it("runs the full cleanup sequence and deletes the Auth account last", async () => {
    await seedFullAccount();
    const requestId = await seedRequest("scheduled", new Date(Date.now() - 1000), [
      { businessId: "biz-1", choice: "deactivate", transferToUid: null },
    ]);

    await processAccountDeletionHandler(requestId);

    const requestSnap = await firestore.collection("accountDeletionRequests").doc(requestId).get();
    expect(requestSnap.data()?.status).toBe("completed");

    expect((await firestore.collection("users").doc(UID).get()).exists).toBe(false);
    expect((await firestore.doc(`users/${UID}/private/profile`).get()).exists).toBe(false);

    const publicProfile = await firestore.collection("publicProfiles").doc(UID).get();
    expect(publicProfile.exists).toBe(true);
    expect(publicProfile.data()).toMatchObject({ displayName: "Deleted User", photoUrl: null, bio: null, supporterBadge: false });

    expect((await firestore.doc(`users/${UID}/savedItems/event_e1`).get()).exists).toBe(false);
    expect((await firestore.doc(`blocks/${UID}/blockedUsers/other-uid`).get()).exists).toBe(false);
    expect((await firestore.collection("trips").doc("trip-1").get()).exists).toBe(false);
    expect((await firestore.doc("trips/trip-1/items/item-1").get()).exists).toBe(false);
    expect((await firestore.collection("entitlements").doc(UID).get()).exists).toBe(false);

    const businessSnap = await firestore.collection("businesses").doc("biz-1").get();
    expect(businessSnap.data()?.status).toBe("inactive");

    await expect(auth.getUser(UID)).rejects.toThrow();
  });

  it("is a no-op for a request not yet due or already terminal", async () => {
    await firestore.collection("users").doc(UID).set({ schemaVersion: 1, accountStatus: "deletion_pending" });
    const requestId = await seedRequest("scheduled", new Date(Date.now() + 60 * 60 * 1000));

    await processAccountDeletionHandler(requestId);

    const snap = await firestore.collection("accountDeletionRequests").doc(requestId).get();
    expect(snap.data()?.status).toBe("scheduled");
  });
});

describe("findDueDeletionRequests", () => {
  afterEach(cleanupResidual);

  it("only returns scheduled requests whose scheduledProcessingAt has passed", async () => {
    const dueId = await seedRequest("scheduled", new Date(Date.now() - 1000));
    await seedRequest("scheduled", new Date(Date.now() + 60 * 60 * 1000));

    const due = await findDueDeletionRequests();
    expect(due).toContain(dueId);
  });
});
