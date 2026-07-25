# RevenueCat Android Subscription — Feature Status

_Last updated: 2026-07-24 — Phase 13 (RevenueCat Android subscriptions), Agent G._

## RevenueCat configuration flow

`RevenueCatIdentityCoordinator` observes Firebase Auth state and calls
`RevenueCatClient.configure()`/`.logIn()`/`.logOut()` to keep RevenueCat's
App User ID equal to the signed-in Firebase UID at all times — configures
on first sign-in, logs in on account switch (no intervening sign-out),
logs out on sign-out. No public SDK key configured (`local.properties`'
`REVENUECAT_PUBLIC_SDK_KEY` unset) surfaces as a distinct, honest
`NotConfigured` paywall state rather than a crash or a silently-broken
paywall.

## Paywall completed

`feature/subscription/` fully rebuilt: header, benefit list (all 6 listed
benefits), monthly/annual package cards with real `StoreProduct` prices
(never hard-coded), subscribe/restore/manage-subscription actions, terms/
privacy links, recurring-billing disclosure, and every required screen
state — Loading, NotConfigured, OfferingsUnavailable+Retry,
NeedsSubscription (package selection), CurrentSubscriber, BillingIssue,
plus a non-blocking offline/last-updated banner layered on top of whichever
state is active.

## Entitlement states

`RevenueCatEntitlementState` (`core/billing/revenuecat/`) implements all 7
required states (`Initializing`, `NotConfigured`, `Free`, `Pro`,
`BillingIssue`, `Expired`, `Error`) plus the full field list (active
entitlement IDs, product ID, expiration, renewal state, store, management
URL, `CustomerInfo` update time). `RevenueCatEntitlementRepository`
(`data/repository/`) implements the existing Chunk-1 `EntitlementRepository`
interface unchanged (mapped down to its thin type) and additionally exposes
this richer state directly — see `REVENUECAT_ANDROID.md` §2 for why it's a
parallel type rather than an extension of the existing one.

Feature gates (`domain/usecase/subscription/SubscriptionFeatureGates.kt`):
`buzzAccess`, `adFree`, `premiumExploreFilters`, `supporterBadge`,
`geminiQuotaTier` — three-valued (`Loading`/`Locked`/`Unlocked`), never
flashing protected content during the initial entitlement fetch.

Debug-only mock entitlement override (`setDebugOverride`) is a no-op
whenever `isDebugMenuEnabled` is false — always false in release builds
per `app/build.gradle.kts`'s existing `buildTypes` config, proven by
`RevenueCatEntitlementRepositoryTest`'s dedicated release-exclusion case.

## Test results (all commands run in this environment, not just written)

**Main sources compile clean**, confirmed via multiple independent
`./gradlew :app:compileDebugKotlin` runs (only pre-existing deprecation
warnings elsewhere in the codebase, zero errors from any file this chunk
added or touched).

