import { firestore, storage } from "../../src/config/firebaseAdmin";
import {
  deleteDataExportHandler,
  DeleteDataExportForbiddenError,
  DeleteDataExportNotFoundError,
} from "../../src/functions/account/deleteDataExport";
import { dataExportStoragePath } from "../../src/contracts/account/dataExportContracts";

const UID = "delete-export-uid-1";

describe("deleteDataExportHandler", () => {
  it("rejects an unknown request", async () => {
    await expect(deleteDataExportHandler(UID, "does-not-exist")).rejects.toBeInstanceOf(DeleteDataExportNotFoundError);
  });

  it("rejects a request owned by a different uid", async () => {
    const ref = firestore.collection("dataExportRequests").doc();
    await ref.set({ uid: UID, schemaVersion: 1, status: "ready", downloadUrl: null, failureReason: null, requestedAt: new Date(), processedAt: null, expiresAt: null });

    await expect(deleteDataExportHandler("someone-else", ref.id)).rejects.toBeInstanceOf(DeleteDataExportForbiddenError);

    await ref.delete();
  });

  it("deletes both the Firestore record and the Storage file", async () => {
    const ref = firestore.collection("dataExportRequests").doc();
    await ref.set({ uid: UID, schemaVersion: 1, status: "ready", downloadUrl: null, failureReason: null, requestedAt: new Date(), processedAt: null, expiresAt: null });
    const path = dataExportStoragePath(UID, ref.id);
    await storage.bucket().file(path).save(Buffer.from("{}"));

    await deleteDataExportHandler(UID, ref.id);

    const snap = await ref.get();
    expect(snap.exists).toBe(false);
    const [exists] = await storage.bucket().file(path).exists();
    expect(exists).toBe(false);
  });
});
