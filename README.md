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

## Current implemented scope (Chunk 6 — Detail screens, saved items, and engagement analytics)

Chunk 1 delivered the native Android foundation, Chunk 2 the Firebase
project/emulator scaffolding, Chunk 3 the complete Firestore data model,
Chunk 4 real Firebase Authentication and onboarding, Chunk 5 the real Home
discovery feed (see below for all four). Chunk 6 adds **real Event/Special/
Business detail screens, saved-item management, and protected engagement
analytics**, while still not implementing:

- Explore search, Business publishing UI, Buzz, Trips (Chunk 7+)
- Gemini integration
- RevenueCat / Stripe payments
- Real Android App Links (a shared LocalBuzz link opens correctly *inside*
  the app once tapped there, but there's no hosted domain/`assetlinks.json`
  yet to route an external tap into the app — see `DEEP_LINKS.md`)

What Chunk 6 **does** deliver — see [`DETAIL_SCREENS.md`](DETAIL_SCREENS.md),
[`DEEP_LINKS.md`](DEEP_LINKS.md), and
[`ENGAGEMENT_ANALYTICS.md`](ENGAGEMENT_ANALYTICS.md) for the full design
writeups:

- Real `EventDetailScreen`/`SpecialDetailScreen`/`BusinessDetailScreen`
  (replacing Chunk 5's temporary detail-shell placeholder) with per-entity
  availability states (cancelled/expired/unpublished events, expired/
  starts-soon specials, unavailable businesses), 4-state verification
  badges with a source-information card for externally-sourced events,
  cost/discount/coupon display, timezone-correct date/time formatting,
  distance/directions, and up-to-5-item similar-content rails
- Android action intents — share, save, directions, add-to-calendar
  (never requests the `WRITE_CALENDAR` permission), call, website, coupon
  copy — every outbound URL validated through a new `core.common.SafeUrl`
  guard first
- A real Saved Items screen (replacing the Chunk 1 placeholder): three
  independently sortable tabs (Events/Specials/Businesses), concurrent
  entity resolution, graceful "no longer available" handling for saved
  items that later become unreadable
- A standalone report flow (`report/{entityType}/{entityId}`)
- `firestore.rules`: cancelled/expired events and specials stay readable so
  saved items don't turn into permission errors (businesses excluded — a
  suspended/inactive business stays unreadable); a real gap found by
  writing a rules test — `reports`' create rule now pins
  `assignedModeratorUid`/`resolution` to `null` so a reporter can't
  pre-file their own report as already-triaged
- Deep links (`core/navigation/DeepLinks.kt`) registered on every detail
  route, internal resolution working today; real Android App Links not
  configured yet (see above)
- `recordEngagement` (Cloud Function) — the sole writer of `analyticsDaily`
  per-day engagement-aggregate counters, called fire-and-forget from every
  save/share/directions/etc. action; not deployed in this environment (see
  "Current limitations")
- 42 new unit tests and 27 new Firestore rules tests (2 new suites) — see
  `PROJECT_STATE.md` for exact counts

## Chunk 5 — Home discovery feed

What Chunk 5 delivers — see [`HOME_FEED.md`](HOME_FEED.md) for the full
design writeup:

- Real nearby events/specials/businesses queries (geohash-bounded radius
  search + exact Haversine distance filtering + a merged "answered from
  cache" flag for offline detection), a deterministic 6-factor ranking
  formula, and transparent sponsored-content placement (max 1 per 6
  organic, never shown to Pro users)
- A full location selector (current device location, city/ZIP search,
  manual entry, up to 5 recent locations, radius presets 5/10/25/50/custom,
  a distinct *active discovery location* vs. the onboarding-set *default*)
- Timezone-aware "Happening Today"/"This Weekend" sections, computed from
  each event's own timezone (or the active location's), never the bare
  device timezone
- Three reusable discovery cards (Event/Special/Business) covering every
  field/state/action in `APP_SPEC.md` — save/unsave (optimistic, rollback
  on failure), share (Android Sharesheet, plain-text summary), directions
  (safe map intent with a browser fallback), call/website (businesses),
  and a minimal report flow (reason + optional details)
- Offline/stale-data banners backed by Firestore's own cache metadata —
  never claims cached data is current
- Bounded, in-memory pagination over each refresh's already-fetched batch
  (no persistent cross-query cursor exists for a distance-sorted result
  set — see `HOME_FEED.md` §8 for why)
