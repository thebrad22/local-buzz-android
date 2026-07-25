# Billing Backend (RevenueCat + Stripe)

_Chunk H — Agent H. Covers `functions/src/functions/billing/`,
`functions/src/services/revenuecat/`, `functions/src/services/stripe/`,
`functions/src/contracts/billing/`, `functions/test/billing/`._

## 1. Architecture

```text
Android app (Chunk G)
  → RevenueCat Android SDK / Google Play Billing
  → RevenueCat customer entitlement
  → RevenueCat webhook  ──────────────┐
                                        ▼
RevenueCat Web / Stripe Billing   entitlements/{firebaseUid}   ← single source of truth
  → RevenueCat customer entitlement    ▲                          for Pro, mirrored from
  → RevenueCat webhook  ──────────────┘                          RevenueCat only
                                        │
Stripe Checkout (policy-permitted,     │
non-Android-digital use only)          │
  → stripeWebhook (links Stripe        │
    customer ↔ Firebase uid only —     │
    does NOT write entitlements)       │
                                        ▼
                          Backend EntitlementService
                          (Gemini quota gates, etc. — fail closed)
```

RevenueCat is the subscription-entitlement authority everywhere, including
when the underlying payment method is Stripe (RevenueCat Web / Stripe
Billing connected through RevenueCat). This chunk's own Stripe webhook
never writes `entitlements/*` — see §5.

## 2. RevenueCat setup (dashboard, one-time)

1. Create the `pro` entitlement.
2. Add products `localbuzz_pro_monthly` / `localbuzz_pro_yearly`, offering `default` (Chunk G already assumes these exact identifiers).
3. Connect the Google Play Store app (service account, package `com.localbuzz.app`).
4. Project Settings → Integrations → Webhooks: add this Function's URL once deployed, and set an Authorization header value — copy that exact value into `REVENUECAT_WEBHOOK_SECRET` (see §8).
5. (Optional, for RevenueCat Web / Stripe Billing) enable RevenueCat Web / Stripe Billing under the same project, same `pro` entitlement, same product identifiers where possible.

## 3. Google Play connection

