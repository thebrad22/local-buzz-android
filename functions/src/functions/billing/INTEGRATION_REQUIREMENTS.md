# Billing Backend — Integration Requirements

_What a merge of this chunk needs from files this chunk does not own. See
`BILLING_BACKEND.md` for the design reasoning behind each item below._

## 1. Required Function exports

`functions/src/index.ts` (not owned by this chunk) needs, once the project
upgrades to Blaze (see §8):

```ts
export { revenueCatWebhook } from "./functions/billing/revenueCatWebhook";
export { stripeWebhook } from "./functions/billing/stripeWebhook";
export { createStripeCheckoutSession } from "./functions/billing/createStripeCheckoutSession";
export { createStripeCustomerPortalSession } from "./functions/billing/createStripeCustomerPortalSession";
```

## 2. Required secrets

```text
REVENUECAT_WEBHOOK_SECRET
STRIPE_SECRET_KEY
STRIPE_WEBHOOK_SECRET
STRIPE_ALLOWED_PRICE_MAP
STRIPE_CUSTOMER_PORTAL_RETURN_URL
```

Set via `firebase functions:secrets:set <NAME>` — see `SECRETS.md` and
`STRIPE_SETUP.md`/`BILLING_BACKEND.md` for exact values/format. None are
committed anywhere in this chunk.

## 3. Package dependencies

**None added** — `functions/package.json` is outside this chunk's file
ownership. Stripe calls go through a hand-rolled `fetch`-based REST client
(`services/stripe/stripeRestClient.ts`) instead of the official `stripe`
npm package. Recommended (not required) follow-up once a chunk owns
`package.json`: `npm install stripe`, then swap `stripeRestClient.ts`'s
calls and `services/stripe/webhookSignature.ts`'s hand-rolled verification
for the SDK's equivalents — see `STRIPE_SETUP.md` §5 for the exact swap.

## 4. Firestore-rule changes

**None required.** `entitlements/{uid}` already has exactly the rule this
chunk needs (`firestore.rules`, not owned): `allow read: if isOwner(uid); allow write: if false;`
— confirmed by reading the existing rule and the existing
`functions/test/rules/entitlements.rules.test.ts` (Chunk 3, already covers
owner-read/no-client-write/no-cross-user-read).

Two **new** server-only collections this chunk introduces
(`billingWebhookEvents/{eventId}`, `billingCustomers/{uid}`) have no
existing rule at all, which means Firestore's rules **deny by default**
(matching this project's documented "deny-by-default fallback" convention —
see `DATA_MODEL.md`'s `analyticsDedup`/`engagementRateLimits` precedent).
No client ever needs to read or write either collection, so the default
deny is correct as-is; no rule addition is strictly required, but for
defense-in-depth and self-documentation, whoever next edits
`firestore.rules` could add:

```
match /billingWebhookEvents/{eventId} {
  allow read, write: if false;
}
match /billingCustomers/{uid} {
  allow read, write: if false;
}
```

## 5. Entitlement-schema confirmation

`entitlements/{uid}`'s `schemaVersion` through `lastSyncedAt` fields are
locked to exactly what `app/src/main/java/com/localbuzz/app/data/dto/EntitlementDto.kt`
(Chunk 3, not owned by either Chunk G or this chunk) already reads —
verified by reading that file directly, not assumed. `store`,
`environment`, `latestEventAt` are additive fields the current Android DTO
does not read (Firestore's `toObject()` silently ignores unknown fields);
extending the Android DTO to read them is optional future work, not a
blocker for this chunk's own correctness.

## 6. RevenueCat dashboard setup

See `BILLING_BACKEND.md` §2 and `REVENUECAT_WEB_SETUP.md` §2 — webhook URL
+ Authorization header (→ `REVENUECAT_WEBHOOK_SECRET`), Google Play Store
connection, optional Stripe Billing connection for the web path.

## 7. Stripe dashboard setup

See `STRIPE_SETUP.md` §2 — Products/Prices (→ `STRIPE_ALLOWED_PRICE_MAP`),
webhook endpoint + signing secret (→ `STRIPE_WEBHOOK_SECRET`), Customer
Portal configuration.

## 8. Emulator limitations

- `revenueCatWebhook`/`stripeWebhook` are `onRequest` HTTP functions — this
  chunk tested their *handler logic* (`applyRevenueCatWebhookEvent`,
  `processStripeWebhookEvent`) directly against the Firestore emulator, and
  the *pure* auth/signature/schema logic with plain Jest, but never actually
  exercised the full HTTP layer (`onRequest`'s request/response plumbing,
  `req.rawBody` population) against a real Functions emulator + a real
  HTTP POST — that requires `firebase emulators:start --only functions`
  with these functions actually exported from `index.ts`, which is outside
  this chunk's ownership and this project's current Spark-plan/deploy
  constraints anyway.
- Stripe's REST API calls (`services/stripe/stripeRestClient.ts`) are only
  unit-tested against a mocked `fetch` — never exercised against Stripe's
  real test-mode API in this environment (no network egress assumed
  available here, and no real Stripe test account configured).
- This project runs on the Firebase Spark plan (SECURITY.md §1.1) — **no
  function here, or anywhere else in this repo, can actually be deployed**
  until the project upgrades to Blaze.

## 9. Exact post-merge tests

- Once §1's exports land and the project is on Blaze:
  `firebase emulators:start --only functions,firestore` +
  a real HTTP POST to `revenueCatWebhook`/`stripeWebhook` with a valid
  signature/Authorization header, confirming the full request pipeline
  (`req.rawBody`, secret resolution via `defineSecret(...).value()`) behaves
  as the handler-level tests already prove the logic does.
- A real RevenueCat sandbox purchase (Android, Chunk G) with the webhook
  actually pointed at a deployed instance of this function, confirming
  `entitlements/{uid}` updates end-to-end and Android's paywall reflects it.
- A real Stripe test-mode Checkout session completed end-to-end, confirming
  `billingCustomers/{uid}` gets linked and `createStripeCustomerPortalSession`
  successfully opens a portal session for that user afterward.
- If §4's optional explicit-deny rules are added: a rules test confirming
  no client (including the document's own "owner", if that concept even
  applies) can read or write `billingWebhookEvents`/`billingCustomers`.
