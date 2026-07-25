/**
 * Reads the protected `analyticsDaily` aggregate collection on behalf of a
 * business owner/manager, bypassing the client-side `firestore.rules`
 * restriction (`allow read: if isAdmin()` only, today — see
 * `feature/business/INTEGRATION_REQUIREMENTS.md`) via the Admin SDK. This
 * is the callable-based alternative to a `firestore.rules` change: it works
 * the moment this project can deploy Cloud Functions (Blaze plan), with no
 * rules change required at all. Never exposes a per-user identity or raw
 * event log — only the same summed daily counters `AnalyticsDailyDoc`
 * stores server-side.
 */
import { firestore } from "../../config/firebaseAdmin";
import { assertControlsBusiness, BusinessNotFoundError } from "./businessAuthorization";
import type { AnalyticsEntityType, AnalyticsSummaryRequestInput, AnalyticsSummaryResponse } from "../../contracts/business/schemas";

const ENTITY_COLLECTION: Record<AnalyticsEntityType, string> = { event: "events", special: "specials" };
const DEFAULT_WINDOW_DAYS = 30;
const COUNTER_FIELDS = [
  "detailViews", "saves", "unsaves", "shares", "directions", "calendarOpens", "ticketOpens",
  "sourceOpens", "offerOpens", "couponCopies", "phoneOpens", "websiteOpens", "socialOpens", "reports",
] as const;

function yyyyMmDdUtc(date: Date): string {
  return date.toISOString().slice(0, 10).replace(/-/g, "");
}

export async function getBusinessAnalyticsSummaryHandler(
  uid: string,
  input: AnalyticsSummaryRequestInput,
): Promise<AnalyticsSummaryResponse> {
  const entitySnap = await firestore.collection(ENTITY_COLLECTION[input.entityType]).doc(input.entityId).get();
  if (!entitySnap.exists) {
    throw new BusinessNotFoundError(`${input.entityType} ${input.entityId} does not exist`);
  }
  const businessId = entitySnap.data()?.businessId as string | undefined;
  if (!businessId) {
    throw new BusinessNotFoundError(`${input.entityType} ${input.entityId} has no owning business`);
  }
  await assertControlsBusiness(uid, businessId);

  const days = input.days ?? DEFAULT_WINDOW_DAYS;
  const now = new Date();
  const endExclusive = new Date(now.getTime() + 24 * 60 * 60 * 1000);
  const start = new Date(now.getTime() - (days - 1) * 24 * 60 * 60 * 1000);
  const prefix = `${input.entityType}_${input.entityId}`;

  const snapshot = await firestore
    .collection("analyticsDaily")
    .orderBy("__name__")
    .startAt(`${prefix}_${yyyyMmDdUtc(start)}`)
    .endBefore(`${prefix}_${yyyyMmDdUtc(endExclusive)}`)
    .get();

  const totals: Record<(typeof COUNTER_FIELDS)[number], number> = {
    detailViews: 0, saves: 0, unsaves: 0, shares: 0, directions: 0, calendarOpens: 0, ticketOpens: 0,
    sourceOpens: 0, offerOpens: 0, couponCopies: 0, phoneOpens: 0, websiteOpens: 0, socialOpens: 0, reports: 0,
  };
  let daysWithData = 0;
  for (const doc of snapshot.docs) {
    const data = doc.data();
    for (const field of COUNTER_FIELDS) {
      totals[field] += (data[field] as number | undefined) ?? 0;
    }
    daysWithData += 1;
  }

  return { entityType: input.entityType, entityId: input.entityId, ...totals, daysWithData };
}
