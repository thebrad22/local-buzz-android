# LocalBuzz — Project State

_Last updated: 2026-07-22 — Chunk 3 (Firestore data model)_

## Current chunk

**Chunk 3: complete Firestore data model — Kotlin domain models, DTOs,
mappers, repositories, geohash/distance utilities, collection-specific
Firestore + Storage security rules, composite indexes, emulator rules
tests, and seed data.** No full feature screens, production authentication
UI, Gemini functionality, RevenueCat purchases, or Stripe payments yet —
those are explicitly out of scope for this chunk. See `DATA_MODEL.md` and
`SECURITY.md` for the full data model and authorization model this chunk
introduces.

## Chunk 3 summary

- **18 domain entities** modeled end-to-end (domain model → Firestore DTO →
  mapper → repository interface → Firebase implementation): UserAccount,
  PrivateProfile, PublicProfile, Business, BusinessVerificationRequest,
  Event, Special, SavedItem, BuzzChannel, BuzzMessage, Trip, TripItem,
  Entitlement, Report, Block, AppNotification, FcmTokenInfo, AppConfig.
- **14 repositories** (`domain/repository` interfaces + `data/repository`
  Firebase implementations), each with typed `DomainResult`/`DomainError`
  handling, `Flow`-based real-time observation where justified (Buzz
  messages, notifications, saved items, blocked users, trips/trip items),
  and geohash-bounded radius queries for Business/Event/Special.
- **`core/location/Geohash.kt` + `GeoDistance.kt`** — from-scratch geohash
  encode/decode, 3×3-neighborhood query bounds, Haversine distance,
  mile/km conversion, coordinate validation, dedup-merge helper. 23 unit
  tests, all passing on first real run (including a Denver-geohash-prefix
  assertion and Denver↔Boulder / NYC↔LA distance approximations).
- **`data/datasource/firestore/GeoQueryExecutor.kt`** — the full geohash
  query flow (validate → bounds → concurrent bounded queries → merge by ID
  → exact-distance filter → sort), used by all three radius-query
  repositories.
- **Full collection-specific `firestore.rules`** (deny-by-default fallback
  + per-collection rules, field allowlists via `diff().affectedKeys()`,
  ownership/business-control checks, numeric/string/array bounds) and
  **path-specific `storage.rules`** — see "Known deviation" below for one
  documented fallback.
- **`firestore.indexes.json`** — 18 composite indexes, each mapped to the
  query it supports (3 implemented today via index-prefix matching, 15
  planned for near-future Home/Explore/Trips/Notifications query shapes —
  see `DATA_MODEL.md` §8).
- **116 Firestore + Storage rules tests**, run against the real Emulator
  Suite (not a simulated engine) — caught and fixed 3 real rule bugs by
  actually executing them (see "Bugs found" below).
- **`scripts/seed-emulator-data.js`** rewritten to seed a full deterministic
  sample dataset (2 users/profiles, 2 businesses, 3 events, 2 specials, 1
  Buzz channel + message, 1 trip + 2 items, 2 entitlement docs, 1 public
  `appConfig` doc) — verified end-to-end against the real emulator,
  including a geohash cross-check between the seed script's JS encoder and
  the Kotlin encoder (both independently produced `9xj64fk3s` for the same
  Denver coordinates).
- **`scripts/migrate-firestore.ts`** — migration framework placeholder;
  guardrails (`--project` required, `--confirm` or `--dry-run` required)
  verified by actually running all four argument combinations.
- **`functions/src/types/backendCollections.ts`** — TypeScript shapes for
  the 9 fully server-controlled collections.
- **`DATA_MODEL.md`** and **`SECURITY.md`** written.

## Known deviation: Storage cross-service ownership check

The original design for `storage.rules` used Storage's documented
cross-service `firestore.get()`/`firestore.exists()` functions to verify
business ownership directly (exact syntax matching Firebase's own official
example: `firestore.get(/databases/(default)/documents/businesses/$(id))`).
Implemented, then tested against the real Firestore + Storage emulators —
it consistently failed at runtime (`"Null value error"`) despite the
syntax being verified correct against Firebase's docs. Per this chunk's own
instruction ("where Storage rules cannot safely verify Firestore ownership
... without excessive complexity, use ... documented conservative
restrictions"), business-asset write paths (`logo`, `cover`, event/special
images, verification documents) fall back to **admin-only writes** until a
trusted Cloud Function upload flow exists. Reads remain open to any
signed-in user. See `DATA_MODEL.md` §10 and `SECURITY.md` §6 for the full
writeup, and revisit if a future Firebase CLI/emulator release fixes the
underlying cross-service behavior.

## Bugs found by actually running the rules tests (not just review)

1. **`hasRole()` unsafe custom-claim access** — `request.auth.token[role]
   == true` (bracket notation) throws when the claim key is entirely
   absent (the normal case for a non-admin/non-moderator user) instead of
   returning `false`. Every `isAdmin()`/`isModerator()` check for an
   ordinary user was at risk. Fixed with `.get(role, false)` in both
   `firestore.rules` and `storage.rules`.
