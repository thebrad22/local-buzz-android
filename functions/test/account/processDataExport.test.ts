import { firestore, storage } from "../../src/config/firebaseAdmin";
import { processDataExportHandler } from "../../src/functions/account/processDataExport";
import { dataExportStoragePath } from "../../src/contracts/account/dataExportContracts";

const UID = "export-process-uid-1";

async function seedRequestedRequest(): Promise<string> {
  const ref = firestore.collection("dataExportRequests").doc();
  await ref.set({
    uid: UID,
    schemaVersion: 1,
    status: "requested",
    downloadUrl: null,
    failureReason: null,
    requestedAt: new Date(),
    processedAt: null,
    expiresAt: null,
  });
  return ref.id;
}

async function cleanup(requestId: string) {
  await firestore.collection("dataExportRequests").doc(requestId).delete();
  await storage.bucket().file(dataExportStoragePath(UID, requestId)).delete({ ignoreNotFound: true });
  await firestore.collection("users").doc(UID).delete();
}

describe("processDataExportHandler", () => {
  it("writes the export file and marks the request ready", async () => {
    await firestore.collection("users").doc(UID).set({ schemaVersion: 1, displayName: "Export Test User" });
    const requestId = await seedRequestedRequest();

    await processDataExportHandler(requestId);

    const snap = await firestore.collection("dataExportRequests").doc(requestId).get();
    expect(snap.data()?.status).toBe("ready");
    expect(snap.data()?.expiresAt).toBeTruthy();

    const [contents] = await storage.bucket().file(dataExportStoragePath(UID, requestId)).download();
    const payload = JSON.parse(contents.toString("utf-8")) as { uid: string; account: { displayName: string } };
    expect(payload.uid).toBe(UID);
    expect(payload.account).toMatchObject({ displayName: "Export Test User" });

    await cleanup(requestId);
  });

  it("is a no-op for a request that isn't in 'requested' status", async () => {
    const requestId = await seedRequestedRequest();
    await firestore.collection("dataExportRequests").doc(requestId).update({ status: "ready" });

    await processDataExportHandler(requestId);

    const snap = await firestore.collection("dataExportRequests").doc(requestId).get();
    expect(snap.data()?.status).toBe("ready");

    await cleanup(requestId);
  });
});
