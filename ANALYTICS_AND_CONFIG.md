# LocalBuzz — Analytics, Remote Config, and Maintenance (Chunk K)

Companion to `ADMIN_OPERATIONS.md` (the moderation/audit side of this same
chunk) and `ENGAGEMENT_ANALYTICS.md` (Chunk 6's *separate* protected-
engagement-aggregate system — do not conflate the two; see §1.1).

---

## 1. Privacy-conscious client analytics

### 1.1 Three analytics-shaped systems in this repo — kept distinct

| | `core.analytics` (this chunk) | `core.firebase.AnalyticsLogger` (Chunk 2) | `analyticsDaily` (Chunk 6) |
|---|---|---|---|
| Purpose | Closed, privacy-guarded event allowlist for product analytics | Raw Firebase Analytics wrapper | Protected per-entity engagement counters for future business dashboards |
| Who calls it | Feature code, via `PrivacyAnalyticsLogger` only | Only `PrivacyAnalyticsLogger` (never feature code directly) | `recordEngagement` Cloud Function only |
| Backend | Firebase Analytics (Google) | Firebase Analytics (Google) | Firestore, admin-read-only |

`core.analytics.PrivacyAnalyticsLogger` **wraps** `core.firebase.AnalyticsLogger`
rather than duplicating Chunk 2's Firebase Analytics wiring — it adds a
closed event allowlist and consent gating on top, the two things that
interface didn't have on its own.

### 1.2 Event allowlist

`core/analytics/AnalyticsEvents.kt`'s `AnalyticsEvent` is a **sealed class**
of exactly the 19 required events (`onboarding_completed`,
`location_selected`, `feed_item_viewed`, `event_saved`, `event_shared`,
`directions_opened`, `special_offer_opened`, `search_submitted`,
`trip_created`, `external_event_saved`, `optimization_accepted`,
`business_registered`, `content_published`, `buzz_message_sent`,
`paywall_viewed`, `purchase_outcome`, `notification_opened`,
`data_export_requested`, `account_deletion_requested`) — mirrored exactly by
`functions/src/contracts/analytics/schemas.ts`'s `ANALYTICS_EVENT_NAMES` (same
19 literal strings; kept in sync only by both quoting the same names, no
shared code across the TS/Kotlin boundary). There is **no generic
`logEvent(name: String, params: Map<String, String>)` entry point exposed to
feature code** — each event's `params()` method returns only the specific,
typed fields that event supports, so a call site can never attach an
arbitrary parameter.

### 1.3 Sensitive-parameter guard

`core/analytics/SensitiveParamGuard.kt` filters by parameter **key**, not
value, before anything reaches the underlying Firebase Analytics SDK:

```kotlin
private val SENSITIVE_KEY_PATTERNS = listOf(
    "email", "phone", "address", "dob", "birth", "gender", "name",
    "lat", "lng", "lon", "longitude", "latitude",
    "token", "coupon", "payment", "card", "password", "ssn",
)
fun isSensitiveParamKey(key: String): Boolean =
    SENSITIVE_KEY_PATTERNS.any { pattern -> key.lowercase().contains(pattern) }
```

`PrivacyAnalyticsLogger.logEvent`: `event.params().filterKeys { key -> !isSensitiveParamKey(key) }`
— applied to every event before it reaches `AnalyticsLogger.logEvent`. This
covers exact location (`lat`/`lng`/`lon`), address, DOB, gender, email,
name, phone, coupon codes, payment/card data, auth tokens, and passwords —
the exact deny-list this chunk's brief specifies. What actually reaches
Analytics today: entity type, category, sponsored boolean, coarse distance
bucket, search result count, notification/paywall screen names, purchase
outcome — all coarse, non-identifying values, never full message text or a
report's details.

**Known, narrow limitation**: filtering is by key only, not value — given
the closed 19-event set above, no event today puts free-text user content
under an innocuous-looking key, so this is not exploitable in practice, but
it is a guard against *keys*, not a guarantee that no future event's `params()`
could put something sensitive under a poorly-chosen key name. Worth a
value-shape check (e.g. reject anything that looks like an email/phone
pattern regardless of key) if a future event needs less-structured text.

