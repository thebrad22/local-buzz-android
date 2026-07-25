import { firestore } from "../../../src/config/firebaseAdmin";
import { getBusinessAnalyticsSummaryHandler } from "../../../src/services/business/analyticsAggregation";
import { BusinessAuthorizationError, BusinessNotFoundError } from "../../../src/services/business/businessAuthorization";

const BUSINESS_ID = "analytics-test-business";
const EVENT_ID = "analytics-test-event";

function todayDateKey(): string {
  return new Date().toISOString().slice(0, 10).replace(/-/g, "");
}

async function seedBusinessAndEvent() {
  await firestore.collection("businesses").doc(BUSINESS_ID).set({ ownerUid: "owner-uid", managerUids: [] });
  await firestore.collection("events").doc(EVENT_ID).set({ businessId: BUSINESS_ID, title: "Test Event" });
}

async function seedAnalyticsDay(detailViews: number, saves: number) {
  await firestore.collection("analyticsDaily").doc(`event_${EVENT_ID}_${todayDateKey()}`).set({
    entityType: "event", entityId: EVENT_ID, businessId: BUSINESS_ID, date: todayDateKey(), detailViews, saves,
  });
}

async function cleanup() {
  await firestore.collection("businesses").doc(BUSINESS_ID).delete();
  await firestore.collection("events").doc(EVENT_ID).delete();
  await firestore.collection("analyticsDaily").doc(`event_${EVENT_ID}_${todayDateKey()}`).delete();
}

describe("getBusinessAnalyticsSummaryHandler", () => {
  afterEach(cleanup);

  it("sums today's aggregate doc for the owner", async () => {
    await seedBusinessAndEvent();
    await seedAnalyticsDay(5, 2);

    const result = await getBusinessAnalyticsSummaryHandler("owner-uid", { entityType: "event", entityId: EVENT_ID });
    expect(result.detailViews).toBe(5);
    expect(result.saves).toBe(2);
    expect(result.daysWithData).toBe(1);
  });

  it("returns zeroed totals when there is no analytics data yet", async () => {
    await seedBusinessAndEvent();
    const result = await getBusinessAnalyticsSummaryHandler("owner-uid", { entityType: "event", entityId: EVENT_ID });
    expect(result.detailViews).toBe(0);
    expect(result.daysWithData).toBe(0);
  });

  it("rejects a caller who does not control the business", async () => {
    await seedBusinessAndEvent();
    await expect(
      getBusinessAnalyticsSummaryHandler("stranger-uid", { entityType: "event", entityId: EVENT_ID }),
    ).rejects.toBeInstanceOf(BusinessAuthorizationError);
  });

  it("rejects a non-existent entity", async () => {
    await expect(
      getBusinessAnalyticsSummaryHandler("owner-uid", { entityType: "event", entityId: "does-not-exist" }),
    ).rejects.toBeInstanceOf(BusinessNotFoundError);
  });
});
