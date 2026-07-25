/**
 * Admin-only approve/reject of a `businessVerificationRequests/{requestId}`
 * document — the "protected status transitions" backend module this
 * chunk's spec calls for. `firestore.rules` already denies the requester
 * any update path at all (`allow update: if isAdmin();`), so this callable
 * is the only way such a request is ever resolved; it also atomically syncs
 * the parent `businesses/{businessId}`'s `verificationStatus`/
 * `verificationMethod` in the same transaction so the two documents never
 * disagree.
 */
import { firestore } from "../../config/firebaseAdmin";
import { FieldValue } from "firebase-admin/firestore";
import type { ReviewVerificationRequestInput, ReviewVerificationRequestResponse } from "../../contracts/business/schemas";

export class VerificationRequestNotFoundError extends Error {}
export class VerificationRequestAlreadyResolvedError extends Error {}

export async function reviewVerificationRequestHandler(
  reviewerUid: string,
  input: ReviewVerificationRequestInput,
): Promise<ReviewVerificationRequestResponse> {
  const requestRef = firestore.collection("businessVerificationRequests").doc(input.requestId);

  const businessId = await firestore.runTransaction(async (tx) => {
    const requestSnap = await tx.get(requestRef);
    if (!requestSnap.exists) {
      throw new VerificationRequestNotFoundError(`Verification request ${input.requestId} does not exist`);
    }
    const requestData = requestSnap.data();
    if (!requestData) {
      throw new VerificationRequestNotFoundError(`Verification request ${input.requestId} does not exist`);
    }
    if (requestData.status !== "pending") {
      throw new VerificationRequestAlreadyResolvedError(`Verification request ${input.requestId} is already ${requestData.status as string}`);
    }
    const businessId = requestData.businessId as string;
    const businessRef = firestore.collection("businesses").doc(businessId);

    tx.update(requestRef, {
      status: input.decision,
      reviewerUid,
      reviewReason: input.reviewReason ?? null,
      reviewedAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.update(businessRef, {
      verificationStatus: input.decision === "approved" ? "verified" : "rejected",
      verificationMethod: requestData.method,
      updatedAt: FieldValue.serverTimestamp(),
    });
    return businessId;
  });

  return { requestId: input.requestId, businessId, decision: input.decision };
}
