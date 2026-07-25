import { assertSafeRedirectUrl } from "./redirectUrlValidation";
import { getStripeCustomerId } from "./customerLinkStore";
import { stripePost } from "./stripeRestClient";
import { StripeCustomerPortalSessionResponseSchema } from "../../contracts/billing/stripeContracts";

export class NoStripeCustomerError extends Error {}

export interface CreatePortalSessionParams {
  secretKey: string;
  firebaseUid: string;
  returnUrl: string;
}

/** Looks up the *calling* user's own Stripe customer ID server-side —
 * never accepts one from the client. 404s (via [NoStripeCustomerError])
 * for a user with no Stripe-originated purchase, e.g. an Android/Play-only
 * subscriber, who should be routed to Play Store subscription management
 * instead (Android-side routing, not this function's job). */
export async function createCustomerPortalSession(params: CreatePortalSessionParams): Promise<string> {
  assertSafeRedirectUrl(params.returnUrl);

  const stripeCustomerId = await getStripeCustomerId(params.firebaseUid);
  if (!stripeCustomerId) {
    throw new NoStripeCustomerError("No Stripe customer is associated with this account.");
  }

  const raw = await stripePost(params.secretKey, "/billing_portal/sessions", {
    customer: stripeCustomerId,
    return_url: params.returnUrl,
  });

  const parsed = StripeCustomerPortalSessionResponseSchema.parse(raw);
  return parsed.url;
}
