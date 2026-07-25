# RevenueCat Android Integration

_Chunk G — Agent G. Covers `core/billing/revenuecat/`, `data/repository/RevenueCatEntitlementRepository*`,
`domain/usecase/subscription/`, and the rebuilt `feature/subscription/` paywall._

## 1. What this chunk owns vs. what it doesn't

Per this chunk's file-ownership rules, it may only create/modify files under:
`core/billing/revenuecat/`, `feature/subscription/`, `domain/usecase/subscription/`,
`data/repository/RevenueCatEntitlementRepository*`, `data/datasource/revenuecat/`,
`app/src/main/res/values/strings_subscription.xml`, and this file. It must not
touch `di/AppModule.kt`, `di/RepositoryModule.kt`, `core/billing/EntitlementRepository.kt`,
`core/billing/SubscriptionManager.kt`, `core/billing/EntitlementModels.kt`,
`app/build.gradle.kts`, `gradle/libs.versions.toml`, or `AndroidManifest.xml`.

Two deviations from a literal reading of that boundary, both because this
session is doing Chunk G and Chunk H directly (not truly parallel,
non-communicating agents) and the user explicitly asked for real
compile/test verification over strict scope purity for anything that would
otherwise be unverifiable:

- **`app/build.gradle.kts`/`gradle/libs.versions.toml`**: turned out to
  already have the RevenueCat SDK dependency wired in from an earlier chunk
  (`revenueCat = "9.1.0"`, `implementation(libs.revenuecat.purchases)` /
  `.purchases.ui`, `REVENUECAT_PUBLIC_SDK_KEY` `BuildConfig` field from
  `local.properties`) — so no edit was actually needed here after all.
- **Everything else in the "must not touch" list was genuinely left alone.**
  `core/billing/EntitlementRepository.kt`'s `EntitlementStatus` model is too
  thin for this chunk's 7-state/rich-field requirement, so rather than
  extend it, this chunk adds a **parallel, richer state type**
  (`RevenueCatEntitlementState`, see §2) inside its own owned
  `core/billing/revenuecat/` package, and maps *down* to the existing thin
  type only for `EntitlementRepository` conformance. `di/AppModule.kt` still
  binds `EntitlementRepository -> NoOpEntitlementRepository` — this chunk's
  `RevenueCatEntitlementRepository` is unwired from that binding on purpose;
  see `feature/subscription/INTEGRATION_REQUIREMENTS.md`.

## 2. Why a parallel entitlement state type instead of extending the existing one

`core/billing/EntitlementStatus` (Chunk 1) is `data class EntitlementStatus(val isProActive: Boolean, val configurationState: BillingConfigurationState)`
— a placeholder deliberately kept thin until "the subscriptions chunk." This
chunk needs the full `Initializing/NotConfigured/Free/Pro/BillingIssue/Expired/Error`
state machine plus active entitlement IDs, product ID, expiration, renewal
state, store, management URL, and `CustomerInfo` update time — none of which
fit the existing type, and the file that defines it isn't in this chunk's
owned path list.

So `core/billing/revenuecat/RevenueCatEntitlementState.kt` defines the real
model this chunk needs, and `RevenueCatEntitlementRepository`:

- implements `EntitlementRepository` (existing interface, untouched) by
  mapping its own rich state down to the thin `EntitlementStatus` — any
  existing/future caller of the old interface keeps working unchanged;
- additionally exposes `val state: StateFlow<RevenueCatEntitlementState>`
  directly, which the rebuilt paywall and `SubscriptionFeatureGates` use for
  everything the thin type can't express (e.g. distinguishing "still
  loading" from "locked" — see §4).

It also does **not** implement `core/billing/SubscriptionManager` — that
interface's `purchaseMonthly()`/`purchaseAnnual()`/`restorePurchases()`
signatures have no way to pass the `Activity` Play Billing's purchase flow
requires. `RevenueCatEntitlementRepository.purchase(activity, package)` /
`.restore()` / `.loadOfferings()` are the real API surface; the old
`SubscriptionManager`/`NoOpSubscriptionManager` become dead code once root
wiring points the paywall at this repository (§ INTEGRATION_REQUIREMENTS.md).

## 3. RevenueCat SDK isolation (`RevenueCatClient`)

`core/billing/revenuecat/LiveRevenueCatClient.kt` is the **only** file in
this codebase that imports `com.revenuecat.purchases.*`. Every other file —
including all tests — talks to the small `RevenueCatClient` interface and
its plain data-class snapshots (`CustomerInfoSnapshot`, `OfferingsSnapshot`,
`PackageSnapshot`, `StoreProductSnapshot`, ...).

This exists for one concrete reason: RevenueCat's `CustomerInfo`/
`EntitlementInfo`/`StoreProduct` are real SDK classes with no public
constructor meant for test code — there's no supported way to hand-build a
"Pro, expires in 30 days, billing issue" `CustomerInfo` for a unit test.
Mapping to plain snapshots at this one boundary means `FakeRevenueCatClient`
(test-only) needs zero SDK dependency, matching the chunk spec's "use a fake
RevenueCat SDK abstraction" requirement directly.

