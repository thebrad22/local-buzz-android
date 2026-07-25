import { firestore, storage } from "../../src/config/firebaseAdmin";
import { expireDataExportsHandler } from "../../src/functions/account/expireDataExports";
import { dataExportStoragePath } from "../../src/contracts/account/dataExportContracts";

const UID = "expire-uid-1";

async function seedReady(expiresAt: Date): Promise<string> {
  const ref = firestore.collection("dataExportRequests").doc();
  await ref.set({
    uid: UID,
    schemaVersion: 1,
    status: "ready",
    downloadUrl: null,
    failureReason: null,
    requestedAt: new Date(),
    processedAt: new Date(),
    expiresAt,
  });
  await storage.bucket().file(dataExportStoragePath(UID, ref.id)).save(Buffer.from("{}"));
  return ref.id;
}

describe("expireDataExportsHandler", () => {
  afterEach(async () => {
    const snap = await firestore.collection("dataExportRequests").where("uid", "==", UID).get();
    await Promise.all(snap.docs.map((d) => d.ref.delete()));
  });

  it("expires a ready export past its expiresAt and deletes the Storage file", async () => {
    const past = new Date(Date.now() - 1000);
    const requestId = await seedReady(past);

    const count = await expireDataExportsHandler();
    expect(count).toBeGreaterThanOrEqual(1);

    const snap = await firestore.collection("dataExportRequests").doc(requestId).get();
    expect(snap.data()?.status).toBe("expired");
    const [exists] = await storage.bucket().file(dataExportStoragePath(UID, requestId)).exists();
    expect(exists).toBe(false);
  });

  it("leaves a not-yet-expired ready export untouched", async () => {
    const future = new Date(Date.now() + 60 * 60 * 1000);
    const requestId = await seedReady(future);

    await expireDataExportsHandler();

    const snap = await firestore.collection("dataExportRequests").doc(requestId).get();
    expect(snap.data()?.status).toBe("ready");

    await storage.bucket().file(dataExportStoragePath(UID, requestId)).delete({ ignoreNotFound: true });
  });
});