- 62 new unit tests (date-range/DST math, ranking, sponsored placement,
  distance/price formatters, business-hours calculation, the rewritten
  `HomeViewModel`) and 7 new Firestore rules tests — see `PROJECT_STATE.md`
  for exact counts

## Chunk 4 — Authentication and onboarding

What Chunk 4 delivers:

- Email/password registration, sign-in, email verification, and password
  reset (`AuthRepository` / `FirebaseAuthRepositoryImpl`), plus Google
  Sign-In via Android Credential Manager (`GoogleSignInController`,
  `GoogleSignInButton`) — see `AUTH_SETUP.md` for Console setup and what
  was/wasn't live-tested
- Trusted server-side account provisioning: the `provisionUserProfile`
  callable (idempotent, Admin SDK) is now the only writer of `users/{uid}`/
  `publicProfiles/{uid}` creation — `firestore.rules` denies client
  creation of both outright (see `SECURITY.md` §1.1)
- Real Firebase-driven app-start routing (`AuthAppStartStateRepository`)
  covering all 6 top-level states: Authentication, Verify Email, Onboarding,
  Main, Account Status (suspended/disabled), Deletion Pending
  (`AppStartDestination.kt`)
- The complete 8-step onboarding flow (Name/Photo, Location, Search Radius,
  Interests, Optional Details, Notifications, Review, Completion) with real
  Firestore writes, an atomic completion transaction
  (`UserRepository.completeOnboarding`), DataStore-backed draft persistence
  across app restarts, and real device/manual/search location resolution
  (`LocationRepository`, `AndroidGeocoderRepository`,
  `core/location/FusedLocationProvider.kt`)
- Profile image upload (Photo Picker → client-side JPEG compression →
  Firebase Storage, `FirebaseProfileImageRepositoryImpl`)
- A centralized `SessionCoordinator` for sign-out, used consistently by
  every "Sign out" action in the app
- Full test pass: Kotlin unit tests, an Auth-emulator-backed Functions
  integration test for `provisionUserProfile`, and updated Firestore/Storage
  rules tests reflecting the tightened `create` rules — see
  `PROJECT_STATE.md` for exact counts

## Chunk 3 — Firestore data model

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
    common/                     Dispatchers, UiText, ExternalIntents (share/
                                 directions/call/website/calendar/clipboard),
                                 SafeUrl (http/https-only outbound-link guard)
    designsystem/
      color/                    Color.kt — brand tokens
      component/                13 reusable Compose components
      icon/                     Bundled Material icon references
      theme/                    Theme, Shape, Dimens
      typography/               Typography.kt
    model/                      Cross-cutting UI models (Category)
    navigation/                 Typed routes, bottom-nav destinations, Main shell,
                                 DeepLinks (localbuzz.app URL shape, Chunk 6)
    location/                   Geohash, GeoDistance, GeoQuery support (radius search)
    firebase/                   Availability, Environment, Initializer, Module,
                                 HealthRepository(+Impl/+Response), RemoteConfig,
                                 AnalyticsLogger, CrashReporter, FCM placeholders
    billing/                    EntitlementRepository, SubscriptionManager
  domain/
    model/                      18 entities — UserAccount, Business, Event, Special,
                                 Trip/TripItem, BuzzChannel/Message, Report, Block...
                                 plus CachedValue<T> and EngagementActionType (Chunk 6)
    repository/                 19 repository interfaces (Firebase-agnostic;
                                 grown from Chunk 3's original 14 across
                                 Chunks 4/5/6), incl. EngagementRepository (Chunk 6)
    error/                      DomainError, DomainResult
  data/
    dto/                        Firestore POJOs (one per entity)
    mapper/                     DTO<->domain + create/update write-map builders
    datasource/firestore/       FirestorePaths, FirestoreFlow, GeoQueryExecutor,
                                 FirestoreRepositorySupport, FirebaseErrorMapper
    repository/                 AppStartStateRepository + 14 Firebase repository impls
  feature/
    splash/  auth/  onboarding/  explore/  buzz/  trips/
    business/     subscription/     account/  debug/
    home/                       Full discovery feed (Chunk 5) — HomeScreen,
                                 HomeViewModel, HomeLocationSheet, feed cards
                                 (component/), ranking/, format/, usecase/
    details/                    Event/Special/Business detail screens (Chunk 6)
                                 — event/, special/, business/, report/,
                                 shared component/ and format/
    saved/                      Real Saved Items screen (Chunk 6) — SavedScreen,
                                 SavedViewModel, sortable Event/Special/Business tabs
