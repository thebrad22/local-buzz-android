import { z } from "zod";

/** Real-world, non-Android-digital-purchase use cases only (chunk spec —
 * this function must never become the standard in-app Android Pro
 * purchase flow, which stays RevenueCat + Google Play Billing). */
export const STRIPE_CHECKOUT_PURPOSES = ["revenuecat_web_support", "policy_permitted_web_purchase", "service_invoice"] as const;
export type StripeCheckoutPurpose = (typeof STRIPE_CHECKOUT_PURPOSES)[number];

/** Same allowlisted URL hosts for both success/cancel — never an
 * arbitrary client-supplied redirect target (open-redirect risk). Kept as
 * a code constant (not a secret) since it's not sensitive, just a safety
 * allowlist; update it here if a real hosted checkout domain is added. */
export const ALLOWED_REDIRECT_HOSTS = ["localbuzz.app", "localhost"] as const;

export const CreateStripeCheckoutSessionRequestSchema = z.object({
  allowedPriceKey: z.string().min(1).max(200),
  successUrl: z.string().url(),
  cancelUrl: z.string().url(),
  purpose: z.enum(STRIPE_CHECKOUT_PURPOSES),
});
export type CreateStripeCheckoutSessionRequest = z.infer<typeof CreateStripeCheckoutSessionRequestSchema>;

export interface CreateStripeCheckoutSessionResponse {
  readonly checkoutUrl: string;
  readonly sessionId: string;
}

export interface CreateStripeCustomerPortalSessionResponse {
  readonly portalUrl: string;
}

export const StripeCheckoutSessionResponseSchema = z.object({
  id: z.string(),
  url: z.string().nullable(),
});

export const StripeCustomerPortalSessionResponseSchema = z.object({
  url: z.string(),
});

/** Raw inbound webhook envelope shape — validated at the HTTP boundary
 * (`functions/billing/stripeWebhook.ts`) before any typed access, since
 * `JSON.parse` alone only proves the body is valid JSON, not that it has
 * this shape. */
export const StripeWebhookEventEnvelopeSchema = z.object({
  id: z.string(),
  type: z.string(),
  data: z.object({ object: z.record(z.string(), z.unknown()) }),
});
export type StripeWebhookEventEnvelope = z.infer<typeof StripeWebhookEventEnvelopeSchema>;
