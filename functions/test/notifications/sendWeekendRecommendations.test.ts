import { Timestamp } from "firebase-admin/firestore";
import { firestore } from "../../src/config/firebaseAdmin";
import {
  sendWeekendRecommendationsHandler,
  upcomingFriday5pmUtc,
  followingSunday1159pmUtc,
} from "../../src/functions/notifications/sendWeekendRecommendations";

describe("weekend window math", () => {
  it("computes Sunday 23:59:59 following a Friday 17:00", () => {
    const friday = new Date(Date.UTC(2026, 6, 24, 17, 0, 0));
    const sunday = followingSunday1159pmUtc(friday);
    expect(sunday.getUTCDay()).toBe(0);
    expect(sunday.getUTCHours()).toBe(23);
    expect(sunday.getUTCMinutes()).toBe(59);
    expect(sunday.getUTCSeconds()).toBe(59);
  });

  it("upcomingFriday5pmUtc always lands on a Friday, from any day of the week", () => {
    for (let offset = 0; offset < 7; offset += 1) {
      const now = new Date(Date.UTC(2026, 6, 20 + offset, 12, 0, 0));
      expect(upcomingFriday5pmUtc(now).getUTCDay()).toBe(5);
    }
  });
});

const UID = "weekend-rec-uid";
const EVENT_ID = "weekend-rec-event";

async function cleanup() {
  await firestore.doc(`users/${UID}`).delete();
  await firestore.doc(`users/${UID}/private/profile`).delete();
  await firestore.collection("events").doc(EVENT_ID).delete();
  const snap = await firestore.collection("notifications").doc(UID).collection("items").get();
  await Promise.all(snap.docs.map((doc) => doc.ref.delete()));
}

describe("sendWeekendRecommendationsHandler", () => {
  afterEach(cleanup);

  it("recommends a matching published event to an eligible, opted-in user", async () => {
    await firestore.doc(`users/${UID}`).set({ roles: ["user"] });
    await firestore.doc(`users/${UID}/private/profile`).set({
      notificationPreferences: { weekendRecommendations: true },
      homeCity: "Denver",
      homeState: "CO",
      interests: ["food"],
    });
    const now = new Date(Date.UTC(2026, 6, 24, 8, 0, 0)); // a Friday morning
    const friday = new Date(Date.UTC(2026, 6, 24, 17, 0, 0));
    await firestore.collection("events").doc(EVENT_ID).set({
      status: "published",
      sponsored: false,
      city: "Denver",
      category: "food",
      title: "Weekend Food Fest",
      startAt: Timestamp.fromDate(new Date(friday.getTime() + 60 * 60 * 1000)),
      popularityScore: 5,
    });

    const result = await sendWeekendRecommendationsHandler(now);
    expect(result.usersEligible).toBeGreaterThanOrEqual(1);
    expect(result.recommendationsSent).toBeGreaterThanOrEqual(1);

    const snap = await firestore.collection("notifications").doc(UID).collection("items").get();
    expect(snap.empty).toBe(false);
  }, 20000);

  it("never notifies a user who has not enabled the category", async () => {
    await firestore.doc(`users/${UID}`).set({ roles: ["user"] });
    await firestore.doc(`users/${UID}/private/profile`).set({
      notificationPreferences: { weekendRecommendations: false },
      homeCity: "Denver",
    });
    const now = new Date(Date.UTC(2026, 6, 24, 8, 0, 0));
    await sendWeekendRecommendationsHandler(now);

    const snap = await firestore.collection("notifications").doc(UID).collection("items").get();
    expect(snap.empty).toBe(true);
  });

  it("never notifies a user with no coarse location set", async () => {
    await firestore.doc(`users/${UID}`).set({ roles: ["user"] });
    await firestore.doc(`users/${UID}/private/profile`).set({
      notificationPreferences: { weekendRecommendations: true },
    });
    const now = new Date(Date.UTC(2026, 6, 24, 8, 0, 0));
    await sendWeekendRecommendationsHandler(now);

    const snap = await firestore.collection("notifications").doc(UID).collection("items").get();
    expect(snap.empty).toBe(true);
  });
});
