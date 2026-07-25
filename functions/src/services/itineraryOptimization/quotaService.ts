/**
 * Trusted backend entitlement-based quota — `aiUsage/{uid}/days/{yyyyMMdd}`
 * (`DATA_MODEL.md`, `AiUsageDayDoc.optimizationCount`) is server-write-only,
 * owner-read; a client can never grant itself extra quota. Check-and-consume
 * happens in one transaction, matching `moderateBuzzMessage.ts`'s
 * `checkAndConsumeRateLimit` pattern, so this also satisfies backend flow
 * step 16 ("record safe usage metadata") — no separate write.
 */
import type { Firestore } from "firebase-admin/firestore";
import { FieldValue } from "firebase-admin/firestore";
import type { QuotaCheckResult, TripOptimizationQuotaService } from "../../contracts/itineraryOptimization/itineraryOptimizationContracts";
import { FREE_DAILY_OPTIMIZATION_QUOTA, PRO_DAILY_OPTIMIZATION_QUOTA } from "../../contracts/itineraryOptimization/itineraryOptimizationContracts";

function dayStamp(now: Date): string {
  return now.toISOString().slice(0, 10).replace(/-/g, "");
}

export function dailyOptimizationLimitFor(isProActive: boolean): number {
  return isProActive ? PRO_DAILY_OPTIMIZATION_QUOTA : FREE_DAILY_OPTIMIZATION_QUOTA;
}

export class FirestoreTripOptimizationQuotaService implements TripOptimizationQuotaService {
  constructor(
    private readonly firestore: Firestore,
    private readonly now: () => Date = () => new Date(),
  ) {}

  async checkAndConsume(uid: string, dailyLimit: number): Promise<QuotaCheckResult> {
    const ref = this.firestore.collection("aiUsage").doc(uid).collection("days").doc(dayStamp(this.now()));
    return this.firestore.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      const data = snap.data();
      const used = (data?.optimizationCount as number | undefined) ?? 0;
      if (used >= dailyLimit) {
        return { allowed: false, used, limit: dailyLimit };
      }
      tx.set(
        ref,
        {
          optimizationCount: used + 1,
          searchCount: (data?.searchCount as number | undefined) ?? 0,
          businessCopyCount: (data?.businessCopyCount as number | undefined) ?? 0,
          tokenEstimate: (data?.tokenEstimate as number | undefined) ?? 0,
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true },
      );
      return { allowed: true, used: used + 1, limit: dailyLimit };
    });
  }
}