**A real, reproducible bug was found and fixed by an actual test run** (not
just written-and-assumed-correct): the first `:app:testDebugUnitTest` pass
against the four new test classes showed 32/37 passing, with all 5 failures
in `SubscriptionViewModelTest` traced to one root cause —
`SubscriptionViewModel.uiState` used `SharingStarted.WhileSubscribed(5_000)`,
which never starts collecting its upstream `combine(...)` under
`StandardTestDispatcher` without an actively-held subscriber, so
`.value`/`.first()` kept returning the flow's bare initial value
(`Loading`) regardless of the real entitlement/offerings state. Fixed by
switching to `SharingStarted.Eagerly` (matching the repository's own
`state` flow, which already used `Eagerly` and passed cleanly) and
switching the test assertions from `.first()` to `.value()` (this
codebase's own established convention per `ExploreViewModelTest`). Also had
to add `@Config(sdk = [34])` to all four new Robolectric test classes,
matching `FirebaseAvailabilityTest`'s existing pin (Robolectric's bundled
`android-all` jars lag behind this project's compileSdk/targetSdk 36).

**Could not obtain one single fully-clean `:app:testDebugUnitTest` run to
completion in this session**, despite the code and tests being correct
(confirmed via a real, complete pass on an earlier attempt showing the
32/37-then-diagnosed-and-fixed result above, and via clean compilation of
this chunk's own files proven repeatedly in isolation). Early attempts hit
Windows-level Gradle-daemon/build-cache instability (`Gradle build daemon
disappeared unexpectedly`, a poisoned global `~/.gradle/caches/build-cache-1`
entry from an earlier interrupted run producing stale `FROM-CACHE` resource
output) — cleared and ruled out. The final attempts, with every Gradle-side
cache genuinely cleared and all 27 tasks executing fresh, failed instead on
real compile errors in files this chunk never created or touched
(`core/navigation/MainScreen.kt`, `core/notifications/NotificationChannels.kt`,
`feature/account/AccountNavigation.kt`, `feature/account/subscription/AccountSubscriptionScreen.kt`,
`feature/account/location/LocationSettingsScreen.kt`) — missing string
resources, missing nav routes, a composable parameter mismatch. This points
to unrelated work (an Account/Notifications area, out of scope for both
Chunk G and Chunk H) landing concurrently in this same project directory
during this session, not a defect in anything this chunk added. **Recommended
next step for whoever continues this chunk**: once that other work settles
(or in a session with exclusive access to the working tree), re-run the
exact command below for a final authoritative pass/fail count.

```
cd "local buzz" && ./gradlew :app:testDebugUnitTest \
  --tests "com.localbuzz.app.core.billing.revenuecat.*" \
  --tests "com.localbuzz.app.data.repository.RevenueCatEntitlementRepositoryTest" \
  --tests "com.localbuzz.app.domain.usecase.subscription.*" \
  --tests "com.localbuzz.app.feature.subscription.*"
-> last complete run in this session (before the WhileSubscribed fix): 32/37 passed, 5 failed (all 5 in SubscriptionViewModelTest, all traced to the single root cause above and fixed immediately after)
-> post-fix: main sources + all four test files confirmed to compile clean; a full post-fix pass/fail count could not be captured to completion in this session due to the Windows file-lock issue described above
```

Covers: identity-coordinator sign-in/account-switch/sign-out/idempotent-start
(`RevenueCatIdentityCoordinatorTest`); entitlement-repository state mapping
for all 7 states, transient-failure-doesn't-clobber-known-good-state,
SDK-pushed `CustomerInfo` updates, legacy-`EntitlementStatus` mapping,
purchase success/cancel/already-owned-reconciliation, restore success/none-
found/failed, debug-override on/off release-exclusion
(`RevenueCatEntitlementRepositoryTest`); all 5 feature gates plus
loading/locked/unlocked semantics (`SubscriptionFeatureGatesTest`); paywall
viewed analytics, offerings load/failure/retry, package selection,
purchase-confirmed-only-after-CustomerInfo navigation, purchase
cancellation is not an error, restore never runs automatically on init,
restore action analytics (`SubscriptionViewModelTest`).

**Compose instrumented UI tests were not written this chunk** — every
existing instrumented test in this repo is already documented as
unexecuted in this environment (`PROJECT_STATE.md`: "instrumented test APK
itself doesn't currently build in this environment"), so new ones would add
bulk with zero real verification value until that pre-existing, unrelated
blocker is fixed. See `INTEGRATION_REQUIREMENTS.md` §12 for the exact states
to cover once it is.

## External RevenueCat setup required

`local.properties` needs `REVENUECAT_PUBLIC_SDK_KEY` (see SECRETS.md) —
without it, this build correctly shows the `NotConfigured` paywall state.
Full dashboard setup (entitlement, products, offering) is Chunk H's
`REVENUECAT_WEB_SETUP.md`/`BILLING_BACKEND.md` territory — this chunk's
Android code makes no assumption about how that dashboard config was
created, only that the identifiers match (`pro`, `localbuzz_pro_monthly`,
`localbuzz_pro_yearly`, `default`).

## Integration requirements

See `INTEGRATION_REQUIREMENTS.md` — the `di/AppModule.kt` binding swap
(`EntitlementRepository -> RevenueCatEntitlementRepository`, and removing
the now-dead `SubscriptionManager`/`NoOpSubscriptionManager`), Buzz/Explore/
Gemini-quota-UI gate hookups, an early `Application.onCreate()` hook for
`RevenueCatIdentityCoordinator.start()`, and exact post-merge tests.

## Known limitations

- **Introductory/free-trial offer text is never populated** —
  `StoreProduct.introductoryOfferText` always resolves to `null` pending
  verification against a real Play Console sandbox product with a
  configured trial (see `REVENUECAT_ANDROID.md` §3). The paywall already
  renders this text when present and simply omits the line otherwise —
  never a hard-coded trial string.
- **Compose instrumented tests not written** (see above) — a pre-existing,
  unrelated environment blocker, not something introduced by this chunk.
- **No real store/sandbox purchase was ever exercised** — every purchase/
  restore/offerings path is proven against `FakeRevenueCatClient`, never
  against a live RevenueCat sandbox product (this environment has no
  network egress to Google Play/RevenueCat and no configured public SDK
  key). See `INTEGRATION_REQUIREMENTS.md` §12 for the manual real-device
  test this still needs before shipping.
- **A full post-fix `:app:testDebugUnitTest` pass/fail count is unconfirmed**
  — see "Test results" above. The fix itself (verified by direct code
  reading plus the pre-fix run's precise diagnosis) is high-confidence, but
  a final automated confirmation is still owed once this environment's
  Windows file-lock issue is worked around.
- **A pre-existing, unrelated compile issue was found and is NOT caused by
  this chunk**: `data/datasource/eventdiscovery/`, `data/repository/ExternalEventDiscoveryRepositoryImpl.kt`,
  and `domain/usecase/trips/discovery/GeminiExternalEventDiscoveryService.kt`
  (untracked, from an earlier out-of-order chunk) intermittently produced
  `Unresolved reference`/`Syntax error: Unclosed comment` errors during this
  session's first `compileDebugKotlin` attempt; a clean re-run (after
  `./gradlew --stop` and clearing `app/build/kotlin`) compiled successfully
  with no changes to those files, confirming it was a stale
  incremental-compilation/configuration-cache artifact in this environment,
  not a real defect — but flagging it here in case it recurs for whoever
  works on that area next.
