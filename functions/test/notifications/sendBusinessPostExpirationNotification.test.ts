import { Timestamp } from "firebase-admin/firestore";
import { firestore } from "../../src/config/firebaseAdmin";
import {
  sendBusinessPostExpirationNotificationsHandler,
  BUSINESS_POST_EXPIRATION_WINDOW_HOURS,
} from "../../src/functions/notifications/sendBusinessPostExpirationNotification";

const BUSINESS_ID = "expiring-post-business";
const OWNER_UID = "expiring-post-owner";
const EVENT_ID = "expiring-post-event";
const SPECIAL_ID = "expiring-post-special";

async function cleanup() {
  await firestore.collection("businesses").doc(BUSINESS_ID).delete();
  await firestore.collection("events").doc(EVENT_ID).delete();
  await firestore.collection("specials").doc(SPECIAL_ID).delete();
  const snap = await firestore.collection("notifications").doc(OWNER_UID).collection("items").get();
  await Promise.all(snap.docs.map((doc) => doc.ref.delete()));
}

describe("sendBusinessPostExpirationNotificationsHandler", () => {
  afterEach(cleanup);

  it("notifies the owner when their event ends within the window", async () => {
    const now = new Date();
    await firestore.collection("businesses").doc(BUSINESS_ID).set({ name: "Test Biz", ownerUid: OWNER_UID, managerUids: [] });
    await firestore.collection("events").doc(EVENT_ID).set({
      status: "published",
      businessId: BUSINESS_ID,
      title: "Ending Soon",
      startAt: Timestamp.fromDate(new Date(now.getTime() - 60 * 60 * 1000)),
      endAt: Timestamp.fromDate(new Date(now.getTime() + (BUSINESS_POST_EXPIRATION_WINDOW_HOURS - 1) * 60 * 60 * 1000)),
    });
    const result = await sendBusinessPostExpirationNotificationsHandler(now);
    expect(result.notified).toBeGreaterThanOrEqual(1);
  });

  it("notifies the owner when their special expires within the window", async () => {
    const now = new Date();
    await firestore.collection("businesses").doc(BUSINESS_ID).set({ name: "Test Biz", ownerUid: OWNER_UID, managerUids: [] });
    await firestore.collection("specials").doc(SPECIAL_ID).set({
      status: "published",
      businessId: BUSINESS_ID,
      title: "Deal Ending",
      expiresAt: Timestamp.fromDate(new Date(now.getTime() + (BUSINESS_POST_EXPIRATION_WINDOW_HOURS - 1) * 60 * 60 * 1000)),
    });
    const result = await sendBusinessPostExpirationNotificationsHandler(now);
    expect(result.notified).toBeGreaterThanOrEqual(1);
  });

  it("does not notify for content well outside the window", async () => {
    const now = new Date();
    await firestore.collection("businesses").doc(BUSINESS_ID).set({ name: "Test Biz", ownerUid: OWNER_UID, managerUids: [] });
    await firestore.collection("events").doc(EVENT_ID).set({
      status: "published",
      businessId: BUSINESS_ID,
      title: "Far Off",
      startAt: Timestamp.fromDate(new Date(now.getTime() + 10 * 24 * 60 * 60 * 1000)),
      endAt: Timestamp.fromDate(new Date(now.getTime() + 11 * 24 * 60 * 60 * 1000)),
    });
    const result = await sendBusinessPostExpirationNotificationsHandler(now);
    expect(result.notified).toBe(0);
  });
});
