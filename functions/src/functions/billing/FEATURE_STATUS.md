# Billing Backend — Feature Status

_Last updated: 2026-07-24 — Phase 14 (Stripe/RevenueCat Web + backend billing), Agent H._

## RevenueCat configuration flow

Webhook (`revenueCatWebhook.ts`, `onRequest`) → shared-secret Authorization
header check (`services/revenuecat/webhookAuth.ts`) → Zod-validated payload
(`contracts/billing/revenueCatWebhookContracts.ts`) →
`applyRevenueCatWebhookEvent` (`services/revenuecat/entitlementMirror.ts`):
idempotent (`billingWebhookEvents/{eventId}`), ordering-aware (never
regresses on a stale/out-of-order event), writes `entitlements/{firebaseUid}`
in the exact schema Android's `EntitlementDto` (Chunk 3) already reads.
`TRANSFER` events update both the source and destination uid's documents.
Anonymous-RevenueCat-user events (`$RCAnonymousID:...`) are recognized and
skipped rather than creating a garbage document.

## Paywall completed

Not applicable to this chunk — the paywall itself is Chunk G
(`feature/subscription/`). This chunk is backend-only.

## Entitlement states

Backend-side, `services/revenuecat/entitlementService.ts` exposes
`getProStatus(uid)` / `getAiQuotaTier(uid)` — fails closed to Free on any
read error, matches the chunk spec's "fail closed for protected backend
features" requirement exactly. `revenueCatEventClassification.ts`'s
`computeEntitlementUpdate` maps all 13 RevenueCat event types to entitlement
state transitions (see `BILLING_BACKEND.md` §6 and that file's own doc
comment for the two documented simplifications: `SUBSCRIPTION_PAUSED` and
introductory-offer parsing are approximated, not verified against a live
sandbox).

## Test results (all commands run in this environment, not just written)

**TypeScript compiles clean:**
```
cd functions && npx tsc --noEmit
-> no errors
```

**ESLint clean** (`src/functions/billing`, `src/services/revenuecat`,
`src/services/stripe`, `src/contracts/billing`, `test/billing`):
```
cd functions && npx eslint src/functions/billing src/services/revenuecat src/services/stripe src/contracts/billing test/billing
-> no errors
```

**Pure unit tests** (`test/billing/` — no emulator, Zod schemas, event
classification, webhook auth, Stripe signature verification, price
allowlist, redirect-URL validation, Checkout session service against a
mocked `fetch`):
```
cd functions && npx jest test/billing
-> 52/52 passed, 0 failures, 7 test suites
```

**Firestore-emulator-backed tests** (`test/rules/billing/` — entitlement
mirror writes/idempotency/staleness/transfer, entitlement service reads,
Stripe customer-link store, Stripe webhook handler's Firestore side):
```
firebase emulators:exec --project demo-localbuzz-billing4 "jest --config jest.rules.config.js test/rules/billing"
-> 16/16 passed, 0 failures, 4 test suites
```

One real bug was caught and fixed by an earlier run of this chunk (not just
written-and-assumed-correct): `TRANSFER` events initially fell through to
`computeEntitlementUpdate`'s `default` no-op branch for the destination uid
(the switch had no `TRANSFER` case), so a transferred entitlement was
removed from the source uid but never actually granted to the destination
uid. Fixed by adding `TRANSFER` to the same case group as
`INITIAL_PURCHASE` (destination-side grant); the source-side removal was
already correct. A second, unrelated bug was also caught and fixed before
that run: `applyTransferEvent`'s original implementation interleaved
`tx.get()`/`tx.set()` per-uid inside a loop, which violates Firestore's
"all reads before all writes" transaction rule — restructured to read every
affected document up front via `Promise.all`, then write.

On this verification pass, `npm run lint`'s scope (`eslint src test`) was
actually run against this chunk's files for the first time and caught 14
real lint errors the prior pass never checked for: an unsafe `any`
assignment in `stripeWebhook.ts` from `JSON.parse(...)` being assigned
straight to a hand-written type annotation (fixed by validating the parsed
body against a new `StripeWebhookEventEnvelopeSchema` Zod schema in
`contracts/billing/stripeContracts.ts` instead — stricter than the old
approach, since malformed *shapes*, not just malformed JSON, are now
rejected as "Malformed payload"); a `no-fallthrough` false-negative-turned-
error in `revenueCatEventClassification.ts` caused by an explanatory
comment sitting *between* two grouped case labels (moved the comment above
the whole case group instead — same grouped-fallthrough semantics, no
functional change); and 12 test-file-only issues in
`checkoutSessionService.test.ts` (unnecessary `as unknown as typeof fetch`
double-casts, `async () => (...)` mock implementations with no `await`
inside, and an untyped `fetchMock.mock.calls[0]` destructure) — all fixed
without changing what any test actually asserts, confirmed by re-running
`npx jest test/billing` (still 52/52) and the emulator-backed billing rules
suite (still 16/16) after the fixes.

**Not exported from `functions/src/index.ts`** and **not deployed** — this
project runs on the Firebase Spark plan, which cannot host any Cloud
Function at all (same constraint as every other function in this repo —
see `provisionUserProfile.ts`'s doc comment, `SECURITY.md` §1.1). See
`INTEGRATION_REQUIREMENTS.md` §1 for the exact export lines once the
project upgrades to Blaze.

## External RevenueCat/Stripe setup required

See `REVENUECAT_WEB_SETUP.md`, `STRIPE_SETUP.md`, and `BILLING_BACKEND.md`
for the full dashboard walkthroughs. Nothing in either dashboard is
configured from this environment (no network egress to RevenueCat/Stripe
assumed available here, and no real account credentials provided).

## Integration requirements

See `INTEGRATION_REQUIREMENTS.md` — required `index.ts` exports, secrets,
package-dependency note (no `stripe` npm package added; REST-via-`fetch`
used instead), Firestore-rule confirmation (none required — existing
`entitlements/{uid}` rule already correct; two new server-only collections
documented for optional explicit-deny rules), emulator limitations, exact
post-merge tests.

## Known limitations

- **`SUBSCRIPTION_PAUSED` handling is a documented simplification** —
  removes the entitlement from `activeEntitlements` for the pause window
  and assumes `willRenew: true` (Play's pause auto-resumes), never verified
  against RevenueCat's actual `CustomerInfo` shape during a live sandbox
  pause (see `revenueCatEventClassification.ts`'s doc comment).
- **No `stripe` npm package** — Stripe calls go through a hand-rolled
  `fetch`-based REST client and hand-rolled webhook-signature verification
  (both unit-tested against Stripe's publicly documented behavior/algorithm,
  never against Stripe's real API in this environment). See
  `STRIPE_SETUP.md` §5 for the trivial SDK-swap follow-up.
- **`onRequest` HTTP layer untested end-to-end** — `req.rawBody` population,
  secret resolution via `defineSecret(...).value()`, and the full
  request/response plumbing were never exercised against a real Functions
  emulator + real HTTP POST in this environment (see
  `INTEGRATION_REQUIREMENTS.md` §8) — only the underlying handler functions
  (`applyRevenueCatWebhookEvent`, `processStripeWebhookEvent`, signature/auth
  logic) were tested directly.
- **Stripe webhook does not write `entitlements/*`** — deliberate (see
  `BILLING_BACKEND.md` §5), not a gap, but worth restating: if a future
  Stripe-without-RevenueCat use case needs direct entitlement grants, that's
  new design work, not an oversight here.
- **No admin tooling to review a suspicious transfer/refund** — mirrors this
  project's existing "no moderator/admin tooling yet" known issue
  (`PROJECT_STATE.md`).
