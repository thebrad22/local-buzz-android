import { Timestamp } from "firebase-admin/firestore";
import { firestore } from "../../src/config/firebaseAdmin";
import {
  detectMeaningfulEventChange,
  sendEventChangeNotificationsHandler,
} from "../../src/functions/notifications/sendEventChangeNotifications";

describe("detectMeaningfulEventChange", () => {
  it("detects a venue change on a published event", () => {
    const before = { status: "published", venueName: "Old Venue" };
    const after = { status: "published", venueName: "New Venue" };
    const result = detectMeaningfulEventChange(before, after);
    expect(result.changed).toBe(true);
    expect(result.changedFields).toContain("venueName");
  });

  it("ignores a purely cosmetic field change", () => {
    const before = { status: "published", venueName: "Same Venue", normalizedTitle: "old" };
    const after = { status: "published", venueName: "Same Venue", normalizedTitle: "new" };
    expect(detectMeaningfulEventChange(before, after).changed).toBe(false);
  });

  it("detects a fresh cancellation", () => {
    const before = { status: "published" };
    const after = { status: "cancelled" };
    const result = detectMeaningfulEventChange(before, after);
    expect(result.changed).toBe(true);
    expect(result.cancelled).toBe(true);
  });

  it("ignores field changes on a draft (nobody could have saved it)", () => {
    const before = { status: "draft", venueName: "A" };
    const after = { status: "draft", venueName: "B" };
    expect(detectMeaningfulEventChange(before, after).changed).toBe(false);
  });

  it("does not re-flag an already-cancelled event as newly cancelled", () => {
    const before = { status: "cancelled" };
    const after = { status: "cancelled", venueName: "irrelevant now" };
    expect(detectMeaningfulEventChange(before, after).changed).toBe(false);
  });
});

const UID = "event-change-saver";
const EVENT_ID = "change-event-1";

async function cleanup() {
  await firestore.doc(`users/${UID}/savedItems/event_${EVENT_ID}`).delete();
  const snap = await firestore.collection("notifications").doc(UID).collection("items").get();
  await Promise.all(snap.docs.map((doc) => doc.ref.delete()));
}

describe("sendEventChangeNotificationsHandler", () => {
  afterEach(cleanup);

  it("notifies a saver when a published event's venue changes", async () => {
    await firestore.doc(`users/${UID}/savedItems/event_${EVENT_ID}`).set({
      uid: UID,
      entityType: "event",
      entityId: EVENT_ID,
      createdAt: Timestamp.now(),
    });
    const before = { status: "published", venueName: "Old Venue", title: "Test Event" };
    const after = { status: "published", venueName: "New Venue", title: "Test Event", updatedAt: Timestamp.now() };
    const result = await sendEventChangeNotificationsHandler(EVENT_ID, before, after);
    expect(result.notified).toBe(1);
  });

  it("does not notify when nothing meaningful changed", async () => {
    await firestore.doc(`users/${UID}/savedItems/event_${EVENT_ID}`).set({
      uid: UID,
      entityType: "event",
      entityId: EVENT_ID,
      createdAt: Timestamp.now(),
    });
    const before = { status: "published", venueName: "Same", title: "A" };
    const after = { status: "published", venueName: "Same", title: "A" };
    const result = await sendEventChangeNotificationsHandler(EVENT_ID, before, after);
    expect(result.notified).toBe(0);
  });
});
