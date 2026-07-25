/**
 * `recordEngagementHandler` runs on the real Admin SDK (bypasses rules by
 * design), so — like `provisionUserProfile.test.ts` — this only needs the
 * Firestore emulator running, not a `RulesTestEnvironment`.
 */
import { firestore } from "../../src/config/firebaseAdmin";
import {
  recordEngagementHandler,
  RecordEngagementNotFoundError,
  RecordEngagementValidationError,
} from "../../src/functions/analytics/recordEngagement";

const UID = "reporter-uid";

async function seedEvent(eventId: string) {
  await firestore.collection("events").doc(eventId).set({ title: "Demo Event", status: "published" });
}

async function cleanup(eventId: string, businessId?: string) {
  await firestore.collection("events").doc(eventId).delete();
  if (businessId) await firestore.collection("businesses").doc(businessId).delete();
  const aggregates = await firestore.collection("analyticsDaily").where("entityId", "==", eventId).get();
  await Promise.all(aggregates.docs.map((doc) => doc.ref.delete()));
}

describe("recordEngagementHandler", () => {
  afterEach(async () => {
    await cleanup("event-1");
  });

  it("increments the mapped aggregate field for a valid event action", async () => {
    await seedEvent("event-1");
    const result = await recordEngagementHandler(UID, { entityType: "event", entityId: "event-1", actionType: "detail_view" });
    expect(result.recorded).toBe(true);

    const dateKey = new Date().toISOString().slice(0, 10).replace(/-/g, "");
    const snap = await firestore.collection("analyticsDaily").doc(`event_event-1_${dateKey}`).get();
    expect(snap.exists).toBe(true);
    expect(snap.data()).toMatchObject({ entityType: "event", entityId: "event-1", detailViews: 1 });
  });

  it("rejects an invalid entity type", async () => {
    await seedEvent("event-1");
    await expect(
      recordEngagementHandler(UID, { entityType: "not-a-type", entityId: "event-1", actionType: "save" }),
    ).rejects.toBeInstanceOf(RecordEngagementValidationError);
  });

  it("rejects an invalid action type", async () => {
    await seedEvent("event-1");
    await expect(
      recordEngagementHandler(UID, { entityType: "event", entityId: "event-1", actionType: "not-a-real-action" }),
    ).rejects.toBeInstanceOf(RecordEngagementValidationError);
  });

  it("rejects a missing entity", async () => {
    await expect(
      recordEngagementHandler(UID, { entityType: "event", entityId: "does-not-exist", actionType: "save" }),
    ).rejects.toBeInstanceOf(RecordEngagementNotFoundError);
  });

  it("does not double-count a duplicate idempotency key", async () => {
    await seedEvent("event-1");
    const key = `dedup-test-${Date.now()}`;
    const first = await recordEngagementHandler(UID, { entityType: "event", entityId: "event-1", actionType: "save", idempotencyKey: key });
    const second = await recordEngagementHandler(UID, { entityType: "event", entityId: "event-1", actionType: "save", idempotencyKey: key });
    expect(first.recorded).toBe(true);
    expect(second.recorded).toBe(false);

    const dateKey = new Date().toISOString().slice(0, 10).replace(/-/g, "");
    const snap = await firestore.collection("analyticsDaily").doc(`event_event-1_${dateKey}`).get();
    expect(snap.data()?.saves).toBe(1);

    await firestore.collection("analyticsDedup").doc(key).delete();
  });

  it("increments separate counters independently across different action types", async () => {
    await seedEvent("event-1");
    await recordEngagementHandler(UID, { entityType: "event", entityId: "event-1", actionType: "share" });
    await recordEngagementHandler(UID, { entityType: "event", entityId: "event-1", actionType: "share" });
    await recordEngagementHandler(UID, { entityType: "event", entityId: "event-1", actionType: "directions" });

    const dateKey = new Date().toISOString().slice(0, 10).replace(/-/g, "");
    const snap = await firestore.collection("analyticsDaily").doc(`event_event-1_${dateKey}`).get();
    expect(snap.data()).toMatchObject({ shares: 2, directions: 1 });
  });

  it("stores no personal fields (no uid) on the aggregate document", async () => {
    await seedEvent("event-1");
    await recordEngagementHandler(UID, { entityType: "event", entityId: "event-1", actionType: "save" });
    const dateKey = new Date().toISOString().slice(0, 10).replace(/-/g, "");
    const snap = await firestore.collection("analyticsDaily").doc(`event_event-1_${dateKey}`).get();
    expect(Object.keys(snap.data() ?? {})).not.toContain("uid");
  });

  it("enforces a per-minute rate limit per uid", async () => {
    await seedEvent("event-1");
    const rateLimitUid = "rate-limit-uid";
    for (let i = 0; i < 60; i += 1) {
      await recordEngagementHandler(rateLimitUid, { entityType: "event", entityId: "event-1", actionType: "detail_view" });
    }
    await expect(
      recordEngagementHandler(rateLimitUid, { entityType: "event", entityId: "event-1", actionType: "detail_view" }),
    ).rejects.toThrow("Too many engagement events");

    const now = new Date();
    const bucket = `${rateLimitUid}_${now.toISOString().slice(0, 10).replace(/-/g, "")}${String(now.getUTCHours()).padStart(2, "0")}${String(now.getUTCMinutes()).padStart(2, "0")}`;
    await firestore.collection("engagementRateLimits").doc(bucket).delete();
  }, 30000);
});
