# LocalBuzz

A native Android app for discovering local events, specials, and community
activity — built with Kotlin, Jetpack Compose, and Firebase.

## Product summary

LocalBuzz helps people find what's happening nearby right now (events,
specials, local businesses), chat about it with neighbors in **The Buzz**,
plan multi-day trips around it, and helps local businesses publish and
promote their own events and specials. Full product scope, screen
specifications, and backend architecture live in [`APP_SPEC.md`](APP_SPEC.md)
— that document is the durable source of truth; this README covers what's
actually implemented today.

## Current implemented scope (Chunk 3 — Firestore data model)

Chunk 1 delivered the native Android foundation, Chunk 2 the Firebase
project/emulator scaffolding (see below). Chunk 3 adds the **complete
Firestore data model** — collection-specific security rules, Kotlin domain
models/DTOs/mappers/repositories, geohash-based radius queries, and a
comprehensive rules-test suite — while still not implementing:

- Full feature screens (Home, Explore, Business dashboard, Buzz UI, Trips UI)
- Production authentication UI (Chunk 4)
- Gemini integration
- RevenueCat / Stripe payments
- Storage upload flows (no feature screen drives one yet)

What Chunk 3 **does** deliver:

- Every collection in `APP_SPEC.md` §6.2, modeled end-to-end: domain model
  → Firestore DTO → mapper → repository interface → Firebase implementation,
  for 18 entities across 14 repositories (see `domain/model/`,
  `data/dto/`, `data/mapper/`, `domain/repository/`, `data/repository/`)
- `core/location/Geohash.kt` + `GeoDistance.kt` — from-scratch geohash
  encode/decode, radius query bounds, Haversine distance, unit conversion,
  merge/dedupe helpers (23 unit tests)
- `data/datasource/firestore/GeoQueryExecutor.kt` — the full geohash-bounded
  query flow (bounds → concurrent queries → merge → exact-distance filter →
  sort), used by Business/Event/Special radius queries
- `domain/error/DomainError.kt` + `DomainResult.kt` — typed error model;
  every repository maps Firebase exceptions through `FirebaseErrorMapper.kt`,
  never leaking a raw exception to a caller
- Full collection-specific `firestore.rules` (deny-by-default fallback +
  per-collection rules with field allowlists, ownership checks, numeric/
  string/array bounds) and path-specific `storage.rules`, both verified
  against the real Emulator Suite: **116 rules tests**, not just written
  and reviewed
- `firestore.indexes.json` — 18 composite indexes, each mapped to the query
  it supports (see `DATA_MODEL.md` §8)
- `scripts/seed-emulator-data.js` — deterministic, clearly-labeled
  ("Sample"/"Demo") emulator-only dataset; refuses to run without
  `FIRESTORE_EMULATOR_HOST` set
- `scripts/migrate-firestore.ts` — migration framework placeholder with
  real safety guardrails (`--project` + `--confirm` required), verified to
  actually enforce them
- `DATA_MODEL.md` and `SECURITY.md` — the full collection tree, ownership/
  visibility table, denormalization decisions, and the authorization model

## Earlier chunks

- Root Firebase project config: `firebase.json` (Emulator Suite: Auth,
  Firestore, Functions, Storage, Pub/Sub, UI — see `PROJECT_STATE.md` for
  ports), deny-by-default `firestore.rules` / `storage.rules`,
  `firestore.indexes.json`, `.firebaserc.example`
- `functions/` — Cloud Functions v2, TypeScript, strict mode, ESLint, Jest —
  with a real `healthCheck` callable function, modular folder structure
  (`config/`, `functions/`, `middleware/`, `services/`, `utils/`, plus
  placeholder folders for auth/gemini/billing/notifications/moderation/
  account/maintenance), and a shared Admin SDK init module requiring no
  committed service-account credential
- `scripts/` — `firebase-login.sh`, `set-firebase-project.sh`,
  `firebase-init-project.sh`, `run-emulators.sh`, `deploy-backend.sh`,
  `seed-emulator.sh` — all executable, all safe to re-run
