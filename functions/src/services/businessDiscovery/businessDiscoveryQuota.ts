/**
 * `aiUsage/{uid}/days/{yyyyMMdd}` — the business-discovery counterpart to
 * `eventDiscovery/eventDiscoveryQuota.ts`. Reuses the same per-user daily
 * document as event discovery, but tracks its own `businessDiscoverySearchCount`
 * field so the two features' quotas never interfere with each other. Trusted,
 * server-only: the client can only ever read this collection (`firestore.rules`),
 * never reset or inflate it.
 *
 * Limits live in exactly one place (this file), not scattered across the
 * codebase, matching event discovery's own precedent.
 */
import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { firestore } from "../../config/firebaseAdmin";
import type { BusinessDiscoveryQuotaService, BusinessDiscoveryQuotaState } from "../../contracts/businessDiscovery/businessDiscoveryContracts";

export const FREE_DAILY_SEARCH_LIMIT = 5;
export const PRO_DAILY_SEARCH_LIMIT = 25;

/** Any non-empty RevenueCat-mirrored entitlement counts as Pro for quota purposes -- `entitlements/{uid}.activeEntitlements`, same resolution event discovery's own `resolveIsProForQuota` uses. */
export async function resolveIsProForQuota(uid: string): Promise<boolean> {
  const snap = await firestore.collection("entitlements").doc(uid).get();
  const active = (snap.data()?.activeEntitlements as string[] | undefined) ?? [];
  return active.length > 0;
}

/** Matches `DATA_MODEL.md`'s literal `aiUsage/{uid}/days/{yyyyMMdd}` path (no separator) -- same no-dash day-key convention as `eventDiscoveryQuota.ts`. */
function pathDayKey(date: Date): string {
  return date.toISOString().slice(0, 10).replace(/-/g, "");
}

/** A UI-facing value (`BusinessDiscoveryQuotaState.resetDate`), deliberately a real ISO date string rather than the path key's compact form. */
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

  async peek(uid: string): Promise<BusinessDiscoveryQuotaState> {
    const now = new Date();
    const snap = await this.dayRef(uid, now).get();
    const used = (snap.data()?.businessDiscoverySearchCount as number | undefined) ?? 0;
    return {
      used,
      limit: this.limit,
      remaining: Math.max(0, this.limit - used),
      resetDate: tomorrowDisplayDateString(now),
    };
  }

  async tryConsume(uid: string): Promise<{ allowed: boolean; state: BusinessDiscoveryQuotaState }> {
    const now = new Date();
    const ref = this.dayRef(uid, now);
    const resetDate = tomorrowDisplayDateString(now);

    const result = await firestore.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      const used = (snap.data()?.businessDiscoverySearchCount as number | undefined) ?? 0;
      if (used >= this.limit) {
        return { allowed: false, used };
      }
      tx.set(
        ref,
        {
          businessDiscoverySearchCount: FieldValue.increment(1),
          searchCount: (snap.data()?.searchCount as number | undefined) ?? 0,
          optimizationCount: (snap.data()?.optimizationCount as number | undefined) ?? 0,
          businessCopyCount: (snap.data()?.businessCopyCount as number | undefined) ?? 0,
          tokenEstimate: (snap.data()?.tokenEstimate as number | undefined) ?? 0,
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
