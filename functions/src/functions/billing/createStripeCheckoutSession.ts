/**
 * Creates a Stripe-hosted Checkout Session for policy-permitted,
 * non-standard-Android-digital-purchase flows only (RevenueCat Web support,
 * real-world service invoices, other explicitly-permitted web purchases —
 * see `CreateStripeCheckoutSessionRequestSchema`'s `purpose` enum). This
 * must never become the in-app Android Pro purchase flow.
 *
 * Disabled by default: if `STRIPE_SECRET_KEY`/`STRIPE_ALLOWED_PRICE_MAP`
 * aren't configured, every call fails closed with `failed-precondition`
 * rather than silently no-op'ing or falling back to an unsafe default.
 *
 * **Not exported from `functions/src/index.ts`** and **not deployed** —
 * same Spark-plan constraint as every function in this repo.
 */
import { onCall, HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { defineSecret } from "firebase-functions/params";
import { logger } from "firebase-functions/v2";
import { environment } from "../../config/environment";
import { CreateStripeCheckoutSessionRequestSchema, type CreateStripeCheckoutSessionResponse } from "../../contracts/billing/stripeContracts";
import { createCheckoutSession } from "../../services/stripe/checkoutSessionService";
import { parsePriceAllowlist, InvalidPriceKeyError } from "../../services/stripe/priceAllowlist";
import { UnsafeRedirectUrlError } from "../../services/stripe/redirectUrlValidation";
import { StripeApiError } from "../../services/stripe/stripeRestClient";

export const stripeSecretKey = defineSecret("STRIPE_SECRET_KEY");
export const stripeAllowedPriceMap = defineSecret("STRIPE_ALLOWED_PRICE_MAP");

export class CreateStripeCheckoutSessionValidationError extends Error {}
export class StripeNotConfiguredError extends Error {}

/** Exported separately from the callable wrapper so it's directly
 * unit-testable with an injected `fetch` (see `test/billing/`), matching
 * this codebase's `*Handler` convention. */
export async function createStripeCheckoutSessionHandler(
  firebaseUid: string,
  rawInput: unknown,
  secretKey: string,
  allowedPriceMapJson: string,
  idempotencyKey: string,
): Promise<CreateStripeCheckoutSessionResponse> {
  if (!secretKey || !allowedPriceMapJson) {
    throw new StripeNotConfiguredError("Stripe Checkout is not configured for this environment.");
  }
  const parsed = CreateStripeCheckoutSessionRequestSchema.safeParse(rawInput);
  if (!parsed.success) {
    throw new CreateStripeCheckoutSessionValidationError(parsed.error.issues.map((issue) => issue.message).join("; "));
  }
  const allowlist = parsePriceAllowlist(allowedPriceMapJson);
  const result = await createCheckoutSession({
    secretKey,
    priceAllowlist: allowlist,
    allowedPriceKey: parsed.data.allowedPriceKey,
    successUrl: parsed.data.successUrl,
    cancelUrl: parsed.data.cancelUrl,
    firebaseUid,
    idempotencyKey,
  });
  return { checkoutUrl: result.checkoutUrl, sessionId: result.sessionId };
}

export const createStripeCheckoutSession = onCall(
  {
    enforceAppCheck: environment.enforceAppCheck,
    secrets: [stripeSecretKey, stripeAllowedPriceMap],
  },
  async (request: CallableRequest<unknown>): Promise<CreateStripeCheckoutSessionResponse> => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }
    try {
      // A fresh idempotency key per call — Firebase callable requests carry
      // no client-generated idempotency token to key off of, so this only
      // protects a single call's own network retries (Stripe's REST client
      // doesn't currently retry, but a future SDK swap might), not an
      // accidental double-tap creating two sessions. That's a minor UX gap
      // (two open Checkout tabs), not a correctness/security one — the
      // Stripe webhook's own idempotency (`billingWebhookEvents`) still
      // prevents double-processing whichever session actually completes.
      const idempotencyKey = `checkout_${request.auth.uid}_${Date.now()}`;
      const result = await createStripeCheckoutSessionHandler(
        request.auth.uid,
        request.data,
        stripeSecretKey.value(),
        stripeAllowedPriceMap.value(),
        idempotencyKey,
      );
      logger.info("createStripeCheckoutSession invoked", { sessionId: result.sessionId });
      return result;
    } catch (error) {
      if (error instanceof StripeNotConfiguredError) {
        throw new HttpsError("failed-precondition", error.message);
      }
      if (error instanceof CreateStripeCheckoutSessionValidationError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      if (error instanceof InvalidPriceKeyError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      if (error instanceof UnsafeRedirectUrlError) {
        throw new HttpsError("invalid-argument", error.message);
      }
      if (error instanceof StripeApiError) {
        logger.error("createStripeCheckoutSession: Stripe API error", { message: error.message, status: error.status });
        throw new HttpsError("internal", "Couldn't start checkout.");
      }
      logger.error("createStripeCheckoutSession failed", {
        message: error instanceof Error ? error.message : "unknown error",
      });
      throw new HttpsError("internal", "Couldn't start checkout.");
    }
  },
);
