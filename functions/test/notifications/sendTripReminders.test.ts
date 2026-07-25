import { firestore } from "../../src/config/firebaseAdmin";
import { sendTripRemindersHandler } from "../../src/functions/notifications/sendTripReminders";
import { dateKeyInTimezone } from "../../src/services/notifications/timezoneUtil";

const TRIP_ID = "reminder-trip-1";
const OWNER_UID = "trip-owner";

async function cleanup() {
  await firestore.collection("trips").doc(TRIP_ID).collection("items").doc("item-1").delete();
  await firestore.collection("trips").doc(TRIP_ID).delete();
  const snap = await firestore.collection("notifications").doc(OWNER_UID).collection("items").get();
  await Promise.all(snap.docs.map((doc) => doc.ref.delete()));
}

describe("sendTripRemindersHandler", () => {
  afterEach(cleanup);

  it("notifies the owner when a trip starts tomorrow", async () => {
    const now = new Date();
    const tomorrowKey = dateKeyInTimezone(new Date(now.getTime() + 24 * 60 * 60 * 1000), "UTC");
    await firestore.collection("trips").doc(TRIP_ID).set({
      ownerUid: OWNER_UID,
      name: "Test Trip",
      status: "active",
      startDate: tomorrowKey,
      timezone: "UTC",
    });

    const result = await sendTripRemindersHandler(now);
    expect(result.tripsStartingSoon).toBe(1);
    expect(result.remindersSent).toBeGreaterThanOrEqual(1);
  });

  it("notifies for an itinerary item scheduled today", async () => {
    const now = new Date();
    const todayKey = dateKeyInTimezone(now, "UTC");
    await firestore.collection("trips").doc(TRIP_ID).set({
      ownerUid: OWNER_UID,
      name: "Test Trip",
      status: "active",
      startDate: "2000-01-01",
      timezone: "UTC",
    });
    await firestore.collection("trips").doc(TRIP_ID).collection("items").doc("item-1").set({
      title: "Museum Visit",
      date: todayKey,
      startTime: "14:00",
    });

    const result = await sendTripRemindersHandler(now);
    expect(result.itineraryItemsToday).toBe(1);
    expect(result.remindersSent).toBeGreaterThanOrEqual(1);
  });

  it("does not consider an archived trip at all", async () => {
    const now = new Date();
    const tomorrowKey = dateKeyInTimezone(new Date(now.getTime() + 24 * 60 * 60 * 1000), "UTC");
    await firestore.collection("trips").doc(TRIP_ID).set({
      ownerUid: OWNER_UID,
      name: "Old Trip",
      status: "archived",
      startDate: tomorrowKey,
      timezone: "UTC",
    });

    const result = await sendTripRemindersHandler(now);
    expect(result.tripsStartingSoon).toBe(0);
  });
});
