# RevenueCat Subscription — Integration Requirements

_What a merge of this chunk needs from files this chunk does not own. See
`REVENUECAT_ANDROID.md` for the design reasoning behind each item below._

## 1. Root DI wiring — swap the `EntitlementRepository`/`SubscriptionManager` bindings

`di/AppModule.kt` (not owned by this chunk) currently binds:

```kotlin
@Binds @Singleton
abstract fun bindEntitlementRepository(impl: NoOpEntitlementRepository): EntitlementRepository

@Binds @Singleton
abstract fun bindSubscriptionManager(impl: NoOpSubscriptionManager): SubscriptionManager
```

Replace the first with:

```kotlin
@Binds @Singleton
abstract fun bindEntitlementRepository(impl: RevenueCatEntitlementRepository): EntitlementRepository
```

**Remove** the `SubscriptionManager` binding entirely (and the now-dead
`core/billing/SubscriptionManager.kt`/`NoOpSubscriptionManager` — that
interface has no way to pass an `Activity` into a purchase call, so nothing
in this chunk implements it; `RevenueCatEntitlementRepository.purchase()`/
`.restore()`/`.loadOfferings()` are the real API and `SubscriptionViewModel`
already injects the concrete `RevenueCatEntitlementRepository` directly, not
through either interface).

## 2. RevenueCat dependency and version

**None required** — `gradle/libs.versions.toml` already has
`revenueCat = "9.1.0"` and `app/build.gradle.kts` already has
`implementation(libs.revenuecat.purchases)` / `implementation(libs.revenuecat.purchases.ui)`,
added in an earlier chunk in preparation. This chunk verified against that
exact version (9.1.0) — confirmed via the actual resolved jar's
`com.revenuecat.purchases.interfaces.*` callback signatures, not assumed.

## 3. Public SDK-key configuration

`local.properties` needs `REVENUECAT_PUBLIC_SDK_KEY=<your Android public key>`
from the RevenueCat dashboard (Project Settings → API Keys → Public
app-specific key for the Android app). Until it's set, the paywall correctly
shows `PaywallScreenState.NotConfigured` (never a hard crash, never a fake
key). No code change needed — `app/build.gradle.kts` already threads this
into `BuildConfig.REVENUECAT_PUBLIC_SDK_KEY` from an earlier chunk.

## 4. ProGuard / R8

