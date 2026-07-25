/**
 * Creates a Stripe-hosted Customer Portal session for the *calling* user's
 * own linked Stripe customer only — never trusts a client-supplied
 * customer ID (`getStripeCustomerId` looks it up server-side from
 * `billingCustomers/{uid}`, populated only by the Stripe webhook).
 *
 * **Not exported from `functions/src/index.ts`** and **not deployed** —
 * same Spark-plan constraint as every function in this repo.
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { defineSecret } from "firebase-functions/params";
import { logger } from "firebase-functions/v2";
import { environment } from "../../config/environment";
import { z } from "zod";
import type { CreateStripeCustomerPortalSessionResponse } from "../../contracts/billing/stripeContracts";
import { createCustomerPortalSession, NoStripeCustomerError } from "../../services/stripe/customerPortalService";
import { UnsafeRedirectUrlError } from "../../services/stripe/redirectUrlValidation";
import { StripeApiError } from "../../services/stripe/stripeRestClient";

export const stripeSecretKeyForPortal = defineSecret("STRIPE_SECRET_KEY");
export const stripeCustomerPortalReturnUrl = defineSecret("STRIPE_CUSTOMER_PORTAL_RETURN_URL");

export class CreatePortalSessionValidationError extends Error {}
export class StripePortalNotConfiguredError extends Error {}

const CreatePortalSessionRequestSchema = z.object({}).optional();

export async function createStripeCustomerPortalSessionHandler(
  firebaseUid: string,
  rawInput: unknown,
  secretKey: string,
  configuredReturnUrl: string,
): Promise<CreateStripeCustomerPortalSessionResponse> {
  if (!secretKey || !configuredReturnUrl) {
    throw new StripePortalNotConfiguredError("Stripe Customer Portal is not configured for this environment.");
  }
  const parsed = CreatePortalSessionRequestSchema.safeParse(rawInput);
  if (!parsed.success) {
    throw new CreatePortalSessionValidationError("Unexpected request payload.");
  }
  const portalUrl = await createCustomerPortalSession({
    secretKey,
    firebaseUid,
    // The return URL is a server-configured secret, never taken from the
    // client — nothing for a caller to manipulate here.
    returnUrl: configuredReturnUrl,
  });
  return { portalUrl };
}

export const createStripeCustomerPortalSession = onCall(
  {
    enforceAppCheck: environment.enforceAppCheck,
    secrets: [stripeSecretKeyForPortal, stripeCustomerPortalReturnUrl],
  },
  async (request: CallableRequest<unknown>): Promise<CreateStripeCustomerPortalSessionResponse> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }
    try {
      const result = await createStripeCustomerPortalSessionHandler(
        request.auth.uid,
        request.data,
        stripeSecretKeyForPortal.value(),
        stripeCustomerPortalReturnUrl.value(),
      );
      logger.info("createStripeCustomerPortalSession invoked", { uid: request.auth.uid });
      return result;
    } catch (error) {
      if (error instanceof StripePortalNotConfiguredError) {
        throw new HttpsError("failed-precondition", error.message);
      }
      if (error instanceof CreatePortalSessionValidationError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      if (error instanceof NoStripeCustomerError) {
        throw new HttpsError("not-found", error.message);
      }
      if (error instanceof UnsafeRedirectUrlError) {
        throw new HttpsError("internal", "Portal return URL misconfigured.");
      }
      if (error instanceof StripeApiError) {
        logger.error("createStripeCustomerPortalSession: Stripe API error", { message: error.message, status: error.status });
        throw new HttpsError("internal", "Couldn't open the billing portal.");
      }
      logger.error("createStripeCustomerPortalSession failed", {
        message: error instanceof Error ? error.message : "unknown error",
      });
      throw new HttpsError("internal", "Couldn't open the billing portal.");
    }
  },
);