### 1.4 Consent and collection controls

`core/analytics/ConsentStore.kt`'s `ConsentState` has three **independently
togglable** booleans, DataStore-backed (`analytics_consent` preferences
file):

- `analyticsEnabled` (default `true`) — gates `PrivacyAnalyticsLogger`
  entirely; `false` means `logEvent` returns immediately without ever
  calling into Firebase Analytics.
- `crashReportingEnabled` (default `true`) — **deliberately not gated the
  same way** as analytics/marketing; non-fatal crash diagnostics are
  operationally necessary to keep the app stable, not a marketing signal.
  (`AdminCrashReporter` itself does not currently check this flag before
  recording — see §3's known-limitation note.)
- `marketingConsent` (default `false`, opt-in) — kept **entirely separate**
  from `analyticsEnabled`, matching the brief's "Marketing consent separate
  from analytics" requirement; nothing in this chunk reads it yet (no
  marketing/ads integration exists in this codebase to gate).

A DataStore read failure never blocks a caller: `PrivacyAnalyticsLogger`
`runCatching { consentStore.observe().first() }.getOrNull()` — a failed
read is treated as "consent unknown," which defaults to **allowing** the
event (matching `ConsentState`'s own safe defaults) rather than silently
dropping it.

**Critical diagnostics are never blocked by a marketing preference** — the
one collection state this chunk explicitly keeps un-gated by the
analytics/marketing toggles is crash reporting, exactly per the brief's
"Do not block critical security diagnostics based on marketing preference"
requirement. `functions/src/contracts/analytics/schemas.ts`'s
`OPERATIONALLY_NECESSARY_DIAGNOSTICS` documents the same reasoning
server-side for whichever future backend logging pipeline consults it.

---

## 2. Crashlytics abstraction

`core/crashreporting/AdminCrashReporter.kt` wraps `core.firebase.CrashReporter`
(Chunk 2's existing Crashlytics wiring) — not a second Crashlytics
integration. Two methods only:

```kotlin
interface AdminCrashReporter {
    fun recordNonFatal(throwable: Throwable, featureArea: String)
    fun breadcrumb(message: String, featureArea: String, appState: String? = null)
}
```

Every report is tagged with build/version metadata
(`version=${BuildConfig.VERSION_NAME}(${BuildConfig.VERSION_CODE})
build=${BuildConfig.BUILD_TYPE}`) and a `featureArea` string — no API
surface exists for attaching email, exact location, DOB, gender, auth/FCM
tokens, RevenueCat `CustomerInfo`, Stripe identifiers, full user-generated
text, or verification documents, since callers only ever pass a throwable
plus short, caller-authored strings.

No-ops safely when Firebase is unavailable — inherited from the underlying
`core.firebase.CrashReporter`/`DefaultCrashReporter`, which catches
`IllegalStateException` rather than crashing the app it's supposed to be
diagnosing.

**Two known, narrow gaps, neither fixed this chunk** (both low-severity —
the type doesn't guarantee misuse is impossible, but nothing in this
codebase currently misuses it):

1. Unlike `SensitiveParamGuard`, there is no automated guard preventing a
   caller from smuggling PII into the free-text `message`/`breadcrumb`
   string parameters — enforcement here is by convention (the doc comment),
   not by code. Currently moot: no call site anywhere in the admin module
   actually calls `AdminCrashReporter` at all yet (grep-verified — it's
   wired into DI via `CrashReportingModule.kt` but unused by any admin
   ViewModel).
2. `AdminCrashReporter` does not itself check `ConsentStore.crashReportingEnabled`
   before recording — it always forwards to `core.firebase.CrashReporter`.
   Given crash reporting's "operationally necessary, never gated by
   marketing preference" design intent (§1.4), this is likely acceptable as-is,
   but if `crashReportingEnabled` is ever meant to be a hard on/off switch
   (rather than purely a user-facing settings toggle with no enforcement
   behind it), that check needs adding here.

---

## 3. Remote Config and `appConfig`

**Two independent stores exist for admin-configurable values — this is the
single most important thing to understand before touching either side:**

| | `core.config.AppConfigRepository` (this chunk, Android read side) | `updateAppConfig` (this chunk, Cloud Function write side) |
|---|---|---|
| Backing store | **Firebase Remote Config** (via `FirebaseRemoteConfig` SDK) | **Firestore** `appConfig/default` document |
| Read by | `DefaultAppConfigRepository.currentValues()` | `domain.repository.AppConfigRepository` (a pre-existing, differently-scoped interface reading generic `appConfig/{documentId}` docs — see its own doc comment: "Client-tunable feature flags belong in Firebase Remote Config instead... this collection is for structured configuration Remote Config doesn't fit well") |
| Written by | Firebase Console / Remote Config REST API (manual, outside this app) | `updateAppConfig` callable (Admin SDK, atomic + audited) |

**These two stores do not talk to each other.** Concretely:
`ConfigViewModel.setMaintenanceEnabled` calls
`adminRepository.updateAppConfig(mapOf("maintenanceMode" to enabled))`,
which invokes `updateAppConfig` and writes
`appConfig/default.values.maintenanceMode` in **Firestore**. But
`MaintenanceGate`/`VersionGate` (§4, §5) read `maintenanceMode` /
`minimumSupportedVersion` from `AppConfigRepository.currentValues()`, which
reads **Firebase Remote Config**, never Firestore at all. **An admin
toggling maintenance mode from this chunk's own Config screen today has
zero effect on the value the app actually gates on.** This is a real,
significant gap — flagged here rather than fixed, because closing it safely
requires an architecture decision (merge Firestore `appConfig` into
`AppConfigRepository`'s read path, or make `updateAppConfig` write to Remote
Config via its REST API instead of Firestore) that this pass could not
verify by compiling/running (no Node/Gradle available in this environment,
§`feature/admin/FEATURE_STATUS.md`). **Recommended fix** for whoever picks
this up: prefer option A (merge read paths) — `updateAppConfig`'s atomic
transaction + audit log is worth keeping over reimplementing an equivalent
via the Remote Config REST API, so `DefaultAppConfigRepository.currentValues()`
should read the Firestore `appConfig/default` doc first (when present) and
fall back to Remote Config, then local defaults, in that order.

### 3.1 The 25 required keys

`functions/src/services/config/remoteConfigValidation.ts`'s
`CONFIG_KEY_SPECS` and `core/config/AppConfigContract.kt`'s `SPECS` both
cover all 25 keys from this chunk's brief (kept in sync only by both
quoting the same key names/bounds, no shared code across the TS/Kotlin
boundary, same convention as `ADMIN_OPERATIONS.md`'s audit-log fields):
`geminiDiscoveryModel`, `geminiOptimizationModel`, `geminiModerationModel`,
`freeDiscoveryQuota`, `proDiscoveryQuota`, `freeOptimizationQuota`,
`proOptimizationQuota`, `buzzSlowModeSeconds`, `buzzMessageLength`,
`profileImageMaxBytes`, `businessImageMaxBytes`, `buzzImageMaxBytes`,
`verificationFileMaxBytes`, `searchRadiusOptions`, `maximumSearchRadius`,
`featureBuzzEnabled`, `featureGeminiDiscoveryEnabled`,
`featureGeminiOptimizationEnabled`, `featureBusinessRegistrationEnabled`,
`maintenanceEnabled` (Remote Config key: `maintenanceMode` — reused from
Chunk 2's existing key rather than introducing a second, differently-named
one for the same concept), `maintenanceMessage`, `minimumSupportedVersion`,
`recommendedVersion`, `sponsoredFrequency`, `weekendRecommendationFrequency`.

**`searchRadiusOptions` fixed this chunk** — it was present on the Android
read side (`AppConfigContract.KEY_SEARCH_RADIUS_OPTIONS`, parsed from a
comma-separated Remote Config string, defaulting to `[5, 10, 25, 50]`) but
**entirely absent** from the Functions-side validator, meaning
`updateAppConfig` would silently drop any attempt to set it (indistinguishable
from a typo). Fixed by:

- Extending `ConfigValueType` with a `"numberArray"` variant (previously
  `"string" | "number" | "boolean"` only).
- Adding `searchRadiusOptions: { type: "numberArray", min: 1, max: 200, maxItems: 10 }`.
- `clampAndValidateConfigValues` now clamps every element into `[min, max]`,
  rejects non-array/empty/oversized/non-numeric-element input, and
  deduplicates + sorts the accepted array.
- `AppConfigUpdateSchema.values` widened to accept `z.array(z.number())` as
  a value type alongside string/number/boolean.

### 3.2 Validation guarantees, verified directly

- **App works when Remote Config is unavailable**: `DefaultAppConfigRepository.currentValues()`
  returns `localDefaults()` immediately when `!firebaseAvailability.isConfigured`,
  and catches `IllegalStateException` around the Remote Config read path
  too — never throws.
- **Invalid remote values rejected / numeric values clamped**: both sides —
  `AppConfigContract.clampNumeric` (Android, applied to every `long(key)`
  read) and `clampAndValidateConfigValues` (Functions, applied to every
  `updateAppConfig` call) clamp into `[min, max]`; a non-numeric value for a
  numeric key is rejected (`rejectedKeys`) rather than silently coerced.
- **Unknown feature flags ignored**: `clampAndValidateConfigValues` — a key
  absent from `CONFIG_KEY_SPECS` is silently dropped (not stored, not an
  error); the Android side only ever reads keys it explicitly knows about,
  so an unrecognized remote key is never even looked at.
- **Last-known valid configuration retained**: `DefaultAppConfigRepository.refresh()`
  swallows any fetch/activate failure (`runCatching { ... }.onFailure { Log.w(...) }`)
  — `currentValues()` keeps returning whatever Remote Config last
  successfully activated (or local defaults if it never has).
- **Debug fetch interval separate from release**: `refresh()` uses a
  `0`-second minimum fetch interval under `BuildConfig.DEBUG`, `3600`
  seconds (1 hour) otherwise.
- **Sensitive secrets never stored in Remote Config**: none of the 25 keys
  are a secret/API key — Gemini/RevenueCat/Stripe credentials remain
  Cloud-Function-side environment configuration, never a Remote Config
  value (`SECURITY.md` §8's "no secret API key in the Android app" applies
  here unchanged).
- **Server remains authoritative for quotas and protected limits**: the
  quota keys (`freeDiscoveryQuota`, `proDiscoveryQuota`, etc.) configure
  *server-side* quota-checking Cloud Functions (owned by the Gemini-discovery/
  itinerary-optimization chunks) — Remote Config here only tunes the limit
  value itself, never becomes the enforcement point; a modified client
  reading a different local value cannot grant itself a higher quota than
  the server enforces.

---

## 4. Maintenance mode

`core/config/MaintenanceGate.kt` — pure, two functions:

```kotlin
fun shouldBlock(snapshot: AppConfigSnapshot, isAdmin: Boolean): Boolean =
    snapshot.maintenanceEnabled && !isAdmin
fun message(snapshot: AppConfigSnapshot): String = snapshot.maintenanceMessage
```

Admin bypass is parameterized on a real, server-verified `isAdmin` boolean
(the same custom-claims check `ADMIN_OPERATIONS.md` §1 describes), never a
client-only flag an ordinary user could flip.
`feature/admin/maintenance/MaintenanceScreen.kt` implements the user-facing
message, Retry, and Get-help actions.

**Not wired up anywhere yet** — confirmed by grep: `MaintenanceGate.shouldBlock`
has no call site outside its own test file. Nothing in
`LocalBuzzApp.kt`/`MainScreen.kt` (not owned by this chunk) currently checks
it at startup or anywhere in the composition tree, so **toggling
`maintenanceEnabled` today has no visible effect on any running app,
independent of §3's data-store mismatch** — even if that mismatch were
fixed, nothing reads `MaintenanceGate` at all yet. See
`feature/admin/INTEGRATION_REQUIREMENTS.md` §7 for the exact integration
point needed. The brief's "Protected backend functions should also respect
maintenance state where necessary" is similarly not implemented — none of
this chunk's own Cloud Functions check `maintenanceEnabled` before
executing (arguably correct for admin actions themselves, which must keep
working *during* maintenance to allow disabling it again, but Gemini/
booking-adjacent functions owned by other chunks would need this and
currently don't have it).

---

## 5. Minimum supported version

`core/config/VersionGate.kt` — pure semantic-version comparison
(`SemanticVersion.parse` returns `null` rather than throwing on a malformed
string, so a corrupted remote value can never crash version gating; falls
back to `VersionStatus.SUPPORTED` whenever either remote value fails to
parse):

```kotlin
enum class VersionStatus { SUPPORTED, RECOMMENDED_UPDATE, REQUIRED_UPDATE }
```

Uses semantic-version string comparison consistently (matching
`BuildConfig.VERSION_NAME`'s existing type) rather than mixing in a second,
integer-version-code scheme — a deliberate, documented choice, not an
oversight. `feature/admin/maintenance/RequiredUpdateScreen.kt` implements
the explanation, "Open Play Store" (via an explicit market:// / Play Store
web-fallback intent, never a bare deep link that could dead-end), Retry
(re-fetches config and re-evaluates), and Get-help actions. **No infinite
loop risk when the Play Store is unavailable**: the "Open Play Store" action
is a fire-and-forget intent launch, not a blocking wait — if the intent
fails to resolve, the screen simply remains, still showing Retry/Get-help.

**Not wired up anywhere yet** — same gap as maintenance mode (§4):
`VersionGate.evaluate` has no call site outside its own test file. Both gates
share the same missing integration point; see
`feature/admin/INTEGRATION_REQUIREMENTS.md` §7 for both together.

---

## 6. Operational metrics and admin dashboard

`functions/src/services/analytics/operationalMetrics.ts` and
`functions/src/services/admin/dashboardMetrics.ts` both use only Firestore
`.count()` aggregate queries — collection-level counts, never a per-user
document fetched or returned. `pushDeliveryFailureRate`/`functionErrorRate`
are honestly reported as `null` (no Cloud Logging/FCM-delivery-receipt sink
is wired up in this environment) rather than fabricated — an honest empty
state, matching `APP_SPEC.md` §6.5's "never invented" principle applied
here to operational metrics rather than Gemini output.

Client write protection, verified directly against `firestore.rules`:

```
match /analyticsDaily/{documentId} {
  allow read: if isAdmin();
  allow write: if false;
}
```

No Android client can write to any metrics-backing collection this chunk
reads from — `getAdminDashboard`/`getOperationalMetrics` are read-only
callables backed entirely by server-side aggregate queries.

---

## 7. Known limitations summary

See `feature/admin/FEATURE_STATUS.md` for the complete list (test results,
environment constraints). Repeated here because they're specific to this
document's subject matter:

1. **§3 — the admin Config screen's data store and the app's actual read
   path for maintenance mode / version gating are two different systems**
   (Firestore vs. Firebase Remote Config) that don't talk to each other.
   This is the single highest-priority fix for this chunk's config system,
   not attempted in this pass because it needed a build/compile
   verification this environment could not provide.
2. **§4, §5 — `MaintenanceGate`/`VersionGate` are not called from anywhere**
   in the app's actual composition/startup path yet — even independent of
   item 1, maintenance mode and required-update enforcement have no runtime
   effect today.
3. **§1.3 — the sensitive-parameter guard filters by key, not value.**
4. **§2 — `AdminCrashReporter` doesn't check `crashReportingEnabled` before
   recording**, and has no automated guard against a caller putting PII in
   its free-text message parameters (unlike analytics' `SensitiveParamGuard`).
