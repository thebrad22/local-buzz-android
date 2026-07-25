import { firestore } from "../../src/config/firebaseAdmin";
import { requestDataExportHandler, RequestDataExportRateLimitError } from "../../src/functions/account/requestDataExport";

const UID = "export-uid-1";

async function cleanup() {
  const snap = await firestore.collection("dataExportRequests").where("uid", "==", UID).get();
  await Promise.all(snap.docs.map((d) => d.ref.delete()));
}

describe("requestDataExportHandler", () => {
  afterEach(cleanup);

  it("creates a new request when none exists", async () => {
    const result = await requestDataExportHandler(UID);
    expect(result.requestId).toBeTruthy();
    const snap = await firestore.collection("dataExportRequests").doc(result.requestId).get();
    expect(snap.data()).toMatchObject({ uid: UID, status: "requested" });
  });

  it("returns the same requestId when a request is already in flight", async () => {
    const first = await requestDataExportHandler(UID);
    const second = await requestDataExportHandler(UID);
    expect(second.requestId).toBe(first.requestId);
  });

  it("rejects a new request within the rate-limit window once the in-flight one is resolved", async () => {
    const first = await requestDataExportHandler(UID);
    await firestore.collection("dataExportRequests").doc(first.requestId).update({ status: "ready" });

    await expect(requestDataExportHandler(UID)).rejects.toBeInstanceOf(RequestDataExportRateLimitError);
  });
});
