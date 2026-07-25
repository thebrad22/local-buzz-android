/**
 * Stripe webhook event processing — deliberately narrow. This chunk's
 * Stripe webhook does **not** write `entitlements/*`: "when Stripe is
 * connected through RevenueCat, let the RevenueCat webhook control Pro
 * entitlement whenever possible" (chunk spec) — RevenueCat's own webhook
 * (`revenueCatWebhook.ts`) is what mirrors entitlement state, even for a
 * Stripe-Billing-via-RevenueCat-Web subscription. This handler's only job
 * is linking a Firebase user to their Stripe Customer ID
 * (`checkout.session.completed`) so `createStripeCustomerPortalSession` can
 * find it later, plus structured logging for the other allowlisted events.
 */
import { logger } from "firebase-functions/v2";
import { linkStripeCustomer } from "./customerLinkStore";

export const STRIPE_SUPPORTED_EVENT_TYPES = [
  "checkout.session.completed",
  "customer.subscription.updated",
  "customer.subscription.deleted",
  "invoice.paid",
  "invoice.payment_failed",
] as const;
export type StripeSupportedEventType = (typeof STRIPE_SUPPORTED_EVENT_TYPES)[number];

export class UnsupportedStripeEventError extends Error {}

interface StripeEventEnvelope {
  id: string;
  type: string;
  data: { object: Record<string, unknown> };
}

export type StripeWebhookOutcome = { status: "processed" | "ignored_unsupported_event"; type: string };

export async function processStripeWebhookEvent(event: StripeEventEnvelope): Promise<StripeWebhookOutcome> {
  if (!(STRIPE_SUPPORTED_EVENT_TYPES as readonly string[]).includes(event.type)) {
    logger.info("stripeWebhook: ignoring unsupported event type", { eventId: event.id, type: event.type });
    return { status: "ignored_unsupported_event", type: event.type };
  }

  switch (event.type as StripeSupportedEventType) {
    case "checkout.session.completed": {
      const session = event.data.object as { client_reference_id?: string | null; customer?: string | null };
      if (session.client_reference_id && session.customer) {
        await linkStripeCustomer(session.client_reference_id, session.customer);
        logger.info("stripeWebhook: linked Stripe customer to Firebase user", {
          eventId: event.id,
          firebaseUid: session.client_reference_id,
        });
      } else {
        logger.warn("stripeWebhook: checkout.session.completed missing client_reference_id or customer", { eventId: event.id });
      }
      break;
    }
    case "customer.subscription.updated":
    case "customer.subscription.deleted":
    case "invoice.paid":
    case "invoice.payment_failed":
      // Informational only in this environment — no direct entitlement
      // write (see doc comment above). Logged for observability so a real
      // deploy has an audit trail even before any further action is wired.
      logger.info("stripeWebhook: received event", { eventId: event.id, type: event.type });
      break;
  }

  return { status: "processed", type: event.type };
}
