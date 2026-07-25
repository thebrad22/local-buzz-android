import { Timestamp } from "firebase-admin/firestore";
import { firestore } from "../../src/config/firebaseAdmin";
import { removeStaleFcmTokensHandler, STALE_TOKEN_THRESHOLD_DAYS } from "../../src/functions/notifications/removeStaleFcmTokens";

const UID = "stale-token-uid";

async function cleanup() {
  const snap = await firestore.collection("fcmTokens").doc(UID).collection("tokens").get();
  await Promise.all(snap.docs.map((doc) => doc.ref.delete()));
}

describe("removeStaleFcmTokensHandler", () => {
  afterEach(cleanup);

  it("removes a token not seen in over the staleness threshold", async () => {
    const now = new Date();
    const oldSeen = new Date(now.getTime() - (STALE_TOKEN_THRESHOLD_DAYS + 5) * 24 * 60 * 60 * 1000);
    await firestore.collection("fcmTokens").doc(UID).collection("tokens").doc("stale-token").set({
      token: "abc",
      lastSeenAt: Timestamp.fromDate(oldSeen),
    });

    const result = await removeStaleFcmTokensHandler(now);
    expect(result.removed).toBeGreaterThanOrEqual(1);

    const snap = await firestore.collection("fcmTokens").doc(UID).collection("tokens").doc("stale-token").get();
    expect(snap.exists).toBe(false);
  });

  it("keeps a recently-seen token", async () => {
    const now = new Date();
    await firestore.collection("fcmTokens").doc(UID).collection("tokens").doc("fresh-token").set({
      token: "def",
      lastSeenAt: Timestamp.fromDate(now),
    });

    await removeStaleFcmTokensHandler(now);
    const snap = await firestore.collection("fcmTokens").doc(UID).collection("tokens").doc("fresh-token").get();
    expect(snap.exists).toBe(true);
  });

  it("keeps a token with no lastSeenAt at all (never guessed at)", async () => {
    const now = new Date();
    await firestore.collection("fcmTokens").doc(UID).collection("tokens").doc("no-lastseen-token").set({ token: "ghi" });

    await removeStaleFcmTokensHandler(now);
    const snap = await firestore.collection("fcmTokens").doc(UID).collection("tokens").doc("no-lastseen-token").get();
    expect(snap.exists).toBe(true);
  });
});