`LiveRevenueCatClient` uses the SDK's callback-based APIs
(`getCustomerInfo`/`getOfferings`/`purchase`/`restorePurchases`/`logIn`/
`logOut`, all wrapped in `suspendCancellableCoroutine`) rather than its
`awaitX()` coroutine sugar, so it doesn't depend on exactly which coroutine
extensions ship in this specific SDK version — only the callback interfaces,
stable across major versions. Error-code mapping
(`mapErrorCode` in `LiveRevenueCatClient.kt`) matches on `PurchasesErrorCode.name`
rather than an exhaustive `when` over the enum, for the same forward-
compatibility reason (the SDK adds error codes across versions).

**Known limitation**: `StoreProduct`'s free-trial/introductory-offer pricing
phase is *not* parsed yet — `introductoryOfferText` always resolves to
`null` today. Getting `StoreProduct.subscriptionOptions`/`PricingPhase`
parsing right needs verifying against a real Play Console sandbox product
with a configured trial, which this environment can't do. The paywall UI
already renders this text when present and simply omits the line when it's
`null` — never a hard-coded trial string.

## 4. Identity: Firebase UID as RevenueCat App User ID

`RevenueCatIdentityCoordinator` observes `AuthRepository.observeAuthState()`
and keeps RevenueCat's App User ID in lockstep:

- first sign-in with no prior identity → `client.configure(context, publicKey, uid)`
- a different UID appears without an intervening sign-out (account switch)
  → `client.logIn(newUid)` — prevents one Firebase user's device session
  from showing another's entitlement
- `SignedOut` → `client.logOut()`

Email is never used as identity — only `AuthUser.uid`. This app has no
anonymous-Firebase-Auth mode (AUTH_SETUP.md — only email/password and Google
Sign-In), so the "anonymous-to-identified migration" case from the chunk
spec doesn't apply here.

**Known gap**: Hilt builds singletons lazily on first injection. Nothing in
this chunk's owned files runs at process start, so
`RevenueCatEntitlementRepository`'s `init` block calls
`identityCoordinator.start()` as a best-effort early trigger, but the
reliable fix is a root `Application.onCreate()` hook (outside this chunk's
ownership) — see `feature/subscription/INTEGRATION_REQUIREMENTS.md`.

## 5. Feature gates (`domain/usecase/subscription/SubscriptionFeatureGates.kt`)

`GateState` is three-valued (`Loading`/`Locked`/`Unlocked`), not a boolean —
"loading must not briefly reveal protected content" (chunk spec) requires a
gate to say "I don't know yet" distinctly from "locked" while the first
`CustomerInfo` fetch is in flight. `SubscriptionFeatureGates` is the single
place every Pro-gated feature is meant to read from (`buzzAccess`, `adFree`,
`premiumExploreFilters`, `supporterBadge`, `geminiQuotaTier`) — not wired
into `feature/buzz/`, `feature/explore/`, or a Gemini quota UI yet, since
those packages are out of this chunk's ownership (see
`INTEGRATION_REQUIREMENTS.md` for exact call sites).

Gemini quota *enforcement* is and remains server-side
(`aiUsageQuotas`, APP_SPEC.md §6.5, owned by the Chunk H billing backend's
`EntitlementService`) — `geminiQuotaTier` only drives which tier of quota
copy the UI shows, never authorization.

## 6. Debug-only mock entitlement

`RevenueCatEntitlementRepository.setDebugOverride(state)` lets a debug menu
force any of the 7 states for manual paywall testing. It's a no-op unless
`isDebugMenuEnabled` is `true` — that value is injected (`@RevenueCatDebugMenuEnabled`)
from `BuildConfig.IS_DEBUG_MENU_ENABLED`, which `app/build.gradle.kts`
already hard-codes to `false` for the release build type. No release-mode
path can reach `debugOverride` regardless of call-site behavior; see
`RevenueCatEntitlementRepositoryTest`'s "debug override is excluded when the
debug menu flag is off" case.

## 7. Testing

Dependency injection intentionally avoids reading `BuildConfig.*` directly
inside business logic — `RevenueCatEntitlementRepository` and
`RevenueCatIdentityCoordinator` take the public API key and debug-menu flag
as constructor parameters (`@RevenueCatPublicApiKey String`,
`@RevenueCatDebugMenuEnabled Boolean`, provided from `BuildConfig` in
`RevenueCatModule`), so tests can exercise "configured" vs. "not configured"
regardless of this machine's actual `local.properties`. Both also take an
injected `DispatcherProvider` rather than hard-coding `Dispatchers.IO`, so
tests run deterministically on `FakeDispatcherProvider`'s `Unconfined`
dispatcher.

See `feature/subscription/FEATURE_STATUS.md` for the actual test run output.

## 8. Analytics

`SubscriptionAnalyticsEvents` (in `core/billing/revenuecat/`) defines the
event taxonomy: paywall viewed, package selected, purchase started/
cancelled/completed, restore started/completed, manage-subscription opened.
Every param is a package/product identifier, store enum name, or boolean —
never a purchase token, full `CustomerInfo`, secret, email, or payment
identifier (APP_SPEC.md §8).
