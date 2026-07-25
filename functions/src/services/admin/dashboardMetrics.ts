/**
 * Aggregated, privacy-safe counters for the admin dashboard
 * (`ADMIN_OPERATIONS.md`'s "Admin dashboard" section) — every count is a
 * collection-level number, never a per-user breakdown. Uses Firestore's
 * server-side `.count()` aggregation (`AggregateQuery`) rather than
 * fetching and counting documents client-side, so this stays cheap even as
 * the underlying collections grow.
 */
import { firestore } from "../../config/firebaseAdmin";

async function countWhere(collection: string, field: string, op: FirebaseFirestore.WhereFilterOp, value: unknown): Promise<number> {
  const snap = await firestore.collection(collection).where(field, op, value).count().get();
  return snap.data().count;
}

export interface AdminDashboardCounters {
  readonly pendingVerificationCount: number;
  readonly openReportCount: number;
  readonly moderationQueueCount: number;
  readonly suspendedUserCount: number;
  readonly recentlyRemovedContentCount: number;
  readonly maintenanceEnabled: boolean;
}

const RECENTLY_REMOVED_LOOKBACK_MS = 7 * 24 * 60 * 60 * 1000;

export async function getAdminDashboardCounters(): Promise<AdminDashboardCounters> {
  const recentlyRemovedSince = new Date(Date.now() - RECENTLY_REMOVED_LOOKBACK_MS);

  const [
    pendingVerificationCount,
    openReportCount,
    moderationQueueCount,
    suspendedUserCount,
    recentlyRemovedEvents,
    recentlyRemovedSpecials,
    maintenanceConfigSnap,
  ] = await Promise.all([
    countWhere("businessVerificationRequests", "status", "==", "pending"),
    countWhere("reports", "status", "in", ["pending", "in_review"]),
    countWhere("moderationQueue", "status", "==", "pending"),
    countWhere("users", "accountStatus", "==", "suspended"),
    firestore
      .collection("events")
      .where("status", "==", "removed")
      .where("updatedAt", ">=", recentlyRemovedSince)
      .count()
      .get(),
    firestore
      .collection("specials")
      .where("status", "==", "removed")
      .where("updatedAt", ">=", recentlyRemovedSince)
      .count()
      .get(),
    firestore.collection("appConfig").doc("default").get(),
  ]);

  const maintenanceEnabled = (maintenanceConfigSnap.data()?.values as Record<string, unknown> | undefined)?.maintenanceEnabled === true;

  return {
    pendingVerificationCount,
    openReportCount,
    moderationQueueCount,
    suspendedUserCount,
    recentlyRemovedContentCount: recentlyRemovedEvents.data().count + recentlyRemovedSpecials.data().count,
    maintenanceEnabled,
  };
}
