import { firestore, storage } from "../../src/config/firebaseAdmin";
import {
  createDataExportDownloadHandler,
  CreateDataExportDownloadForbiddenError,
  CreateDataExportDownloadNotFoundError,
  CreateDataExportDownloadNotReadyError,
} from "../../src/functions/account/createDataExportDownload";
import { dataExportStoragePath } from "../../src/contracts/account/dataExportContracts";

const UID = "download-uid-1";
const OTHER_UID = "download-uid-2";

async function seedRequest(status: string): Promise<string> {
  const ref = firestore.collection("dataExportRequests").doc();
  await ref.set({
    uid: UID,
    schemaVersion: 1,
    status,
    downloadUrl: null,
    failureReason: null,
    requestedAt: new Date(),
    processedAt: null,
    expiresAt: null,
  });
  return ref.id;
}

describe("createDataExportDownloadHandler", () => {
  afterEach(async () => {
    const snap = await firestore.collection("dataExportRequests").where("uid", "==", UID).get();
    await Promise.all(snap.docs.map((d) => d.ref.delete()));
  });

  it("rejects an unknown request", async () => {
    await expect(createDataExportDownloadHandler(UID, "does-not-exist")).rejects.toBeInstanceOf(
      CreateDataExportDownloadNotFoundError,
    );
  });

  it("rejects a request owned by a different uid", async () => {
    const requestId = await seedRequest("ready");
    await expect(createDataExportDownloadHandler(OTHER_UID, requestId)).rejects.toBeInstanceOf(
      CreateDataExportDownloadForbiddenError,
    );
  });

  it("rejects a request that isn't ready yet", async () => {
    const requestId = await seedRequest("processing");
    await expect(createDataExportDownloadHandler(UID, requestId)).rejects.toBeInstanceOf(
      CreateDataExportDownloadNotReadyError,
    );
  });

  // `getSignedUrl` needs a real service-account private key to sign the URL
  // (Cloud Storage's signing math runs locally, but still needs *some*
  // credential to sign with) — this project has no service account key at
  // all in this environment (Spark plan, no Blaze deployment ever
  // configured; see PROJECT_STATE.md). Verified by actually running this
  // against the real Storage emulator: it fails with "Could not load the
  // default credentials," not a code bug in `createDataExportDownloadHandler`
  // — a real deployed Cloud Function has an attached service-account
  // identity and signs successfully with no extra configuration. This test
  // asserts the ownership/status checks all pass and execution reaches the
  // actual signing call, which is as far as this environment can verify;
  // full signed-URL generation needs a real Blaze-plan deployment or a
  // downloaded service-account key to exercise locally.
  it("passes ownership/status checks and reaches Storage's signing call for a ready request", async () => {
    const requestId = await seedRequest("ready");
    const path = dataExportStoragePath(UID, requestId);
    await storage.bucket().file(path).save(Buffer.from("{}"), { contentType: "application/json" });

    await expect(createDataExportDownloadHandler(UID, requestId)).rejects.toThrow(
      /default credentials/i,
    );

    await storage.bucket().file(path).delete({ ignoreNotFound: true });
  });
});
