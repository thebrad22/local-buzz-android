/**
 * Admin-only callable: approve/reject a business verification request.
 * **Not exported from `functions/src/index.ts`** (this chunk's explicit
 * ownership boundary — see `feature/business/INTEGRATION_REQUIREMENTS.md`
 * for the exact export line an admin-tooling chunk should add) and **not
 * deployed in this environment** — this project runs on the Firebase Spark
 * plan, which cannot host any Cloud Function at all (same constraint as
 * `recordEngagement.ts`/`moderateBuzzMessage.ts`). Built and tested against
 * the Firestore emulator so it is ready to deploy and export the moment
 * both an admin-review UI and a Blaze upgrade exist.
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions/v2";
import { environment } from "../../config/environment";
import { ReviewVerificationRequestSchema, type ReviewVerificationRequestResponse } from "../../contracts/business/schemas";
import {
  reviewVerificationRequestHandler,
  VerificationRequestNotFoundError,
  VerificationRequestAlreadyResolvedError,
} from "../../services/business/verificationReview";

export class ReviewVerificationRequestValidationError extends Error {}

/** Exported separately from the callable wrapper so it's directly unit-testable against the Firestore emulator. */
export async function reviewVerificationRequestCallableHandler(
  reviewerUid: string,
  rawInput: unknown,
): Promise<ReviewVerificationRequestResponse> {
  const parsed = ReviewVerificationRequestSchema.safeParse(rawInput);
  if (!parsed.success) {
    throw new ReviewVerificationRequestValidationError(parsed.error.issues.map((issue) => issue.message).join("; "));
  }
  return reviewVerificationRequestHandler(reviewerUid, parsed.data);
}

export const reviewVerificationRequest = onCall(
  { enforceAppCheck: environment.enforceAppCheck },
  async (request: CallableRequest<unknown>): Promise<ReviewVerificationRequestResponse> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }
    const isAdmin = request.auth.token?.admin === true;
    if (!isAdmin) {
      throw new HttpsError("permission-denied", "Only an admin can review verification requests.");
    }

    try {
      const result = await reviewVerificationRequestCallableHandler(request.auth.uid, request.data);
      logger.info("reviewVerificationRequest invoked", { requestId: result.requestId, decision: result.decision });
      return result;
    } catch (error) {
      if (error instanceof ReviewVerificationRequestValidationError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      if (error instanceof VerificationRequestNotFoundError) {
        throw new HttpsError("not-found", "That verification request no longer exists.");
      }
      if (error instanceof VerificationRequestAlreadyResolvedError) {
        throw new HttpsError("failed-precondition", error.message);
      }
      logger.error("reviewVerificationRequest failed", {
        message: error instanceof Error ? error.message : "unknown error",
      });
      throw new HttpsError("internal", "Couldn't review that verification request.");
    }
  },
);