app/src/debug/  app/src/release/  Variant-specific App Check provider install
                                  (debug provider never on release's classpath)

functions/src/
  index.ts                       Thin re-export barrel only — no logic here
  config/                        environment.ts, firebaseAdmin.ts
  types/                         backendCollections.ts — server-only collection shapes
  functions/
    healthCheck.ts               Implemented Chunk 2
    provisionUserProfile.ts      Kept, unused (see Chunk 4/post-Chunk-4 notes)
    analytics/recordEngagement.ts  Sole writer of analyticsDaily (Chunk 6),
                                 not deployed (Spark plan — see ENGAGEMENT_ANALYTICS.md)
    auth/ gemini/ billing/ notifications/ moderation/ account/ maintenance/
                                 Empty placeholders for later chunks
  middleware/  services/  utils/  Empty placeholders for later chunks
functions/test/                  healthCheck.test.ts, rules/*.rules.test.ts (Emulator Suite,
                                  163 tests across Firestore + Storage, 16 suites)
scripts/migrate-firestore.ts     Migration framework placeholder (--project + --confirm required)
```

Each feature follows `FeatureScreen.kt` / `FeatureViewModel.kt` /
`FeatureUiState.kt` / `FeatureUiAction.kt` / `FeatureNavigation.kt` where the
screen has real state; purely static placeholder screens skip the
ViewModel/UiState/UiAction files rather than adding empty ceremony.

See [`DATA_MODEL.md`](DATA_MODEL.md) for the full collection tree, field
definitions (by reference to the Kotlin domain models), ownership/visibility
table, and index mapping; [`SECURITY.md`](SECURITY.md) for the authorization
model; [`HOME_FEED.md`](HOME_FEED.md) for the Home discovery feed's query
strategy, ranking formula, sponsored-content policy, and pagination design;
[`DETAIL_SCREENS.md`](DETAIL_SCREENS.md) for the Event/Special/Business
detail screens and saved-item management; [`DEEP_LINKS.md`](DEEP_LINKS.md)
for the `localbuzz.app` URL shape and what deep-link resolution does/doesn't
work today; [`ENGAGEMENT_ANALYTICS.md`](ENGAGEMENT_ANALYTICS.md) for the
`recordEngagement` protected-analytics design.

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

- No real Explore search, Business publishing UI, Buzz, Trips, payments, or
  AI features yet — those screens beyond navigation chrome remain honest,
  clearly-labeled placeholders.
- Real Android App Links are not configured — no hosted
  `https://localbuzz.app/.well-known/assetlinks.json`, no `autoVerify`
  intent filters, and `localbuzz.app` isn't a live domain yet. Deep links
  resolve correctly *inside* the app (`navDeepLink` pattern matching) but a
  shared link tapped outside the app opens a browser to a domain that
  doesn't resolve. See `DEEP_LINKS.md` §3.
- `recordEngagement` (protected engagement-analytics Cloud Function) is
  written, linted, built, and tested against the real Firestore emulator,
  but **not deployed** — this project runs on the Firebase Spark plan,
  which cannot host Cloud Functions at all (same constraint as
  `provisionUserProfile`). Every Android call site treats it as
  fire-and-forget and non-fatal, so it's a silent no-op in production until
  a future Blaze upgrade. See `ENGAGEMENT_ANALYTICS.md` §3.
- `SpecialDetailViewModel`/`BusinessDetailViewModel`/`SavedViewModel`/
  `EngagementRepositoryImpl` have no dedicated unit test file yet — only
  `EventDetailViewModel` does. See `PROJECT_STATE.md`'s Chunk 6 verification
  notes.
- Compose instrumented UI tests are written and included but require a
  connected Android device or emulator to execute, *and* this environment
  has a pre-existing `compileDebugAndroidTestKotlin` AAPT resource-linking
  failure (since Chunk 4) that blocks every instrumented test file from even
  compiling here — see `PROJECT_STATE.md` for the exact error and status.
- Business-asset Storage uploads (logo, cover, event/special images,
  verification documents) are admin-only for now — see `DATA_MODEL.md` §10
  for why and what replaces it.
- No moderator/admin tooling exists yet — `firestore.rules` correctly gates
  those collections to custom-claim holders, but nothing grants those claims
  from this repo (an Admin SDK / Console operation).
- `google-services.json` is not present in this repository (by design — see
  `FIREBASE_SETUP.md`); connect a real Firebase project to exercise anything
  beyond the emulator suite.
