/**
 * The one place any other backend module asks "is this user Pro?" — never
 * read `entitlements/{uid}` directly from a Gemini/quota-adjacent function.
 * Fails closed: any read error is treated as Free, never Pro (chunk spec:
 * "fail closed for protected backend features").
 */
import { firestore } from "../../config/firebaseAdmin";
import { logger } from "firebase-functions/v2";
import type { PurchaseSource } from "../../contracts/billing/entitlementMirrorContracts";

export const PRO_ENTITLEMENT_ID = "pro";

export interface ProStatus {
  readonly isPro: boolean;
  readonly expiresAt: Date | null;
  readonly willRenew: boolean;
  readonly purchaseSource: PurchaseSource | null;
  readonly hasBillingIssue: boolean;
}

export const FREE_STATUS: ProStatus = {
  isPro: false,
  expiresAt: null,
  willRenew: false,
  purchaseSource: null,
  hasBillingIssue: false,
};

export type AiQuotaTier = "free" | "pro";

export interface EntitlementService {
  getProStatus(uid: string): Promise<ProStatus>;
  getAiQuotaTier(uid: string): Promise<AiQuotaTier>;
}

class FirestoreEntitlementService implements EntitlementService {
  async getProStatus(uid: string): Promise<ProStatus> {
    try {
      const snap = await firestore.collection("entitlements").doc(uid).get();
      if (!snap.exists) return FREE_STATUS;

      const data = snap.data() ?? {};
      const activeEntitlements = (data.activeEntitlements as string[] | undefined) ?? [];
      const isPro = activeEntitlements.includes(PRO_ENTITLEMENT_ID);
      if (!isPro) return FREE_STATUS;

      const expirationDates = (data.expirationDates as Record<string, FirebaseFirestore.Timestamp> | undefined) ?? {};
      return {
        isPro: true,
        expiresAt: expirationDates[PRO_ENTITLEMENT_ID]?.toDate() ?? null,
        willRenew: (data.willRenew as boolean | undefined) ?? false,
        purchaseSource: (data.purchaseSource as PurchaseSource | undefined) ?? null,
        hasBillingIssue: data.billingIssueDetectedAt != null,
      };
    } catch (error) {
      logger.error("EntitlementService.getProStatus failed — failing closed to Free", {
        uid,
        message: error instanceof Error ? error.message : "unknown error",
      });
      return FREE_STATUS;
    }
  }

  async getAiQuotaTier(uid: string): Promise<AiQuotaTier> {
    const status = await this.getProStatus(uid);
    // Billing-issue access follows the actual RevenueCat entitlement
    // (still active through its grace period) — same rule as the Android
    // gate's isProUnlocked (Chunk G): billing issue does not downgrade tier.
    return status.isPro ? "pro" : "free";
  }
}

export const entitlementService: EntitlementService = new FirestoreEntitlementService();
