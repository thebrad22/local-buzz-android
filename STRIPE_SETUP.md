# Stripe Setup

_Chunk H. Covers the narrow, policy-permitted Stripe integration —
`createStripeCheckoutSession`, `stripeWebhook`, `createStripeCustomerPortalSession`.
See `BILLING_BACKEND.md` for how this relates to RevenueCat (the actual
subscription-entitlement authority)._

## 1. What this is (and is not) for

**Not** the standard Android Pro purchase flow — that's RevenueCat + Google
Play Billing (Chunk G). This Stripe integration exists only for:

- RevenueCat Web / Stripe Billing support (§4 in `BILLING_BACKEND.md`)
- Other policy-permitted web purchases
- Real-world service invoices unrelated to the Android digital subscription

## 2. Dashboard setup

1. Create a Stripe account / use an existing one, **test mode** for development.
2. Create Products/Prices for whatever the permitted use case needs (e.g. a
   web-only monthly/annual price mirroring `localbuzz_pro_monthly`/`_yearly`
   if used for RevenueCat Web support).
3. Note each Price's `price_...` ID — these go into `STRIPE_ALLOWED_PRICE_MAP`
   (§4), never directly into client code.
4. Developers → Webhooks → Add endpoint → point at this function's URL
   once deployed → select only the events this chunk supports
   (`STRIPE_SUPPORTED_EVENT_TYPES` in `stripeWebhookHandler.ts`:
   `checkout.session.completed`, `customer.subscription.updated`,
   `customer.subscription.deleted`, `invoice.paid`, `invoice.payment_failed`).
   Copy the endpoint's **signing secret** into `STRIPE_WEBHOOK_SECRET`.
5. Settings → Billing → Customer portal: configure what a customer can do
   there (cancel, update payment method, etc.) per your policy.

## 3. Test mode

Use Stripe's test-mode secret key (`sk_test_...`) and test-mode webhook
signing secret for all local/emulator development — never a live key
outside a real deployment. Stripe's [test card numbers](https://stripe.com/docs/testing)
work end-to-end against `createStripeCheckoutSession` once deployed to a
real (Blaze) project; this environment cannot deploy at all (§6).

## 4. Required secrets

```bash
firebase functions:secrets:set STRIPE_SECRET_KEY
firebase functions:secrets:set STRIPE_WEBHOOK_SECRET
firebase functions:secrets:set STRIPE_ALLOWED_PRICE_MAP
# value example: {"localbuzz_pro_monthly_web":"price_1AbCdEfGhIjKlMnOp"}
firebase functions:secrets:set STRIPE_CUSTOMER_PORTAL_RETURN_URL
# value example: https://localbuzz.app/account
```

`STRIPE_ALLOWED_PRICE_MAP` is JSON, parsed by
`services/stripe/priceAllowlist.ts` — every value must start with `price_`
or the function refuses to start (`parsePriceAllowlist` throws). Rotate
prices by updating the secret, never by changing code.

## 5. No `stripe` npm package — direct REST calls

This chunk calls Stripe's plain REST API via Node 22's built-in `fetch`
(`services/stripe/stripeRestClient.ts`) instead of the official `stripe`
npm package, because `functions/package.json` is outside this chunk's file
ownership. **Trivial follow-up once a chunk owns `package.json`:**

```bash
npm install stripe
```

then swap `stripeRestClient.ts`'s calls for `new Stripe(secretKey).checkout.sessions.create(...)`
etc., and swap `services/stripe/webhookSignature.ts` for
`stripe.webhooks.constructEvent(rawBody, signatureHeader, secret)`. Behavior
should be equivalent — this chunk's hand-rolled signature verification
follows Stripe's own documented algorithm exactly (see that file's tests).

## 6. Production migration

Same Spark-plan constraint as every function in this repo (SECURITY.md
§1.1) — nothing here can be deployed until the project upgrades to Blaze.
Once it does: set the secrets above, add the webhook endpoint in the Stripe
dashboard pointing at the deployed `stripeWebhook` URL, and export the three
functions from `functions/src/index.ts` (see
`functions/src/functions/billing/INTEGRATION_REQUIREMENTS.md`).

## 7. Troubleshooting

- **`createStripeCheckoutSession` → `failed-precondition`**: `STRIPE_SECRET_KEY`/`STRIPE_ALLOWED_PRICE_MAP` not set. Expected until configured — this function fails closed, never silently degrades to some default price.
- **`invalid-argument: "X" is not an allowed price key`**: the client sent an `allowedPriceKey` that isn't in `STRIPE_ALLOWED_PRICE_MAP` — check the exact key spelling on both sides; this function never accepts a raw `price_...` ID from a client.
- **`stripeWebhook` → 401**: signature mismatch — check the endpoint's Stripe-dashboard signing secret matches `STRIPE_WEBHOOK_SECRET` in this project's Secret Manager, and confirm nothing between Stripe and the function (proxy, CDN) is altering the raw request body.
- **`createStripeCustomerPortalSession` → `not-found`**: the calling user has no `billingCustomers/{uid}` doc yet — they haven't completed a Stripe Checkout, so route them to Play Store subscription management instead (if they're a Play subscriber) or Checkout first.
