/**
 * Aggregated, privacy-safe operational metrics
 * (`ANALYTICS_AND_CONFIG.md`'s "Operational metrics" section) — every
 * number is a collection-level count over a bounded lookback window, never
 * a per-user breakdown. Two metrics the brief lists (push-delivery
 * failures, Function error rate) have no data source wired up in this
 * environment — there is no Cloud Logging sink or FCM delivery-receipt
 * pipeline anywhere in this repo — so they're reported as `null` rather
 * than a fabricated `0`, matching this project's "flag known gaps instead
 * of silently claiming coverage" convention (see `PROJECT_STATE.md`'s
 * Known Issues sections for prior examples of this exact pattern).
 */
import { firestore } from "../../config/firebaseAdmin";

async function countSince(collection: string, field: string, since: Date, extra?: [string, FirebaseFirestore.WhereFilterOp, unknown]): Promise<number> {
  let query: FirebaseFirestore.Query = firestore.collection(collection).where(field, ">=", since);
  if (extra) {
    query = query.where(extra[0], extra[1], extra[2]);
  }
  const snap = await query.count().get();
  return snap.data().count;
}

export interface OperationalMetricsCounters {
  readonly newAccounts: number;
  readonly publishedEvents: number;
  readonly publishedSpecials: number;
  readonly activeBusinesses: number;
  readonly tripsCreated: number;
  readonly buzzMessagesSent: number;
  readonly reportsFiled: number;
  readonly verificationBacklog: number;
  readonly pushDeliveryFailureRate: number | null;
  readonly functionErrorRate: number | null;
}

export async function getOperationalMetricsCounters(windowDays: number): Promise<OperationalMetricsCounters> {
  const since = new Date(Date.now() - windowDays * 24 * 60 * 60 * 1000);

  const [newAccounts, publishedEvents, publishedSpecials, activeBusinessesSnap, tripsCreated, reportsFiled, verificationBacklog] =
    await Promise.all([
      countSince("users", "createdAt", since),
      countSince("events", "createdAt", since, ["status", "==", "published"]),
      countSince("specials", "createdAt", since, ["status", "==", "published"]),
      firestore.collection("businesses").where("status", "==", "active").count().get(),
      countSince("trips", "createdAt", since),
      countSince("reports", "createdAt", since),
      firestore.collection("businessVerificationRequests").where("status", "==", "pending").count().get(),
    ]);

  // Buzz messages are a subcollection per channel — no collection-group
  // aggregate query is set up (no composite index declared for it in
  // `firestore.indexes.json`, which this chunk doesn't own), so this is
  // deliberately the one counter driven by `collectionGroup()` without a
  // date filter rather than risking an un-indexed query failure; it counts
  // all-time volume, not the rolling window like the others.
  const buzzMessagesSnap = await firestore.collectionGroup("messages").count().get();

  return {
    newAccounts,
    publishedEvents,
    publishedSpecials,
    activeBusinesses: activeBusinessesSnap.data().count,
    tripsCreated,
    buzzMessagesSent: buzzMessagesSnap.data().count,
    reportsFiled,
    verificationBacklog: verificationBacklog.data().count,
    pushDeliveryFailureRate: null,
    functionErrorRate: null,
  };
}
