import { firestore, auth } from "../../src/config/firebaseAdmin";
import { runAccountDeletionCleanup } from "../../src/services/account/accountDeletionService";

const UID = "cleanup-service-uid-1";

async function cleanupResidual() {
  await firestore.collection("businesses").doc("biz-transfer").delete();
  await firestore.collection("businesses").doc("biz-review").delete();
  const audits = await firestore.collection("adminAuditLogs").where("formerOwnerUid", "==", UID).get();
  await Promise.all(audits.docs.map((d) => d.ref.delete()));
  await firestore.collection("users").doc(UID).delete();
  await auth.deleteUser(UID).catch(() => undefined);
}

describe("runAccountDeletionCleanup — business disposition choices", () => {
  afterEach(cleanupResidual);

  it("transfers ownership when disposition is 'transfer' with a target uid", async () => {
    await auth.createUser({ uid: UID, email: `${UID}@example.com` });
    await firestore.collection("users").doc(UID).set({ schemaVersion: 1 });
    await firestore.collection("businesses").doc("biz-transfer").set({ ownerUid: UID, name: "Transfer Biz", status: "active" });

    const outcome = await runAccountDeletionCleanup(UID, [
      { businessId: "biz-transfer", choice: "transfer", transferToUid: "new-owner-uid" },
    ]);

    expect(outcome.businessesTransferred).toBe(1);
    const snap = await firestore.collection("businesses").doc("biz-transfer").get();
    expect(snap.data()?.ownerUid).toBe("new-owner-uid");
  });

  it("writes an admin audit log entry when disposition is 'request_support_review'", async () => {
    await auth.createUser({ uid: UID, email: `${UID}@example.com` });
    await firestore.collection("users").doc(UID).set({ schemaVersion: 1 });
    await firestore.collection("businesses").doc("biz-review").set({ ownerUid: UID, name: "Review Biz", status: "active" });

    const outcome = await runAccountDeletionCleanup(UID, [
      { businessId: "biz-review", choice: "request_support_review", transferToUid: null },
    ]);

    expect(outcome.businessesFlaggedForReview).toBe(1);
    const audits = await firestore.collection("adminAuditLogs").where("formerOwnerUid", "==", UID).get();
    expect(audits.docs).toHaveLength(1);
    expect(audits.docs.at(0)?.data()).toMatchObject({ businessId: "biz-review", type: "business_disposition_review_requested" });

    // Business itself is left untouched, per spec ("do not silently orphan").
    const snap = await firestore.collection("businesses").doc("biz-review").get();
    expect(snap.data()?.status).toBe("active");
  });
});