RevenueCat's `purchases`/`purchases-ui` artifacts ship their own consumer
ProGuard rules (standard for RevenueCat's Android SDK distribution), so no
rule needs adding to `app/proguard-rules.pro` for the SDK itself. If a
release build strips something unexpectedly, check for these classes
specifically (they cross a JSON/reflection boundary in RevenueCat's own
internals): `com.revenuecat.purchases.CustomerInfo`,
`com.revenuecat.purchases.models.StoreProduct`. This chunk could not verify
a real `assembleRelease` + R8 pass in this environment (see
`FEATURE_STATUS.md`), so treat this as unconfirmed until a real release
build is run.

## 5. Firebase-session hooks (early `RevenueCatIdentityCoordinator.start()`)

Hilt singletons are built lazily on first injection. Nothing in this
chunk's owned files runs early enough at process start to guarantee
`RevenueCatIdentityCoordinator` starts observing auth state before the first
paywall/gate check — `RevenueCatEntitlementRepository`'s `init` block calls
`identityCoordinator.start()` as a best-effort trigger (works as soon as
*anything* injects the repository, which happens as soon as any gate or the
paywall is used), but for the tightest possible window, add to
`LocalBuzzApplication.onCreate()` (or an `@AndroidEntryPoint` early hook):

```kotlin
@Inject lateinit var revenueCatIdentityCoordinator: RevenueCatIdentityCoordinator
// in onCreate():
revenueCatIdentityCoordinator.start()
```

## 6. Buzz gate hookup

`feature/buzz/` (not owned) should inject
`domain.usecase.subscription.SubscriptionFeatureGates` and gate posting
(not necessarily read access — APP_SPEC.md §4.3 leaves that split to
`feature/buzz`'s own call) on `gates.buzzAccess.collectAsStateWithLifecycle()`
being `GateState.Unlocked`. Show a loading placeholder (never the compose
button enabled-by-default) while `GateState.Loading`, and route to
`SubscriptionRoute` when `GateState.Locked`.

## 7. Explore gate hookup

`feature/explore/` (not owned) should gate the premium filter chips (hidden
gems sort, advanced accessibility filters, saved custom filter presets —
APP_SPEC.md §5) on `gates.premiumExploreFilters`, same loading-state
handling as §6.

## 8. Gemini quota UI hookup

Wherever the Gemini search/optimization quota UI lives (not yet built as of
this chunk — Phases 11/12 in `PROJECT_STATE.md`'s roadmap are still
unchecked) should read `gates.geminiQuotaTier` to decide which tier of quota
copy to display ("3/3 searches today" vs. "20/20"). The actual quota
**numbers** and **enforcement** come from the Chunk H billing backend's
`EntitlementService`/`aiUsageQuotas` — this gate is UI-only and must never
be treated as authorization.

## 9. Manifest requirements

**None.** RevenueCat's Android SDK needs no manifest entries beyond what
Google Play Billing's own manifest merge already contributes automatically
(the `purchases` AAR's own manifest declares the Billing-related
`<queries>`/permissions via merge — nothing this chunk needs to add
explicitly to `AndroidManifest.xml`, which is why it isn't in this chunk's
owned/touched file list).

## 10. Supporter badge hookup

Wherever the public profile / Buzz message UI renders a user's badge (not
owned by this chunk) should read `gates.supporterBadge` for the *current
user's own* badge state when composing a new profile/message; a badge shown
on *another* user's profile/message should come from that user's mirrored
Firestore entitlement (`publicProfiles`/`entitlements/{uid}`, per
APP_SPEC.md §6.2), never from this device's own `SubscriptionFeatureGates`
instance (which only reflects the signed-in user).

## 11. Resource conflicts

None. `strings_subscription.xml` is new (`subscription_*` keys), no overlap
with `strings.xml`/`strings_business.xml`/`strings_buzz.xml`/`strings_explore.xml`/`strings_trips.xml`.

## 12. Exact post-merge tests

- Re-run `./gradlew :app:testDebugUnitTest --tests "com.localbuzz.app.core.billing.revenuecat.*" --tests "com.localbuzz.app.data.repository.RevenueCatEntitlementRepositoryTest" --tests "com.localbuzz.app.domain.usecase.subscription.*" --tests "com.localbuzz.app.feature.subscription.*"` after the §1 DI swap — confirms nothing about the rebind changes behavior (it shouldn't; these tests construct the repository directly, not through Hilt).
- Add a Hilt `@BindValue`-based integration test (new, not written this chunk) once §1's swap lands, confirming `EntitlementRepository` injected app-wide really resolves to `RevenueCatEntitlementRepository`, not the now-deleted `NoOpEntitlementRepository`.
- A manual, real-device test against a RevenueCat **sandbox** offering once §3's key is set: load paywall → purchase monthly (sandbox) → confirm `CustomerInfo` reflects `pro` → force-quit and relaunch → confirm `Pro` state persists from cache → toggle device network off → confirm `OfflineInfo` banner appears with a real cached timestamp.
- A real `assembleRelease` + `R8`/ProGuard pass (never run in this environment — no release signing config exists yet per `app/build.gradle.kts`'s Chunk 1 comment) to confirm §4's assumption about no extra ProGuard rules needed.
- Compose instrumented tests for the paywall states were **not written this chunk** — every existing instrumented test in this repo is already documented as unexecuted in this environment (`PROJECT_STATE.md`: "Compose instrumented tests: not executed... instrumented test APK itself doesn't currently build in this environment"), so new ones would add bulk with zero real verification value until that pre-existing blocker is fixed. Once it is, add Compose tests for: Loading, NotConfigured, NeedsSubscription (package selection, price/trial display), CurrentSubscriber, BillingIssue, OfferingsUnavailable+retry, offline banner.
