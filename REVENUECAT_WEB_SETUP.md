# RevenueCat Web + Stripe Billing Setup

_Chunk H. Covers the web-purchase path this repo prepares for but does not
build a full website around — see `BILLING_BACKEND.md` for the backend
architecture and `STRIPE_SETUP.md` for the Stripe-specific half._

## 1. What this is

```text
RevenueCat Web purchase flow
→ Stripe Billing
→ RevenueCat customer entitlement
→ RevenueCat webhook
→ Firebase entitlement mirror (entitlements/{firebaseUid})
```

Same `pro` entitlement, same `localbuzz_pro_monthly`/`localbuzz_pro_yearly`
product identifiers where possible, same Firebase UID as RevenueCat App
User ID as the Android integration (Chunk G) — the whole point is that
Android, once signed in, sees the exact same `entitlements/{uid}` document
regardless of which store the subscription actually came from.

This chunk does **not** build a full hosted web storefront. It prepares the
backend (the RevenueCat webhook, already store-agnostic) and documents the
minimal handoff a future web-hosting chunk would need.

## 2. RevenueCat dashboard setup

1. In the same RevenueCat project as the Android app (Chunk G), enable the Stripe integration under Billing → Stripe.
2. Connect a Stripe account (test mode for development — see `STRIPE_SETUP.md` §2).
3. Add a Web Billing offering/products mirroring the Android product IDs where the pricing model allows it.
4. Generate a RevenueCat **Web Purchase Link** (or use RevenueCat's hosted paywall for web) for the `default` offering — this is the actual URL a web-originated purchase flow would send a user to. No LocalBuzz-specific hosting is required for this link to work; RevenueCat hosts the purchase UI itself.

## 3. `pro` entitlement / products / offerings

Identical to Chunk G's Android setup — this backend does not distinguish
"was this entitlement granted via Android or web" for authorization
purposes; only `entitlements/{uid}.activeEntitlements` matters
(`services/revenuecat/entitlementService.ts`). `purchaseSource` (§12 in
`BILLING_BACKEND.md`) records *how* it was purchased for observability/
support purposes only.

## 4. RevenueCat webhook

The exact same `revenueCatWebhook` function (§6 in `BILLING_BACKEND.md`)
handles web-originated events too — RevenueCat's webhook payload shape is
the same regardless of store; `store: "STRIPE"` or `"RC_BILLING"` on the
event is how `purchaseSource` gets classified.

## 5. Test mode

Use RevenueCat's sandbox mode + Stripe test mode together for development —
neither system requires the other to also be "live" for a full test
purchase.

## 6. Production migration

No LocalBuzz-specific migration step beyond what `BILLING_BACKEND.md` §14
already covers (Blaze upgrade + secrets + `index.ts` exports). If a future
chunk builds a real hosted web paywall, that chunk should point users at the
RevenueCat Web Purchase Link (or embed RevenueCat's web paywall SDK) rather
than reimplementing purchase UI — this backend's webhook already handles
whatever it produces.

## 7. Minimal hosting/handoff note

Per the chunk spec: "do not build a full public website... create only
minimal hosting or handoff support when needed." Nothing in this chunk adds
any hosting — the Web Purchase Link (§2) is RevenueCat-hosted, requiring
zero LocalBuzz infrastructure. If a future chunk wants a LocalBuzz-branded
success/cancel landing page, it needs `successUrl`/`cancelUrl` values that
pass `services/stripe/redirectUrlValidation.ts`'s host allowlist
(`localbuzz.app`, `localhost`) — update `ALLOWED_REDIRECT_HOSTS` in
`contracts/billing/stripeContracts.ts` if a new hosting domain is added.
