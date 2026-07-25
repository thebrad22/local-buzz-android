import { Timestamp } from "firebase-admin/firestore";
import { firestore } from "../../src/config/firebaseAdmin";
import { sendSavedEventRemindersHandler } from "../../src/functions/notifications/sendSavedEventReminders";

const UID = "saver-uid";
const EVENT_ID = "reminder-event-1";

async function cleanup() {
  await firestore.collection("events").doc(EVENT_ID).delete();
  await firestore.doc(`users/${UID}/savedItems/event_${EVENT_ID}`).delete();
  const snap = await firestore.collection("notifications").doc(UID).collection("items").get();
  await Promise.all(snap.docs.map((doc) => doc.ref.delete()));
}

describe("sendSavedEventRemindersHandler", () => {
  afterEach(cleanup);

  it("notifies a user who saved a published event starting in ~24 hours", async () => {
    const now = new Date();
    const startAt = new Date(now.getTime() + 24 * 60 * 60 * 1000);
    await firestore.collection("events").doc(EVENT_ID).set({
      title: "Reminder Test Event",
      status: "published",
      startAt: Timestamp.fromDate(startAt),
    });
    await firestore.doc(`users/${UID}/savedItems/event_${EVENT_ID}`).set({
      uid: UID,
      entityType: "event",
      entityId: EVENT_ID,
      createdAt: Timestamp.now(),
    });

    const result = await sendSavedEventRemindersHandler(now);
    expect(result.remindersSent).toBeGreaterThanOrEqual(1);

    const snap = await firestore
      .collection("notifications")
      .doc(UID)
      .collection("items")
      .doc(`${UID}_event_reminder_${EVENT_ID}_24h`)
      .get();
    expect(snap.exists).toBe(true);
  });

  it("does not match a cancelled event at all", async () => {
    const now = new Date();
    const startAt = new Date(now.getTime() + 24 * 60 * 60 * 1000);
    await firestore.collection("events").doc(EVENT_ID).set({
      title: "Cancelled Event",
      status: "cancelled",
      startAt: Timestamp.fromDate(startAt),
    });
    await firestore.doc(`users/${UID}/savedItems/event_${EVENT_ID}`).set({
      uid: UID,
      entityType: "event",
      entityId: EVENT_ID,
      createdAt: Timestamp.now(),
    });

    const result = await sendSavedEventRemindersHandler(now);
    expect(result.eventsMatched).toBe(0);
  });

  it("does not send the same window's reminder twice (dedup across runs)", async () => {
    const now = new Date();
    const startAt = new Date(now.getTime() + 24 * 60 * 60 * 1000);
    await firestore.collection("events").doc(EVENT_ID).set({
      title: "Reminder Test Event",
      status: "published",
      startAt: Timestamp.fromDate(startAt),
    });
    await firestore.doc(`users/${UID}/savedItems/event_${EVENT_ID}`).set({
      uid: UID,
      entityType: "event",
      entityId: EVENT_ID,
      createdAt: Timestamp.now(),
    });

    const first = await sendSavedEventRemindersHandler(now);
    const second = await sendSavedEventRemindersHandler(now);
    expect(first.remindersSent).toBeGreaterThanOrEqual(1);
    expect(second.remindersSent).toBe(0);
  }, 20000);
});
