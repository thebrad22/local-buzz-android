/**
 * `aiUsage/{uid}/days/{yyyyMMdd}` (`DATA_MODEL.md`, `AiUsageDayDoc` in
 * `types/backendCollections.ts`) — reuses the exact same per-day doc
 * `eventDiscoveryQuota.ts` reads/writes, but keys off the separate
 * `businessSearchCount` field rather than `searchCount`, so an event search
 * and a business search never share (or steal from) one another's daily
 * budget. Trusted, server-only: the client can only ever read this
 * collection (`firestore.rules`), never reset or inflate it.
 *
 * Limits live in exactly one place (this file), not scattered across the
 * codebase — same convention as `eventDiscoveryQuota.ts`.
 */
import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { firestore } from "../../config/firebaseAdmin";
import type { BusinessDiscoveryQuotaService, QuotaState } from "../../contracts/businessDiscovery/businessDiscoveryContracts";

export const FREE_DAILY_SEARCH_LIMIT = 5;
export const PRO_DAILY_SEARCH_LIMIT = 25;

/** Any non-empty RevenueCat-mirrored entitlement counts as Pro for quota purposes — same rule as `eventDiscoveryQuota.ts`'s `resolveIsProForQuota`. */
export async function resolveIsProForQuota(uid: string): Promise<boolean> {
  const snap = await firestore.collection("entitlements").doc(uid).get();
  const active = (snap.data()?.activeEntitlements as string[] | undefined) ?? [];
  return active.length > 0;
}

/** Matches `DATA_MODEL.md`'s literal `aiUsage/{uid}/days/{yyyyMMdd}` path (no separator) — the same no-dash day-key convention `eventDiscoveryQuota.ts`/`recordEngagement.ts` use for their own per-day document IDs. */
function pathDayKey(date: Date): string {
  return date.toISOString().slice(0, 10).replace(/-/g, "");
}

/** A UI-facing value (`QuotaState.resetDate`), deliberately a real ISO date string rather than the path key's compact form. */
function displayDateString(date: Date): string {
  return date.toISOString().slice(0, 10);
}

function tomorrowDisplayDateString(date: Date): string {
  const next = new Date(date.getTime());
  next.setUTCDate(next.getUTCDate() + 1);
  return displayDateString(next);
}

export class FirestoreBusinessDiscoveryQuotaService implements BusinessDiscoveryQuotaService {
  constructor(private readonly isPro: boolean) {}

  private get limit(): number {
    return this.isPro ? PRO_DAILY_SEARCH_LIMIT : FREE_DAILY_SEARCH_LIMIT;
  }

  private dayRef(uid: string, now: Date) {
    return firestore.collection("aiUsage").doc(uid).collection("days").doc(pathDayKey(now));
  }

  async peek(uid: string): Promise<QuotaState> {
    const now = new Date();
    const snap = await this.dayRef(uid, now).get();
    const used = (snap.data()?.businessSearchCount as number | undefined) ?? 0;
    return {
      used,
      limit: this.limit,
      remaining: Math.max(0, this.limit - used),
      resetDate: tomorrowDisplayDateString(now),
    };
  }

  async tryConsume(uid: string): Promise<{ allowed: boolean; state: QuotaState }> {
    const now = new Date();
    const ref = this.dayRef(uid, now);
    const resetDate = tomorrowDisplayDateString(now);

    const result = await firestore.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      const data = snap.data();
      const used = (data?.businessSearchCount as number | undefined) ?? 0;
      if (used >= this.limit) {
        return { allowed: false, used };
      }
      tx.set(
        ref,
        {
          searchCount: (data?.searchCount as number | undefined) ?? 0,
          optimizationCount: (data?.optimizationCount as number | undefined) ?? 0,
          businessCopyCount: (data?.businessCopyCount as number | undefined) ?? 0,
          businessSearchCount: FieldValue.increment(1),
          tokenEstimate: (data?.tokenEstimate as number | undefined) ?? 0,
          updatedAt: Timestamp.now(),
        },
        { merge: true },
      );
      return { allowed: true, used: used + 1 };
    });

    return {
      allowed: result.allowed,
      state: {
        used: result.used,
        limit: this.limit,
        remaining: Math.max(0, this.limit - result.used),
        resetDate,
      },
    };
  }
}
