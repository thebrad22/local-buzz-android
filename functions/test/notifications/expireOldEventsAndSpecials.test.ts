import { Timestamp } from "firebase-admin/firestore";
import { firestore } from "../../src/config/firebaseAdmin";
import { expireOldEventsAndSpecialsHandler } from "../../src/functions/notifications/expireOldEventsAndSpecials";

const EVENT_ID = "expire-test-event";
const SPECIAL_ID = "expire-test-special";

async function cleanup() {
  await firestore.collection("events").doc(EVENT_ID).delete();
  await firestore.collection("specials").doc(SPECIAL_ID).delete();
}

describe("expireOldEventsAndSpecialsHandler", () => {
  afterEach(cleanup);

  it("expires a published event whose endAt has passed", async () => {
    const now = new Date();
    await firestore.collection("events").doc(EVENT_ID).set({
      status: "published",
      startAt: Timestamp.fromDate(new Date(now.getTime() - 5 * 60 * 60 * 1000)),
      endAt: Timestamp.fromDate(new Date(now.getTime() - 60 * 60 * 1000)),
    });
    const result = await expireOldEventsAndSpecialsHandler(now);
    expect(result.eventsExpired).toBeGreaterThanOrEqual(1);
    const snap = await firestore.collection("events").doc(EVENT_ID).get();
    expect(snap.data()?.status).toBe("expired");
  });

  it("does not expire an event that has not started yet", async () => {
    const now = new Date();
    await firestore.collection("events").doc(EVENT_ID).set({
      status: "published",
      startAt: Timestamp.fromDate(new Date(now.getTime() + 60 * 60 * 1000)),
    });
    await expireOldEventsAndSpecialsHandler(now);
    const snap = await firestore.collection("events").doc(EVENT_ID).get();
    expect(snap.data()?.status).toBe("published");
  });

  it("treats startAt as the end for an event with no endAt", async () => {
    const now = new Date();
    await firestore.collection("events").doc(EVENT_ID).set({
      status: "published",
      startAt: Timestamp.fromDate(new Date(now.getTime() - 60 * 60 * 1000)),
    });
    const result = await expireOldEventsAndSpecialsHandler(now);
    expect(result.eventsExpired).toBeGreaterThanOrEqual(1);
  });

  it("expires a published special whose expiresAt has passed", async () => {
    const now = new Date();
    await firestore.collection("specials").doc(SPECIAL_ID).set({
      status: "published",
      expiresAt: Timestamp.fromDate(new Date(now.getTime() - 60 * 60 * 1000)),
    });
    const result = await expireOldEventsAndSpecialsHandler(now);
    expect(result.specialsExpired).toBeGreaterThanOrEqual(1);
    const snap = await firestore.collection("specials").doc(SPECIAL_ID).get();
    expect(snap.data()?.status).toBe("expired");
  });
});