2. **Missing-field evaluation errors on create** — `request.resource.data
   .endAt == null` (events) and `.originalPrice`/`.offerPrice == null`
   (specials) threw when a payload simply omitted the key. Fixed with
   `.get(field, null)` throughout create-time optional-field checks.
3. **`savedItems` couldn't be re-saved** — `allow update: if false` blocked
   the second `.set()` on an already-existing deterministic-ID document,
   since Firestore rules evaluate `.set()` on an existing doc as an
   `update`, not a `create`, regardless of client SDK method name. Fixed by
   allowing `update` under the same validation as `create` for this
   specifically-idempotent collection.
4. A rules-test-suite-level issue (not a rules bug): running all 13 rules
   test files concurrently (Jest's default parallelism) raced the Storage
   emulator's per-project ruleset compile step. Fixed by setting
   `maxWorkers: 1` in `jest.rules.config.js` — each test file creates its
   own rules-test environment/project ID, so serializing was simpler and
   more robust than trying to share one environment across files.

## Chunk 3 verification (commands run, this environment)

```text
cd functions
npm run lint                                -> 0 problems
npm run build                               -> success
npm test                                    -> 7/7 passed (unchanged from Chunk 2)
npm run test:rules (real Firestore+Storage
   emulators, maxWorkers: 1)                -> 116/116 passed, 13/13 suites

node functions/scripts/seed-emulator-data.js
   (against real Firestore emulator)        -> seeded 2 users, 2 public
   profiles, 1 private profile, 2 businesses, 3 events, 2 specials, 1 Buzz
   channel + 1 message, 1 trip + 2 items, 2 entitlements, 1 appConfig doc —
   verified by reading every collection back (counts + spot-checked nested
   subcollections + geohash cross-check) in the same emulator session
node functions/scripts/seed-emulator-data.js
   (FIRESTORE_EMULATOR_HOST unset)          -> refuses with a clear error,
   exit code 1 (production guard confirmed)

node --experimental-strip-types \
   scripts/migrate-firestore.ts             -> tested all 4 argument
   combinations (no args / --project only / --project --confirm /
   --project --dry-run) — guardrails behave exactly as designed

./gradlew test lint assembleDebug           -> BUILD SUCCESSFUL, 105
   actionable tasks (26 executed, 1 cached, 78 up-to-date)
```

**Android**: 148/148 unit tests passed (0 failures) — 40 carried over from
Chunks 1–2 plus 108 new this chunk (23 geohash/distance + 14 error-mapper +
71 entity-mapper tests across 18 entities). Lint: 0 errors, 47 warnings —
verified all 47 touch either pre-existing Chunk 1 files or are date-
sensitive `GradleDependency`/`NewerVersionAvailable`/
`AndroidGradlePluginVersion` freshness checks; **zero warnings touch any
Chunk 3 file** (checked directly against the lint XML report). `assembleDebug`
produced `app/build/outputs/apk/debug/app-debug.apk` (34.2 MB).

**Functions**: lint/build/test all clean; 116/116 rules tests passed
against the real Firestore + Storage emulators (not a simulated engine).

## Firebase Emulator Suite ports

(Matches `firebase.json`; the Android emulator host is `10.0.2.2`, never `localhost` — see `FIREBASE_SETUP.md`.)

| Emulator | Port |
|---|---|
| Emulator UI | 4000 |
| Authentication | 9099 |
| Firestore | 8080 |
| Functions | 5001 |
| Storage | 9199 |
| Pub/Sub | 8085 |

## Chunk 2 summary

Verified in this environment (not just written and hoped) — see "Chunk 2
verification" below for the full command list:

- Firebase backend structure exists and is deploy-ready: `firebase.json`,
  deny-by-default `firestore.rules` / `storage.rules`,
  `firestore.indexes.json`, `.firebaserc.example`.
- `functions/` — Cloud Functions v2, TypeScript strict mode, ESLint 10 flat
  config, Jest — builds, lints, and passes 7/7 unit tests. A real
  `healthCheck` callable function was exercised end-to-end against the
  actual Functions emulator (not mocked) and returned the exact documented
  response shape.
- Firestore + Storage security rules tests (7/7) ran against the real
  Firestore/Storage emulators via `@firebase/rules-unit-testing`, confirming
  deny-by-default for both unauthenticated and authenticated callers.
- `scripts/` — all six Firebase scripts written, executable, and exercised
  individually during verification (`run-emulators.sh`'s import/export,
  `seed-emulator.sh`'s marker doc, `deploy-backend.sh`'s pipeline steps).
- Android `core/firebase/` — 15 new/updated Kotlin files, Hilt-wired,
  compiling clean on **both** debug and release variants, with a
  debug/release source-set split (`app/src/debug/`, `app/src/release/`) so
  the App Check debug provider class is never on a release build's
  classpath. 21 new unit tests, all passing, 0 failures.
- `./gradlew test lint assembleDebug` — BUILD SUCCESSFUL, 0 lint errors, 46
  warnings (identical count to Chunk 1's baseline — no new warnings from
  this chunk's code).
- `FIREBASE_SETUP.md` and `SECRETS.md` written.

## Chunk 2 — versions and pinning decisions (flagged for visibility)

| Component | Version | Notes |
|---|---|---|
| Functions Node.js runtime | **22** | Newest Firebase-supported GA runtime confirmed via `firebase.google.com/docs/functions/manage-functions` at verification time (20 is also GA, 18 deprecated). A secondary source claimed Node 24 GA; the official docs page didn't corroborate that, so 22 was used as the confidently-verified choice. Recorded in `functions/package.json` `engines`. |
| `firebase-functions` | **^7.3.0** | Latest at verification time. |
| `firebase-admin` | **^13.10.0**, not 14.x | `firebase-admin@14` is the npm `latest`; `firebase-functions-test@3.5.0`'s peer range only goes up to `^13.0.0`. This isn't just a stale peer range — actually forcing `firebase-admin@14.2.0` in (via an npm `overrides` alias, bypassing the peer check) and re-running the suite reproduced a real failure: `npm test` errored with `SyntaxError: Unexpected token 'export'` inside `node_modules/jose/dist/webapi/index.js`, pulled in transitively through 14.x's newer `jwks-rsa`/token-verifier chain — a pure-ESM package that ts-jest's CommonJS transform can't parse. Confirmed broken, not just unsupported; reverted and re-verified clean at 13.10.0 (7/7 unit tests, 7/7 rules tests, lint, build all pass again). |
| `typescript` | **~5.9.3**, not 7.0.2 | `typescript@7.0.2` is npm `latest` (a new native/Go-based compiler line); `typescript-eslint@8.65.0`'s peer range caps at `<6.1.0`. Verified by actually installing 7.0.2: `npm run lint` fails immediately with `typescript-eslint does not support TS 7.0` (a hard-coded rejection, not a warning), and separately `npm run build` fails with `TS5108: Option 'moduleResolution=node10' has been removed` — TS7 dropped that option outright and this project's `tsconfig.json` uses it. Both are real, current incompatibilities, not just an unupdated peer range. Reverted and re-verified clean at 5.9.3. |
| `eslint` | ^10.7.0 | Flat config (`eslint.config.js`), `typescript-eslint` 8.65.0. |
| `jest` / `ts-jest` | ^30.4.2 / ^29.4.11 | |
| `@firebase/rules-unit-testing` | ^5.0.1 | Requires `firebase` (client SDK) ^12.0.0 as a peer — added as a transitive devDependency automatically. |
| `firebase-tools` (CLI) | 15.24.0 | Installed locally for this environment's verification (see below), not committed to the repo. |
| Firestore/Storage emulator Java requirement | **JDK 21+** | `firebase-tools@15.24.0` refused to start the Firestore/Storage emulators under JDK 17 ("Java version before 21... unsupported") — this is a Firebase CLI requirement, separate from the JDK 17 the Android/Gradle toolchain needs. Both a portable JDK 17 (Android builds) and JDK 21 (Firebase emulators) were used in this environment; either JDK works for a real Firebase CLI install as long as it's 21+. |

### This environment's toolchain (verification only, not committed)

No system Node.js, npm, Firebase CLI, or JDK 21 was preinstalled (only JDK 8
and, from Chunk 1, an Android SDK + Gradle 8.13 cache). To actually run and
verify the Functions project and the emulator suite — not just hand-write
them — a portable Node.js 22.23.1, a portable Temurin JDK 17.0.19 (Android),
a portable Temurin JDK 21.0.11 (Firebase emulators), and `firebase-tools`
15.24.0 were downloaded into a gitignored `.tools/` scratch directory for
this session. None of this is required for a real contributor — see
`FIREBASE_SETUP.md` for the actual one-time setup a new machine needs
(Node.js 22, `npm install -g firebase-tools`, a JDK 21+ for emulators).

## Chunk 2 verification (commands run, this environment)

```text
cd functions
npm install                                 -> 611 packages, 11 moderate audit
                                                advisories (transitive, none in
                                                direct deps used by our code)
npm run lint                                -> 0 problems
npm run build                               -> success (functions/lib/)
npm test                                     -> 7/7 passed (healthCheck)
npm run test:rules (real Firestore+Storage
   emulators via firebase emulators:exec)   -> 7/7 passed (deny-by-default)

firebase emulators:exec --only functions \
  <curl the healthCheck callable>           -> {"result":{"ok":true,
   "service":"localbuzz-backend","environment":"development",
   "version":"0.1.0","serverTime":"2026-07-20T19:26:05.684Z"}}

./gradlew :app:compileDebugKotlin           -> BUILD SUCCESSFUL
./gradlew :app:compileReleaseKotlin         -> BUILD SUCCESSFUL (after fixing
                                                the App Check debug-provider
                                                classpath issue below)
./gradlew test                             -> BUILD SUCCESSFUL, 40/40 unit
                                                tests passed (19 new Firebase
                                                tests + 21 carried over from
                                                Chunk 1), 0 failures
./gradlew lint                             -> BUILD SUCCESSFUL, 0 errors,
                                                46 warnings (same count as
                                                Chunk 1 — no new warnings)
./gradlew assembleDebug                    -> BUILD SUCCESSFUL, APK produced
./gradlew test lint assembleDebug           -> BUILD SUCCESSFUL, 105 actionable
                                                tasks (matches Chunk 1's count)
```

Issue found and fixed by actually compiling, not just by review:

1. `FirebaseInitializer.installAppCheckProvider()` originally branched on
   `BuildConfig.DEBUG` to pick `DebugAppCheckProviderFactory` vs.
   `PlayIntegrityAppCheckProviderFactory` directly. `firebase-appcheck-debug`
   is a `debugImplementation`-only dependency (`app/build.gradle.kts`), so
   `DebugAppCheckProviderFactory` isn't on the **release** compile classpath
   at all — `:app:compileReleaseKotlin` failed with `Unresolved reference`.
   Fixed by moving the provider selection into a same-signature top-level
   function implemented once in `app/src/debug/.../AppCheckProviderInstaller.kt`
   and once in `app/src/release/.../AppCheckProviderInstaller.kt` — ordinary
   Android build-variant source-set separation (not Kotlin Multiplatform
   `expect`/`actual`), so each variant only ever sees its own provider class.
2. `FirebaseFunctionsException`'s 3-arg constructor is `internal` to the
   Firebase SDK module — Kotlin enforces that at the source level only, so
   `FirebaseHealthRepositoryImplTest` constructs real instances via
   reflection (`getDeclaredConstructor(...).apply { isAccessible = true }`)
   to test `mapCallableFailure` against every `FirebaseFunctionsException.Code`.
3. Four test files each declared their own `private class FakeFirebaseAvailability`
   — Kotlin's top-level `private` only restricts *source-level* access, not
   the underlying JVM class name, so four same-named classes in the same
   package collided as a genuine `Redeclaration` error. Fixed by extracting
   one shared, non-private `FakeFirebaseAvailability` test fixture.
4. `tsconfig.eslint.json` (used so ESLint's typed linting covers `test/`
   too, since the main build's `tsconfig.json` deliberately excludes it)
   inherited the base config's `"exclude": [..., "test"]` via `extends`
   without overriding it — silently dropping `test/**/*.ts` from ESLint's
   typed-linting file set until `exclude` was redeclared without `"test"`.

## Chunk 1 completed work

- [x] Gradle Kotlin DSL project with a version catalog (`gradle/libs.versions.toml`)
- [x] Application module (`com.localbuzz.app`) targeting compileSdk/targetSdk
      36, minSdk 26
- [x] `LocalBuzzApplication` (`@HiltAndroidApp`), `MainActivity`
      (`@AndroidEntryPoint`, single-activity, Compose root, system splash
      screen API configured)
- [x] Complete design system: brand colors, light/dark/optional-dynamic
      Material 3 theme, typography scale, shape scale, spacing scale,
      edge-to-edge
- [x] 13 reusable Compose components (topbar, primary/secondary buttons, text
      field, loading screen, skeleton card, empty state, error state,
      confirmation dialog, async image card, filter chip row, section header,
      offline banner) — each with a `@Preview`
- [x] Centralized, typed navigation (Navigation Compose 2.8+ type-safe routes
      via kotlinx.serialization) — no raw route strings in feature code
- [x] Full navigation graphs: Splash, Authentication (Welcome/SignIn/
      CreateAccount/VerifyEmail/ResetPassword), Onboarding (7 steps + shared
      progress indicator), Main (5-destination bottom nav + business/
      subscription/saved/debug push destinations) — every button wired to a
      real destination, no dead controls, no blank pages
- [x] `AppStartStateRepository` abstraction driving Splash's destination
      decision, with a debug-only override (BuildConfig default, local.properties
      override, or in-app Debug info screen) — designed as the seam Chunk 2's
      real Firebase Auth check replaces
- [x] `FirebaseAvailability` abstraction — reports configured/initialized
      state without ever throwing; app compiles and runs with no
      `google-services.json` present
- [x] `EntitlementRepository` / `SubscriptionManager` interfaces with honest
      no-op implementations (billing always reports "not configured", no fake
      Pro state, no RevenueCat key)
- [x] `LocationProvider` interface with a placeholder implementation
      (always "unavailable"); no location permission requested yet
- [x] Debug-only app-start override + Debug info diagnostics screen
      (app version, build type, application ID, Android SDK info,
      google-services.json presence, Firebase init status, RevenueCat config
      status, current app-start override, emulator best-guess) — compiled out
      of release builds via `BuildConfig.IS_DEBUG_MENU_ENABLED`
- [x] Unit tests: route/destination mapping, app-start state resolution,
      entitlement/billing no-op behavior, Firebase-availability config logic,
      Home/Onboarding UI-state logic
- [x] Compose UI tests (instrumented): Splash renders, bottom nav shows 5
      items + tab switching, Account → My Businesses/Subscription navigation,
      Auth placeholder navigation, Onboarding Continue/Back navigation —
      written and ready to run, **not executed** in this environment (see
      Manual blockers)
- [x] `scripts/doctor.sh`, `scripts/build-debug.sh` (executable)
- [x] `README.md`, `SETUP.md`, this file

## Versions chosen (and why)

| Component | Version | Notes |
|---|---|---|
| Kotlin | **2.3.10** | See "AGP/Kotlin version decision" below — bumped up from an initial 2.1.20 pick after discovering a real metadata-version conflict with Firebase's compiled artifacts during verification. |
| Android Gradle Plugin | **8.13.0** | Deliberately not AGP 9.x — see decision note below. |
| Gradle | **8.13** | Matches AGP 8.13's tested baseline. |
| KSP | **2.3.10** | KSP now versions in lockstep with Kotlin (no separate suffix) as of the 2.3.x line; no 2.4.x KSP exists yet, which is part of why Kotlin was pinned to 2.3.10 rather than the newer 2.4.0. |
| Compose BOM | **2025.12.00** | Recent, confirmed-real BOM; production Compose ~1.9.x generation. |
| Hilt | **2.57.1** | Paired with KSP (not kapt, which AGP 9.x would reject outright and which is slower even under AGP 8.x). Bumped from 2.56.1 mid-verification — see below. |
| kotlin-metadata-jvm | 2.3.10 | Explicit `annotationProcessor` dependency, matching the Kotlin version — see below. |
| Navigation Compose | **2.8.9** | Type-safe routes via kotlinx.serialization. |
| kotlinx.serialization | 1.7.3 | |
| kotlinx.coroutines | 1.9.0 | |
| Coil | 3.5.0 (`io.coil-kt.coil3`) | Coil 3 multiplatform artifact group. |
| Firebase BoM | **34.16.0** | Current at verification time. **Artifact names use no `-ktx` suffix** — Firebase merged the Kotlin extensions into the base artifacts a while back; declaring e.g. `firebase-auth-ktx` against this BOM fails dependency resolution outright (hit and fixed during verification). |
| RevenueCat (`purchases-android`) | 9.1.0 | Play Billing Library 8 generation. |
| compileSdk / targetSdk | **36** (Android 16) | Matches Google Play's current target-API requirement. |
| minSdk | **26** (Android 8.0) | Broad device coverage while allowing modern Compose/Credential Manager APIs; unchanged from the Chunk 0 planning decision. |
| JVM target | 11 | AGP 8.x default; the build **tool** (Gradle/AGP/Kotlin compiler) requires JDK 17+ to run, which is a separate requirement from the code's own JVM target. |

### AGP 9.x vs 8.13 decision (flagged for visibility)

AGP 9.0 shipped in April 2026 with substantial breaking changes (Kotlin
support built into AGP directly instead of via a separate plugin, removal of
legacy `BaseExtension`/`AppExtension` DSL types, `kapt` incompatibility,
`targetSdk` defaulting differently) that are recent enough that reliable,
detailed guidance on the new DSL wasn't available with confidence, and this
chunk's explicit deliverable is **a compiling foundation** — a build system
choice that raises correctness risk was the wrong tradeoff here. AGP 8.13.0
(the last 8.x release, from September 2025) is still a fully supported,
well-documented stable line, supports the same compileSdk 36/API 36.1, and
is what actually got verified end-to-end in this chunk. Revisit AGP 9.x in a
later chunk once it can be verified properly (e.g., in CI with a disposable
environment) rather than adopted sight-unseen.

### Kotlin 2.1.20 → 2.3.10 (mid-verification correction)

The first real build attempt failed with `Internal compiler error` caused by
`kotlin-stdlib` resolving to `2.4.0` transitively (pulled in by a newer
Firebase artifact) while the project's own Kotlin compiler was pinned to
2.1.20 — a 2.1 compiler cannot read metadata written by a 2.3/2.4 compiler.
Since no KSP release exists yet for Kotlin 2.4.0 (KSP tops out at 2.3.10 at
verification time), the fix was to bump to **Kotlin 2.3.10** (satisfies
Firebase's minimum declared metadata version of 2.3.0) and add a
`resolutionStrategy.force(...)` in `app/build.gradle.kts` pinning the
`kotlin-stdlib` family to that same version, so no transitive dependency can
silently pull in a newer, KSP-incompatible stdlib. This is exactly the kind
of version-interaction risk flagged when the AGP 9.x decision was made above
— it reinforces treating "newest" as "newest that has been shown to actually
interoperate," not "newest number available."

### Hilt 2.56.1 → 2.57.1 (second mid-verification correction)

Once Kotlin compilation itself succeeded, Hilt's own aggregating annotation
processor step (`hiltJavaCompileDebug`/`Release`, a plain **javac**
annotation-processing pass separate from the KSP-based per-module Dagger
processing) failed with `Provided Metadata instance has version 2.3.0, while
maximum supported version is 2.2.0` — Hilt 2.56.1 bundles a `kotlin-metadata-
jvm` reader too old to parse Kotlin 2.3.10's `@Metadata` format. Dagger/Hilt
2.57 unshaded that dependency specifically so consumers aren't stuck waiting
for a Dagger release every time Kotlin ships a new metadata version, so the
fix was to bump Hilt to **2.57.1** and add an explicit, current
`org.jetbrains.kotlin:kotlin-metadata-jvm:2.3.10` to the `annotationProcessor`
/ `testAnnotationProcessor` / `androidTestAnnotationProcessor` configurations
in `app/build.gradle.kts`.

## Project structure

See `README.md` for the full annotated tree. Summary: `core/` (common,
designsystem, model, navigation, location, firebase, billing), `data/repository/`,
`feature/{splash,auth,onboarding,home,explore,details,saved,buzz,trips,business,subscription,account,debug}`,
plus `di/` for Hilt modules. `domain/` and `data/datasource|mapper` are
intentionally not populated yet — no real Firestore-backed domain model
exists until the Firestore schema chunk (Phase 3), and inventing one now
would mean modeling business entities this chunk has no actual use for.

## Commands run (this environment)

No system-wide Android tooling was preinstalled (only JDK 8, no Android SDK,
no Gradle). To actually verify the project — not just hand-write it and hope
— a JDK 17 (Eclipse Temurin 17.0.19+10), Android SDK cmdline-tools
(platform-tools, platform android-36, build-tools 36.0.0), and Gradle 8.13
were downloaded into a scratch tools directory for this session, and the
project's own `gradlew`/`gradle/wrapper/gradle-wrapper.jar` were generated
from that real Gradle distribution (not hand-written boilerplate).

```text
./gradlew help                              -> BUILD SUCCESSFUL
./gradlew :app:compileDebugKotlin           -> BUILD SUCCESSFUL (after fixing
                                                issues 1-4 below)
./gradlew :app:hiltJavaCompileDebug \
          :app:hiltJavaCompileRelease       -> BUILD SUCCESSFUL (after fixing
                                                issue 6 below)
./gradlew clean                             -> BUILD SUCCESSFUL (after
                                                stopping stale Kotlin/Gradle
                                                daemon processes holding a
                                                Windows file lock on app/build)
./gradlew test lint assembleDebug           -> BUILD SUCCESSFUL (after fixing
                                                issues 7-8 below)
```

Issues found and fixed **by actually compiling and testing**, not just by review:

1. `com.google.firebase:firebase-auth-ktx` (and 5 sibling `-ktx` artifacts)
   don't exist against Firebase BoM 34.x — renamed to the non-`-ktx`
   artifact names in `gradle/libs.versions.toml` and `app/build.gradle.kts`.
2. `kotlin-stdlib` metadata-version conflict (2.1.20 compiler vs. a
   transitively-resolved 2.4.0 stdlib) — bumped Kotlin/KSP to 2.3.10 and
   forced the stdlib version (see decision note above).
3. `kotlinOptions { jvmTarget = "11" }` is a hard error under Kotlin Gradle
   Plugin 2.3.10 (fully removed, not just deprecated) — migrated to the
   `kotlin { compilerOptions { jvmTarget.set(...) } }` DSL.
4. Five genuine Kotlin compile errors across ~110 source files: two missing
   `import androidx.compose.runtime.getValue` (Compose `by` state delegation),
   one missing `import ...typography.localBuzzTypography` in `Theme.kt`, one
   stray/bogus `import androidx.compose.foundation.layout.weight` (member
   extension functions on `ColumnScope`/`RowScope` aren't top-level imports),
   and one dropped closing brace in `MainScreen.kt` from an earlier edit.
5. Six deprecation warnings cleaned up post-green-build: non-AutoMirrored
   icons (`Chat`, `DirectionsWalk`, `Send`, `Sort`) → `Icons.AutoMirrored.*`,
   `TabRow` → `PrimaryTabRow`, and `@StringRes`/`@ApplicationContext`
   constructor-parameter annotations retargeted with `@param:` ahead of a
   future Kotlin default-target change.
6. Hilt's aggregating javac step rejected Kotlin 2.3.10's `@Metadata` format
   — bumped Hilt 2.56.1 → 2.57.1 and added an explicit `kotlin-metadata-jvm`
   annotation-processor dependency (see decision note above).
7. `FirebaseAvailabilityTest` (the one Robolectric test) failed with
   `DefaultSdkPicker` `IllegalArgumentException` — Robolectric 4.14.1's
   bundled `android-all` jars don't yet include compileSdk 36 (Android 16).
   Fixed with `@Config(sdk = [34])` on the test class, which only pins
   Robolectric's simulated framework — it doesn't touch the app's real
   compileSdk/targetSdk.
8. `./gradlew lint` failed on one real error: our own `local.properties`
   (`sdk.dir=C:/Users/...`) didn't escape the Windows drive-letter colon per
   the Java `.properties` file spec (lint rule `PropertyEscape`). Fixed by
   escaping it (`sdk.dir=C\:/Users/...`); also moved `desugar_jdk_libs` into
   the version catalog to clear a `UseTomlInstead` warning.
9. Also hit (unblocked, not a code issue): two long-running Kotlin/Gradle
   compiler daemon processes from earlier verification runs held a Windows
   file lock on `app/build`, making `./gradlew clean` fail with `Unable to
   delete directory`. Resolved with `./gradlew --stop` plus terminating the
   stray `java.exe` processes before re-running clean.

## Build status

**`./gradlew test lint assembleDebug` — BUILD SUCCESSFUL** (105 actionable
tasks; 100 executed, 5 from cache). Verified end-to-end in this environment,
not just reviewed.

## Test status

**Unit tests: 21/21 passing, 0 failures.** Covers route/destination mapping,
app-start state resolution, entitlement/billing no-op behavior,
Firebase-availability config logic, and Home/Onboarding UI-state logic —
across both the `debug` and `release` build type unit test variants.

**Lint: 0 errors, 46 warnings** (all pre-existing-pattern warnings — e.g.
missing monochrome launcher icon variant, a couple of `TODO`-style
"consider X" suggestions — none block the build; see
`app/build/reports/lint-results-debug.html` for the full list if picking any
off is wanted later).

Compose instrumented UI tests: written (Splash render, 5-item bottom nav +
tab switching, Account → My Businesses/Subscription, Auth placeholder nav,
Onboarding Continue/Back) but **not executed** — this environment has no
Android emulator/device attached (only a downloaded SDK, no AVD system image
or hardware acceleration set up). Running them requires either a real device
over `adb`, or provisioning an emulator (system image + `emulator` package +
hardware acceleration), which was out of scope for what this chunk could
verify headlessly.

## APK path

**`app/build/outputs/apk/debug/app-debug.apk`** (34.2 MB) — produced and
verified present after `assembleDebug`, re-verified in Chunk 3.

## Manual blockers

- **Compose instrumented UI tests are unexecuted** (see Test status). To run
  them: `./gradlew connectedDebugAndroidTest` against a real device or a
  provisioned emulator (API 26+).
- **No real Firebase project connected** — `app/google-services.json` does
  not exist in this repo by design (see `FIREBASE_SETUP.md`). Everything in
  Chunks 2–3 was verified against the Firebase Emulator Suite and plain
  Kotlin/TypeScript unit tests; no live Firebase project was created or
  tested, and no Android repository call was exercised through a running
  Android app/emulator (no AVD available in this environment — same
  limitation noted in Chunks 1–2).
- Anticipated for later chunks:
  - Google Play Console account (Play Billing / publishing)
  - RevenueCat account + project setup
  - Stripe account (only if/when web-originated subscriptions are built)
  - Gemini API access via Firebase (Vertex AI in Firebase or equivalent)
  - App Check Console registration + debug token + enforcement rollout (see
    `FIREBASE_SETUP.md` §7 — code is prepared, Console registration and the
    enforcement-on decision are still open)
  - A trusted Cloud Function upload flow to replace the admin-only interim
    restriction on business-asset Storage writes (see "Known deviation" above)

## Known issues

- None blocking. AGP 9.x migration is a deliberate, documented deferral (see
  decision note above), not an oversight.
- App Check is installed/configured in code for both build variants but
  **not yet registered in any real Firebase Console project** — there is no
  real project to register it in yet. Tracked as an open task for whoever
  connects the first real Firebase project (see `FIREBASE_SETUP.md` §7).
- `healthCheck` was verified against the real Functions emulator, not a
  deployed Cloud Function — no Blaze-plan project exists yet to deploy to.
- Business-asset Storage writes are admin-only pending a trusted Cloud
  Function upload flow — see "Known deviation" above.
- No moderator/admin tooling or Cloud Functions exist yet to actually grant
  the `admin`/`moderator` custom claims `firestore.rules`/`storage.rules`
  check for — those claims must be set manually via the Admin SDK/Console
  until a trusted Function exists.
- `ReportStatus`'s value set (`pending`, `in_review`, `resolved`,
  `dismissed`) is a first-pass working set not given explicit values in
  this chunk's spec — may need extending once moderator tooling exists.

## Important architecture decisions carried over from Chunk 0

(unchanged — see prior revisions of this file / git history for the full
Chunk 0 list: Kotlin+Compose only, Firebase-only backend, RevenueCat as
entitlement authority, Gemini server-side only, claim-based roles, GeoPoint+
geohash geo model, 5-destination bottom nav with Business reached via
Account, partial Buzz Pro-gating, mandatory-Location-only onboarding.)

New for Chunk 1:

11. **AGP 8.13 over AGP 9.x** for this chunk — see decision note above.
    Revisit once AGP 9.x can be verified in a real (not headless-sandbox)
    environment.
12. **Kotlin 2.3.10 over the initially-planned 2.1.20**, and **Hilt 2.57.1
    over 2.56.1** — both corrected after real build failures exposed
    metadata-version conflicts; see decision notes above.
13. **`AppStartStateRepository` is the only seam** Splash depends on for
    routing — Chunk 2's Firebase Auth implementation replaces its internals
    without touching any Compose UI code.
14. **Static placeholder screens skip ViewModel/UiState/UiAction files**
    (e.g. `WelcomeScreen`, `VerifyEmailScreen`, business Create Event/Special
    forms) rather than adding empty ceremony; screens with real state
    (forms, toggles, tabs) get the full MVVM file set.
15. **Robolectric pinned to `@Config(sdk = [34])`** for the one Robolectric
    test, since Robolectric 4.14.1 doesn't ship `android-all` jars for
    compileSdk 36 yet — revisit (remove the pin) once a Robolectric release
    adds API 36 support.

New for Chunk 2:

16. **`firebase-admin` pinned to 13.10.0, `typescript` pinned to ~5.9.3** —
    both are one major version behind npm's `latest` specifically because
    `firebase-functions-test` and `typescript-eslint` don't support the
    newer major yet; see the Chunk 2 versions table above. Revisit both once
    their respective peer ranges catch up.
17. **App Check provider selection lives in `app/src/debug/` /
    `app/src/release/`**, not a `BuildConfig.DEBUG` branch inside shared
    code — `firebase-appcheck-debug` is a debug-only Gradle dependency, so
    the debug provider class must not be reachable from release-compiled
    code at all, not just unreachable at runtime.
18. **`FirebaseModule` is a separate Hilt module from `AppModule`** — every
    Firebase-service accessor and Firebase-backed binding lives there now;
    `AppModule` stays generic/non-Firebase-specific.
19. **Every Firebase SDK accessor is injected as `dagger.Lazy<T>`, never the
    concrete type directly** — this is what lets `FirebaseHealthRepositoryImpl`,
    `DefaultAnalyticsLogger`, `DefaultCrashReporter`, and
    `DefaultRemoteConfigRepository` check `FirebaseAvailability.isConfigured`
    *before* ever constructing the underlying Firebase SDK singleton, so a
    missing `google-services.json` never throws from a `FirebaseXyz.getInstance()`
    call buried inside a DI graph.

New for Chunk 3:

20. **`EntitlementMirrorRepository`, not `EntitlementRepository`** — the
    spec's literal repository-interface list names it `EntitlementRepository`,
    but that name is already taken by `core.billing.EntitlementRepository`
    (Chunk 1's no-op "is Pro active" interface). Renamed to avoid the
    collision; a future chunk backs the Chunk 1 interface with this one.
    Same reasoning applies to Chunk 2's `FcmTokenRepository` (device-token
    getter), renamed to `FcmDeviceTokenProvider` at the time, freeing the
    name for this chunk's real Firestore-backed `FcmTokenRepository`.
21. **Storage business-asset ownership verification is admin-only, not
    cross-service Firestore lookups** — see "Known deviation" above. A
    deliberate, tested, documented fallback, not an oversight.
22. **`domain/model` never imports a Firestore type** (`GeoPoint`,
    `Timestamp`) — only `data/dto` and `data/mapper` touch those; `domain`
    uses `GeoLocation`/`java.time.Instant`/`java.time.LocalDate` instead.
    Keeps the domain layer swappable/testable independent of Firebase.
23. **Every DTO uses `@JvmOverloads constructor` + `var` properties**, not
    idiomatic immutable `val` data classes — required for Firestore's
    reflection-based POJO mapping (`toObject()`), which needs a real
    zero-arg Java constructor and bean-style getter/setter pairs. The
    immutable, testable domain model lives one layer up instead.
24. **Firestore rules use `.get(field, default)`, never direct property
    access, for any field that might be absent from a request payload** —
    codified after finding real bugs this way (see "Bugs found" above);
    applied consistently even where the current Kotlin write path always
    includes the key, since rules are the actual enforcement boundary
    against any client, not just this repo's own code.
25. **`GeoQueryExecutor`'s 3×3-neighborhood approach over GeoFire's bit-
    merged ranges** — simpler to implement and verify correctly, still
    produces a correct (if not range-count-optimal) result set. Documented
    as a deliberate simplification in `Geohash.kt`'s doc comment.

## Phase list (overall project roadmap)

- [x] **Phase 0** — Planning
- [x] **Phase 1** — Native Android foundation
- [x] **Phase 2** — Firebase project and emulator setup
- [x] **Phase 3** — Firestore schema and security rules (this chunk)
- [ ] **Phase 4** — Authentication and onboarding
- [ ] **Phase 5** — Home discovery feed
- [ ] **Phase 6** — Details and saved items
- [ ] **Phase 7** — Explore and map search
- [ ] **Phase 8** — Business management
- [ ] **Phase 9** — Buzz chat and moderation
- [ ] **Phase 10** — Trip planner
- [ ] **Phase 11** — Gemini event discovery
- [ ] **Phase 12** — Gemini itinerary optimization
- [ ] **Phase 13** — RevenueCat Android subscriptions
- [ ] **Phase 14** — Stripe and RevenueCat Web integration
- [ ] **Phase 15** — Notifications and account settings
- [ ] **Phase 16** — Admin and analytics
- [ ] **Phase 17** — Release hardening

## Next chunk handoff

NEXT_CHUNK_HANDOFF:
"Chunk 4: implement Firebase Authentication, Google Sign-In, email
verification, password reset, profile creation, profile-image upload,
app-start routing, and the complete onboarding and location-permission
experience."