- Android `core/firebase/` — `FirebaseAvailability`/`FirebaseAvailabilityState`,
  `FirebaseEnvironment` (emulator host/ports), `FirebaseInitializer` (App
  Check provider install, Firestore offline persistence, emulator wiring),
  `FirebaseModule` (Hilt bindings), `FirebaseHealthRepository` (+ Impl,
  +Response) wired to a manual **Test Firebase Connection** button on the
  debug info screen, plus no-op-safe `AnalyticsLogger`, `CrashReporter`,
  `RemoteConfigRepository` (with local defaults), and FCM placeholders
  (`FcmDeviceTokenProvider`, `NotificationRouter`, `LocalBuzzMessagingService`)
- Debug/release App Check provider split (`app/src/debug` vs `app/src/release`)
  so the debug provider class isn't even on a release build's classpath
- `FIREBASE_SETUP.md` (exact manual Console steps) and `SECRETS.md`
  (what is/isn't a secret, and where real secrets belong)

Carried over from Chunk 1 (native Android foundation):

- Kotlin + Jetpack Compose + Material 3, single-activity architecture,
  Navigation Compose with centralized typed routes, Hilt DI, MVVM throughout
- A complete design system (color, typography, shape, spacing, light/dark/
  dynamic theming, edge-to-edge)
- 13 reusable, accessible Compose components (topbar, buttons, text field,
  loading/skeleton/empty/error states, confirmation dialog, async image card,
  filter chips, section header, offline banner)
- Full navigation shell: Splash → Authentication / Onboarding → Main
  (5-destination bottom nav), with every button wired to a real destination —
  no dead controls, no blank pages
- Polished placeholder screens for every §3–§7 area of `APP_SPEC.md`: Auth,
  Onboarding, Home, Explore, Buzz, Trips, Account, Business management,
  Subscription (LocalBuzz Pro), and a debug-only diagnostics screen
- Unit tests and Compose UI tests (see Testing below)

## Architecture summary

- **MVVM**: every feature screen with real state has a `ViewModel` exposing
  an immutable `StateFlow<UiState>` and a sealed `UiAction`; Composables never
  touch Firebase/RevenueCat/networking/databases directly — they go through
  repository/manager interfaces injected via Hilt.
- **Navigation**: centralized, typed routes in
  `core/navigation/AppRoutes.kt` (Navigation Compose 2.8+ type-safe routes
  backed by `kotlinx.serialization`). No raw route strings in feature code.
- **App start**: `data/repository/AppStartStateRepository` is the single seam
  Splash depends on to decide Auth vs. Onboarding vs. Main. Today it's driven
  by a debug-controllable default; Chunk 4 replaces its implementation with a
  real Firebase Auth + onboarding-completion check without touching Splash's
  UI code.
- **Data layer**: `domain/model` (Firebase-agnostic domain types — no
  `GeoPoint`/`Timestamp` ever crosses into this package), `data/dto` (Firestore
  POJOs, `@JvmOverloads` + `var` properties per Firestore's reflection-mapping
  requirements), `data/mapper` (DTO↔domain conversions + explicit create/
  update write-maps — never a whole-object blind write), `domain/repository` +
  `data/repository` (14 repositories, Firebase implementations only). See
  `DATA_MODEL.md`.
- **Firebase / RevenueCat readiness**: `core/firebase/FirebaseAvailability`
  and `core/billing/{EntitlementRepository,SubscriptionManager}` are the
  interfaces every later feature will depend on. The app never crashes when
  `google-services.json` is absent — see `core/firebase/FirebaseInitializer`,
  which no-ops entirely in that case and otherwise degrades to a safe
  `Unavailable` state rather than throwing. RevenueCat stays an honest no-op
  until the subscriptions chunk.
- **Firebase backend**: see [`FIREBASE_SETUP.md`](FIREBASE_SETUP.md) for the
  manual Console steps and [`SECRETS.md`](SECRETS.md) for secret handling.
  Local development uses the Firebase Emulator Suite
  (`./scripts/run-emulators.sh`) — no real Firebase project required.

## Project structure

```text
firebase.json  .firebaserc.example  firestore.rules  firestore.indexes.json  storage.rules
functions/                          Cloud Functions v2, TypeScript (see below)
scripts/                            Android + Firebase automation (doctor, build, emulators, deploy...)

app/src/main/java/com/localbuzz/app/
  LocalBuzzApplication.kt        @HiltAndroidApp, calls FirebaseInitializer.initialize()
  MainActivity.kt                Single activity, Compose root, splash screen API
  LocalBuzzApp.kt                Root NavHost (Splash -> Auth/Onboarding/Main)
  di/                            Hilt application-level modules
  core/
    common/                     Dispatchers, UiText
    designsystem/
      color/                    Color.kt — brand tokens
      component/                13 reusable Compose components
      icon/                     Bundled Material icon references
      theme/                    Theme, Shape, Dimens
      typography/               Typography.kt
    model/                      Cross-cutting UI models (Category)
    navigation/                 Typed routes, bottom-nav destinations, Main shell
    location/                   Geohash, GeoDistance, GeoQuery support (radius search)
    firebase/                   Availability, Environment, Initializer, Module,
                                 HealthRepository(+Impl/+Response), RemoteConfig,
                                 AnalyticsLogger, CrashReporter, FCM placeholders
    billing/                    EntitlementRepository, SubscriptionManager
  domain/
    model/                      18 entities — UserAccount, Business, Event, Special,
                                 Trip/TripItem, BuzzChannel/Message, Report, Block...
    repository/                 14 repository interfaces (Firebase-agnostic)
    error/                      DomainError, DomainResult
  data/
    dto/                        Firestore POJOs (one per entity)
    mapper/                     DTO<->domain + create/update write-map builders
    datasource/firestore/       FirestorePaths, FirestoreFlow, GeoQueryExecutor,
                                 FirestoreRepositorySupport, FirebaseErrorMapper
    repository/                 AppStartStateRepository + 14 Firebase repository impls
  feature/
    splash/  auth/  onboarding/  home/  explore/  details/  saved/
    buzz/    trips/  business/   subscription/     account/  debug/
app/src/debug/  app/src/release/  Variant-specific App Check provider install
                                  (debug provider never on release's classpath)

functions/src/
  index.ts                       Thin re-export barrel only — no logic here
  config/                        environment.ts, firebaseAdmin.ts
  types/                         backendCollections.ts — server-only collection shapes
  functions/
    healthCheck.ts               Implemented this chunk
    auth/ gemini/ billing/ notifications/ moderation/ account/ maintenance/
                                 Empty placeholders for later chunks
  middleware/  services/  utils/  Empty placeholders for later chunks
functions/test/                  healthCheck.test.ts, rules/*.rules.test.ts (Emulator Suite,
                                  116 tests across Firestore + Storage)
scripts/migrate-firestore.ts     Migration framework placeholder (--project + --confirm required)
```

Each feature follows `FeatureScreen.kt` / `FeatureViewModel.kt` /
`FeatureUiState.kt` / `FeatureUiAction.kt` / `FeatureNavigation.kt` where the
screen has real state; purely static placeholder screens skip the
ViewModel/UiState/UiAction files rather than adding empty ceremony.

See [`DATA_MODEL.md`](DATA_MODEL.md) for the full collection tree, field
definitions (by reference to the Kotlin domain models), ownership/visibility
table, and index mapping; [`SECURITY.md`](SECURITY.md) for the authorization
model.

## Basic build instructions

See [`SETUP.md`](SETUP.md) for the Android side and
[`FIREBASE_SETUP.md`](FIREBASE_SETUP.md) for the backend. Short version:

```bash
cp local.properties.example local.properties   # then set sdk.dir
./scripts/doctor.sh                             # check your toolchain
./scripts/build-debug.sh                        # test + lint + assembleDebug

cd functions && npm install && npm run lint && npm run build && npm test
cd ..
./scripts/run-emulators.sh                      # local Firebase backend, no real project needed
```

## Current limitations

- No real authentication UI, feature screens, payments, or AI features yet —
  every screen beyond navigation chrome is an honest, clearly-labeled
  placeholder, even though the data layer behind them now exists.
- Compose instrumented UI tests are written and included but require a
  connected Android device or emulator to execute — see `PROJECT_STATE.md`
  for this environment's exact verification status.
- Location permission is not requested yet; `LocationProvider` always
  reports "unavailable" until the location chunk. `Geohash`/`GeoDistance`
  utilities exist and are tested, but no feature screen calls them yet.
- Business-asset Storage uploads (logo, cover, event/special images,
  verification documents) are admin-only for now — see `DATA_MODEL.md` §10
  for why and what replaces it.
- No moderator/admin tooling exists yet — `firestore.rules` correctly gates
  those collections to custom-claim holders, but nothing grants those claims
  from this repo (an Admin SDK / Console operation).
- `google-services.json` is not present in this repository (by design — see
  `FIREBASE_SETUP.md`); connect a real Firebase project to exercise anything
  beyond the emulator suite.