Standard RevenueCat ↔ Play Console service-account linking (RevenueCat's own docs) — no LocalBuzz-specific step beyond using the exact package name/product IDs Chunk G's Android integration expects.

## 4. Stripe Billing connection (RevenueCat Web path)

Follow RevenueCat's "Stripe via RevenueCat Web" setup so Stripe-originated
subscriptions still flow through the *same* RevenueCat webhook this chunk
implements — no separate entitlement-writing path needed for that case.

## 5. Why the Stripe webhook here doesn't grant `pro`

`functions/src/services/stripe/stripeWebhookHandler.ts` only:
- links a Firebase uid to a Stripe Customer ID (`checkout.session.completed`, via `client_reference_id`), for the Customer Portal (§10) to look up later;
- logs subscription lifecycle events for observability.

It never writes `entitlements/{uid}`. Two reasons: (1) when Stripe is
connected through RevenueyCat Web, RevenueCat's own webhook already mirrors
the resulting entitlement — writing it twice risks the two sources
disagreeing; (2) for the narrow "real-world service invoice" Checkout use
case (§9), a completed payment isn't necessarily a Pro subscription at all.
If a future need arises for Stripe-without-RevenueCat entitlement writes,
that's a deliberate, separate design decision — not an oversight here.

## 6. RevenueCat webhook (`revenueCatWebhook.ts`)

- `onRequest` (raw HTTP — RevenueCat POSTs a plain JSON body with a
  shared-secret `Authorization` header, not a Firebase callable).
- Auth: constant-time compare against `REVENUECAT_WEBHOOK_SECRET`
  (`services/revenuecat/webhookAuth.ts`) — missing/mismatched header → 401,
  logged, no payload processing.
- Payload validated with Zod (`contracts/billing/revenueCatWebhookContracts.ts`)
  — loosely, with `.passthrough()`, so a future RevenueCat API field
  addition never breaks this webhook.
- Idempotent via `billingWebhookEvents/{event.id}` (mirrors
  `recordEngagement`'s `analyticsDedup` pattern, Chunk 6) — re-delivery of
  the same event id is a no-op.
- Ordering-aware: an event older (by `event_timestamp_ms`) than the
  entitlement doc's current `latestEventAt` is recorded (for its own
  idempotency) but never regresses state.
- Event types handled: `INITIAL_PURCHASE`, `RENEWAL`, `CANCELLATION`,
  `UNCANCELLATION`, `NON_RENEWING_PURCHASE`, `SUBSCRIPTION_PAUSED`,
  `EXPIRATION`, `BILLING_ISSUE`, `PRODUCT_CHANGE`, `TRANSFER`,
  `SUBSCRIPTION_EXTENDED`, `TEMPORARY_ENTITLEMENT_GRANT`,
  `INVOICE_ISSUANCE` — see `services/revenuecat/revenueCatEventClassification.ts`'s
  per-type mapping and its own doc comment for known simplifications
  (`SUBSCRIPTION_PAUSED` in particular — never verified against a live
  sandbox pause in this environment).
- Never creates an `entitlements/$RCAnonymousID:...` document — an event
  for RevenueCat's own anonymous-customer ID prefix is logged and ignored
  (shouldn't happen given Chunk G always configures RevenueCat with the
  Firebase UID before any purchase, but defended against regardless).
- `TRANSFER` updates both the source and destination uid's documents in one
  transaction.

## 7. Entitlement mirror schema (`entitlements/{firebaseUid}`)

Field names/types for `schemaVersion` through `lastSyncedAt` are locked to
exactly what `app/data/dto/EntitlementDto.kt` (Chunk 3, not owned by this
chunk) already reads — see `contracts/billing/entitlementMirrorContracts.ts`'s
doc comment. `store`, `environment`, `latestEventAt` are additive fields
Firestore's `toObject()` simply ignores until a future Android chunk adds
them.

## 8. Stripe webhook (`stripeWebhook.ts`)

- `onRequest`. Signature verified against `STRIPE_WEBHOOK_SECRET` using
  Stripe's publicly documented `Stripe-Signature` HMAC-SHA256 scheme,
  reimplemented by hand in `services/stripe/webhookSignature.ts` — this
  chunk does **not** add the `stripe` npm package (`functions/package.json`
  is outside its file ownership), so it can't use
  `stripe.webhooks.constructEvent`. Uses `req.rawBody` (populated by the
  Functions Framework before body parsing), never a re-serialized
  `JSON.stringify(req.body)`, since that could produce different bytes than
  what Stripe actually signed.
- Idempotent via the same `billingWebhookEvents/{event.id}` collection
  (`source: "stripe"`).
- Supported-event allowlist (`STRIPE_SUPPORTED_EVENT_TYPES`) — anything else
  is logged and ignored, never processed.

## 9. Stripe Checkout (`createStripeCheckoutSession.ts`)

Disabled by default (fails closed with `failed-precondition` unless
`STRIPE_SECRET_KEY`/`STRIPE_ALLOWED_PRICE_MAP` are configured). Permitted
uses only (`purpose` field, validated): `revenuecat_web_support`,
`policy_permitted_web_purchase`, `service_invoice` — never the standard
in-app Android Pro flow (that's RevenueCat + Google Play Billing, Chunk G).

Never trusts a client-supplied Stripe price ID — `allowedPriceKey` is
resolved server-side against `STRIPE_ALLOWED_PRICE_MAP` (a Secret Manager
JSON map). Redirect URLs are validated against an explicit host allowlist
(`services/stripe/redirectUrlValidation.ts`) to close an open-redirect
vector.

## 10. Stripe Customer Portal (`createStripeCustomerPortalSession.ts`)

Only for a user with a Stripe customer already linked via
`billingCustomers/{uid}` (populated by the Stripe webhook's
`checkout.session.completed` handling) — never accepts a client-supplied
customer ID. 404s (`not-found`) for a Play-only subscriber, who should be
routed to Play Store subscription management on the Android side instead
(Chunk G's `SubscriberDetailUi.manageSubscriptionUrl`).

## 11. No `stripe` npm package — REST calls via `fetch`

`functions/package.json` is outside this chunk's file ownership, so every
Stripe call goes through `services/stripe/stripeRestClient.ts`'s thin
`fetch`-based REST wrapper (Node 22's built-in global `fetch`) rather than
the official SDK. This is a real, functioning approach — Stripe's REST API
is stable and directly callable — but the official SDK is still the
long-term recommendation (typed responses, built-in retries,
`stripe.webhooks.constructEvent`). See `STRIPE_SETUP.md`'s migration note.

## 12. Purchase-source classification

`purchaseSource` on `entitlements/{uid}` is one of `google_play` /
`stripe_web` / `revenuecat_web` / `unknown`, derived from RevenueCat's own
`store` field on each webhook event (`revenueCatEventClassification.ts`'s
`mapStoreToPurchaseSource`). Android's `SubscriberDetailUi` (Chunk G) uses
the *RevenueCat SDK's* own store value directly rather than this mirrored
field for its own UI routing — this field exists for backend/analytics use
and for a future admin tool, not as Android's primary signal.

## 13. Test mode

Both RevenueCat and Stripe support fully separate sandbox/test-mode
credentials — use test-mode secret keys/webhook secrets for all
development, matching this project's existing "emulator, never production
credentials, for local dev" convention (SECRETS.md).

## 14. Production migration

This project runs on the Firebase Spark plan (SECURITY.md §1.1) — **no
function in this repository, including this chunk's, can be deployed**
until the project upgrades to Blaze. See
`functions/src/functions/billing/INTEGRATION_REQUIREMENTS.md` for the exact
`index.ts` export lines and secrets to set at that point.

## 15. Policy-safe Android flow

Reconfirmed: the Android app's *only* Pro purchase path is RevenueCat +
Google Play Billing (Chunk G). Nothing in this chunk builds or enables a
direct Stripe purchase UI inside the Android app.

## 16. Secret setup

```bash
firebase functions:secrets:set REVENUECAT_WEBHOOK_SECRET
firebase functions:secrets:set STRIPE_SECRET_KEY
firebase functions:secrets:set STRIPE_WEBHOOK_SECRET
firebase functions:secrets:set STRIPE_ALLOWED_PRICE_MAP   # JSON: {"localbuzz_pro_monthly_web":"price_..."}
firebase functions:secrets:set STRIPE_CUSTOMER_PORTAL_RETURN_URL
```

Never commit real values — see SECRETS.md, which this chunk does not
modify but fully complies with (no secret ever appears in
`config/environment.ts`, `BuildConfig`, or a committed `.env*` file).

## 17. Troubleshooting

- **401 from `revenueCatWebhook`**: the `Authorization` header RevenueCat
  sends doesn't match `REVENUECAT_WEBHOOK_SECRET` exactly — re-copy the
  value from the RevenueCat dashboard's webhook config, not a paraphrase.
- **401 from `stripeWebhook`**: usually a signing-secret mismatch between
  the endpoint's configured secret in the Stripe dashboard and
  `STRIPE_WEBHOOK_SECRET`, or a proxy/CDN in front of the function
  re-encoding the request body (breaks the raw-byte signature — the
  function must receive Stripe's exact bytes unmodified).
- **`createStripeCheckoutSession` returns `failed-precondition`**: expected
  until `STRIPE_SECRET_KEY`/`STRIPE_ALLOWED_PRICE_MAP` secrets are set —
  this function fails closed by design, never silently degrades.
- **Entitlement never reflects a Stripe/RevenueCat-Web purchase**: confirm
  RevenueCat Web/Stripe Billing is actually connected through the *same*
  RevenueCat project as the Android app, and that `revenueCatWebhook` (not
  `stripeWebhook`) is the one receiving the resulting events — this
  chunk's `stripeWebhook` intentionally does not grant entitlements (§5).
