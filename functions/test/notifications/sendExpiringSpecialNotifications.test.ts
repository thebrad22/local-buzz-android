import { Timestamp } from "firebase-admin/firestore";
import { firestore } from "../../src/config/firebaseAdmin";
import {
  sendExpiringSpecialNotificationsHandler,
  EXPIRING_SPECIAL_WINDOW_HOURS,
} from "../../src/functions/notifications/sendExpiringSpecialNotifications";

const UID = "special-saver";
const SPECIAL_ID = "expiring-special-1";

async function cleanup() {
  await firestore.collection("specials").doc(SPECIAL_ID).delete();
  await firestore.doc(`users/${UID}/savedItems/special_${SPECIAL_ID}`).delete();
  const snap = await firestore.collection("notifications").doc(UID).collection("items").get();
  await Promise.all(snap.docs.map((doc) => doc.ref.delete()));
}

describe("sendExpiringSpecialNotificationsHandler", () => {
  afterEach(cleanup);

  it("notifies a saver whose special expires within the window", async () => {
    const now = new Date();
    const expiresAt = new Date(now.getTime() + EXPIRING_SPECIAL_WINDOW_HOURS * 60 * 60 * 1000);
    await firestore.collection("specials").doc(SPECIAL_ID).set({
      title: "Half Off",
      status: "published",
      expiresAt: Timestamp.fromDate(expiresAt),
    });
    await firestore.doc(`users/${UID}/savedItems/special_${SPECIAL_ID}`).set({
      uid: UID,
      entityType: "special",
      entityId: SPECIAL_ID,
      createdAt: Timestamp.now(),
    });

    const result = await sendExpiringSpecialNotificationsHandler(now);
    expect(result.remindersSent).toBeGreaterThanOrEqual(1);
  });

  it("never matches an already-expired special", async () => {
    const now = new Date();
    const expiresAt = new Date(now.getTime() - 60 * 60 * 1000);
    await firestore.collection("specials").doc(SPECIAL_ID).set({
      title: "Expired",
      status: "expired",
      expiresAt: Timestamp.fromDate(expiresAt),
    });
    await firestore.doc(`users/${UID}/savedItems/special_${SPECIAL_ID}`).set({
      uid: UID,
      entityType: "special",
      entityId: SPECIAL_ID,
      createdAt: Timestamp.now(),
    });

    const result = await sendExpiringSpecialNotificationsHandler(now);
    expect(result.specialsMatched).toBe(0);
  });
});
