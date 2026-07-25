/**
 * Creates a Stripe-hosted Checkout Session. Kept intentionally narrow —
 * this is not the standard Android Pro purchase flow (that's RevenueCat +
 * Google Play Billing, Chunk G); this exists for RevenueCat Web support,
 * policy-permitted web purchases, and real-world service invoices only
 * (`purpose`, validated by the caller against `STRIPE_CHECKOUT_PURPOSES`).
 */
import { assertSafeRedirectUrl } from "./redirectUrlValidation";
import { resolveAllowedPriceId } from "./priceAllowlist";
import { stripePost } from "./stripeRestClient";
import { StripeCheckoutSessionResponseSchema } from "../../contracts/billing/stripeContracts";

export interface CreateCheckoutSessionParams {
  secretKey: string;
  priceAllowlist: Record<string, string>;
  allowedPriceKey: string;
  successUrl: string;
  cancelUrl: string;
  firebaseUid: string;
  idempotencyKey: string;
}

export interface CheckoutSessionResult {
  sessionId: string;
  checkoutUrl: string;
}

export async function createCheckoutSession(params: CreateCheckoutSessionParams): Promise<CheckoutSessionResult> {
  assertSafeRedirectUrl(params.successUrl);
  assertSafeRedirectUrl(params.cancelUrl);
  const priceId = resolveAllowedPriceId(params.priceAllowlist, params.allowedPriceKey);

  const raw = await stripePost(
    params.secretKey,
    "/checkout/sessions",
    {
      mode: "subscription",
      success_url: params.successUrl,
      cancel_url: params.cancelUrl,
      // Safe, server-controlled association back to the Firebase user —
      // never a client-supplied customer/account identifier.
      client_reference_id: params.firebaseUid,
      line_items: [{ price: priceId, quantity: 1 }],
    },
    params.idempotencyKey,
  );

  const parsed = StripeCheckoutSessionResponseSchema.parse(raw);
  if (!parsed.url) {
    throw new Error("Stripe did not return a Checkout Session URL");
  }
  return { sessionId: parsed.id, checkoutUrl: parsed.url };
}
