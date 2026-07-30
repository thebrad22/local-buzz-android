# LocalBuzz — iOS Chunk Steps

Step-by-step action list for every chunk in `IOS_BUILD_PLAN.md`. This is the
execution detail; `IOS_BUILD_PLAN.md` remains the authoritative source for
scope boundaries, the parity requirement, backend rules, and the chunk-log
handoff convention — read it first. Every chunk here follows the same shape:
**Read → Build → Verify → Log**, matching the per-chunk checklist already
defined there.

Conventions used below:
- "Read (mandatory)" = do this before writing any code; skipping it is how
  parity drifts.
- Steps are written as actions, not descriptions — each one is something to
  actually do, in order.
- File paths marked "confirm first" haven't been verified to exist yet in
  the Android tree at this depth; check with `Glob`/`ls` before assuming the
  path, since the Android app is still mid-build across concurrent chunks.

---

## Chunk 1 — Xcode project foundation

**Read (mandatory)**: `IOS_BUILD_PLAN.md` in full, `SETUP.md`, `FIREBASE_SETUP.md`,
`app/build.gradle.kts`, `MainScreen.kt`.

1. Confirm no Xcode project exists yet (`ls *.xcodeproj *.xcworkspace`).
2. Create the Xcode project: iOS App template, SwiftUI lifecycle, bundle ID
   `com.localbuzz.app`, deployment target iOS 16.
3. Set up folder structure mirroring Android's package layout conceptually:
   `App/`, `Core/DesignSystem/`, `Core/Navigation/`, `Data/`, `Domain/`,
   `Feature/<name>/` per bottom-nav destination.
4. Add Swift Package Manager dependencies: Firebase iOS SDK (Auth, Firestore,
   Functions, Storage, Messaging — trim to whatever `FIREBASE_SETUP.md`
   confirms Android actually uses), Google Sign-In iOS SDK, GoogleMaps SPM
   package, RevenueCat iOS SDK.
5. Register an iOS app in the existing Firebase project (Firebase Console or
   `firebase apps:create ios`), download `GoogleService-Info.plist`, add it
   to the Xcode project (not committed if `SECRETS.md` says Android's
   equivalent file is gitignored — match that convention).
6. Wire `FirebaseApp.configure()` in the app entry point.
7. Build the tab-bar shell: 5 tabs (Home, Explore, Buzz, Trips, Account) in
   the exact order/labels from `MainScreen.kt` and `APP_SPEC.md` §3.1, each
   tab a placeholder `Text("<Name>")` view for now — no real screens yet.
8. Set up a `NavigationStack` per tab (not a single global one) if that's
   what `MainScreen.kt`'s nav graph shape implies; otherwise match whatever
   single-vs-per-tab structure Android uses.
9. Add a `.swiftlint.yml` config (baseline rules, not stricter than what
   keeps this project's own code clean).
10. Add a fastlane or plain `xcodebuild` CI script stub (optional — only if
    the project will run this outside interactive Xcode later).

**Verify**: `xcodebuild -scheme LocalBuzz -destination 'generic/platform=iOS Simulator' build` succeeds clean. Launch in Simulator, confirm 5 tabs render and switch correctly.

**Log**: update `IOS_BUILD_PLAN.md` chunk log with pass/fail, `NEXT_CHUNK_HANDOFF:` pointing to Chunk 2.

---

## Chunk 2 — Design system & tokens

**Read (mandatory)**: `APP_SPEC.md` §1, every file under `core/designsystem/`
(`Color.kt`, `Type.kt`, `Shape.kt`, `AsyncImageCard.kt`, and any other
component in that package).

1. Transcribe every color value (light + dark) from `Color.kt` into a Swift
   `Color` extension or `Assets.xcassets` color set — exact hex values, not
   approximations.
2. Transcribe typography scale from `Type.kt` into a `Font` extension —
   match weight/size/line-height per style (headline, body, caption, etc.).
3. Transcribe corner-radius scale from `Shape.kt` (8dp/16dp/24dp → pt
   equivalents; note dp and pt are both density-independent so a 1:1 numeric
   copy is correct, don't unit-convert).
4. Port `AsyncImageCard` as a SwiftUI view using `AsyncImage` (or a caching
   wrapper if Android's version does custom caching/placeholder/error-state
   handling beyond Compose's default — check the Kotlin source for that).
5. Port every other reusable component in `core/designsystem/` found during
   the read step (buttons, chips, badges, loading/error states) — list them
   explicitly as you find them, don't assume the four named above are the
   whole package.
6. Verify Dynamic Type: every text style scales correctly up to at least the
   iOS equivalent of Android's 200% scale requirement (test with
   Accessibility → Larger Text in Simulator).
7. Verify dark mode: every color resolves correctly via
   `@Environment(\.colorScheme)` or asset-catalog dark variants.
8. Build a SwiftUI preview/catalog screen (dev-only, not shipped) showing
   every token and component side by side for visual QA against Android
   screenshots.

**Verify**: `xcodebuild build` clean; manually compare the preview catalog against an Android screenshot or running Android emulator for each token/component.

**Log**: update chunk log; `NEXT_CHUNK_HANDOFF:` → Chunk 3.

---

## Chunk 3 — Data model & Firestore client layer

**Split into 3a/3b/3c/3d by domain area (decided 2026-08-11, see
`IOS_BUILD_PLAN.md`'s Chunk 3a log entry)** — the full `domain/model/` +
`data/mapper/*.kt` + `data/repository/*Impl.kt` read is ~7,300 Kotlin lines
across 34 models / 22 mappers / 27 repository impls, several times this
plan's own single-chunk budget guidance. The steps below are written for the
whole domain but should be run once per sub-chunk, scoped to its slice:

- **3a** (done): shared foundational types (`DomainResult`/`DomainError`,
  `GeoLocation`, `CachedValue`, `NearbyMatch`), cross-cutting mapper/error/
  Firestore-support plumbing, Auth/User/Profile/Onboarding/AppConfig/
  Entitlement — `AuthUser.kt`, `AuthState.kt`, `UserAccount.kt`,
  `PublicProfile.kt`, `PrivateProfile.kt`, `AccountSummary.kt`,
  `OnboardingProgress.kt`, `Entitlement.kt`, `AppConfig.kt`,
  `InterestCategory.kt`, `LocationSelection.kt`, `LocationPermissionState.kt`
  + their mappers + `AuthRepository`/`UserRepository`/`AccountRepository`/
  `AppConfigRepository`/`EntitlementMirrorRepository`/`PublicProfileRepository`
  (interfaces + impls).
- **3b** (not started): `Business.kt`, `Event.kt`, `Special.kt`,
  `NearbyMatch.kt`'s query-page usage + `BusinessRepository`/
  `EventRepository`/`SpecialRepository`/`ExploreRepository`/
  `BusinessManagementRepository`/`ExternalBusinessDiscoveryRepository`/
  `ExternalEventDiscoveryRepository`, plus `GeoQueryExecutor.kt`/
  `Geohash.kt`/`GeoDistance.kt` (the radius-query machinery `DATA_MODEL.md`
  §4 describes).
- **3c** (not started): `Trip.kt`, `TripItem.kt`, `BuzzChannel.kt`,
  `BuzzMessage.kt`, `BuzzMessagePage.kt`, `BuzzModerationCheckResult.kt`,
  `BuzzReaction.kt`, `Block.kt`, `Report.kt` + `TripRepository`/
  `TripOptimizationRepository`/`BuzzRepository`/`EngagementRepository`/
  `BlockRepository`/`ReportRepository`/`AdminRepository`.
- **3d** (not started): `SavedItem.kt`, `AppNotification.kt`,
  `FcmTokenInfo.kt`, `DataExportRequest.kt`, `AccountDeletionRequest.kt` +
  `SavedItemRepository`/`NotificationRepository`/`FcmTokenRepository`/
  `PrivacyRepository`/`DataExportRepository`/`AccountDeletionRepository`/
  `ProfileImageRepository`.

Each sub-chunk still reads `DATA_MODEL.md`/`SECURITY.md` in full (they're
short enough not to need splitting) plus only its own domain's Kotlin files.

**Read (mandatory)**: `DATA_MODEL.md`, `SECURITY.md`, everything under
`domain/model/`, `data/mapper/*.kt`, `data/repository/*Impl.kt` — scoped to
the sub-chunk's domain slice per the split above.

1. List every Firestore collection and document schema from `DATA_MODEL.md`
   (users, businesses, events, specials, trips, savedItems, analyticsDaily,
   reports, notifications, etc. — enumerate exactly what's documented, don't
   guess at ones not listed).
2. For each domain model in `domain/model/`, create a matching Swift
   `struct` conforming to `Codable` + `Identifiable`, field-for-field,
   preserving exact field names used in Firestore documents (check the
   Kotlin `@PropertyName`/serialization annotations, not just the Kotlin
   property name, since those can diverge).
3. Port each mapper in `data/mapper/*.kt` to a Swift equivalent
   (`DocumentSnapshot` → domain model, and the reverse for writes) —
   preserve every null-handling/default-value decision found in the Kotlin
   source exactly.
4. Define a Swift `protocol` for each repository interface
   (`BusinessRepository`, `EventRepository`, etc.) matching the Kotlin
   interface's method signatures conceptually (adapted to `async throws`).
5. Implement each repository against `Firestore`/`FirebaseFirestore`,
   replicating Android's exact query construction: same `whereField`
   filters, same `order(by:)`, same `limit`, same pagination cursor
   strategy (`startAfter`), same composite-index-dependent query shapes (do
   not add or drop a filter/order clause — that would require a new
   Firestore index and diverge from Android's).
6. Replicate any real-time listener (`addSnapshotListener` vs. Android's
   Flow-based `Query.snapshots()`) as an `AsyncStream`, matching which
   documents Android observes live vs. fetches once.
7. Replicate caching semantics if Android exposes a "from cache" flag
   (`CachedValue`, `NearbyQueryPage.isFromCache` per `PROJECT_STATE.md`) —
   Firestore iOS SDK exposes `metadata.isFromCache` on snapshots, wire it
   through the same way.
8. Write unit tests per mapper (round-trip a fixture document → model →
   back) and per repository (using the Firestore iOS SDK's local emulator
   connection, matching Android's rules-test convention if practical).

**Verify**: `xcodebuild test` passes for all mapper/repository unit tests; if a Firebase emulator is running locally, run repository tests against it (`firebase emulators:start` reusing the project's existing emulator config).

**Log**: update chunk log; `NEXT_CHUNK_HANDOFF:` → Chunk 4.

---

## Chunk 4 — Authentication & onboarding

**Read (mandatory)**: `AUTH_SETUP.md`, `APP_SPEC.md` §2–3, full `feature/auth/`
package and the onboarding screens/ViewModels (confirm exact path first,
likely `feature/onboarding/`).

1. Enable Sign in with Apple in the Firebase Console (Authentication →
   Sign-in method) and in the Xcode project's Signing & Capabilities tab.
2. Enable/confirm Google Sign-In and Email/Password providers are already
   configured for the shared Firebase project (Android already uses them —
   this is registration only, not new setup).
3. Port each auth screen from `feature/auth/` 1:1: Welcome, Sign in, Create
   account, Verify email, Reset password — same fields, same validation
   messages, same button states/loading states.
4. Add Sign in with Apple as an additional button on the Welcome/Sign-in
   screen only (the one pre-approved UI addition) — placed consistently
   with where Google's button sits, not redesigned around it.
5. Wire Firebase Auth: email/password sign-up+sign-in, Google Sign-In token
   exchange, Sign in with Apple credential exchange, email verification
   send/check, password reset email.
6. Port the full onboarding flow screen-for-screen: name/photo, location,
   search radius, interests, optional personal details, notifications,
   completion — replicate skip logic exactly (Location required, others
   skippable per Android's rules).
7. Port role/session resolution logic: Splash → Authentication (no session)
   or Main (session + fresh custom claims), matching Android's exact
   condition for "fresh."
8. Wire onboarding completion state so returning users with complete
   profiles skip straight to Main, matching Android.
9. Write unit tests for auth ViewModels (state transitions, error mapping)
   and onboarding ViewModels (skip logic, validation).

**Verify**: `xcodebuild test` passes; manual run-through in Simulator of sign-up, sign-in, sign-out, password reset, and full onboarding, comparing each screen against the Android app or its screenshots.

**Log**: update chunk log; `NEXT_CHUNK_HANDOFF:` → Chunk 5 (and note that 5–15 can now run as parallel chunk sessions per `IOS_BUILD_PLAN.md`, with the noted exceptions).

---

## Chunk 5 — Home feed

**Read (mandatory)**: `HOME_FEED.md`, full `feature/home/` package
(`HomeScreen.kt`, `HomeViewModel.kt`, card/rail components).

1. Port the top app bar: logo/wordmark, tappable location label, notification
   bell with badge count.
2. Port the location selector sheet: current-location (GPS permission
   rationale), manual city search, recent locations, "search another city."
3. Port the greeting logic: shown only for registered users with a display
   name, omitted for guests — exact condition from `HomeViewModel.kt`.
4. Port horizontal category chips exactly (same category list/order/icons
   as Android), wired to filter the feed in place and deep-link to Explore.
5. Port every home rail ("Recommended near you" and whatever others
   `HOME_FEED.md`/`HomeScreen.kt` define) as horizontally-scrolling card
   rails with "See all" links, using the ported `AsyncImageCard` from
   Chunk 2.
6. Wire each rail to its `HomeRepository`/use-case equivalent from Chunk 3,
   replicating loading/empty/error states per rail independently (a failed
   rail must not blank the whole screen, if that's Android's behavior).
7. Wire tapping a card to navigate to the Chunk 7 detail routes (stub the
   navigation destination now if Chunk 7 hasn't landed yet — coordinate via
   the chunk log).
8. Write unit tests for `HomeViewModel` state transitions.

**Verify**: `xcodebuild test` passes; manual Simulator comparison against Android Home screen (location sheet, greeting, chips, rails, bell).

**Log**: update chunk log; note any stubbed navigation edges pending other chunks.

---

## Chunk 6 — Explore

**Read (mandatory)**: `EXPLORE.md`, full `feature/explore/` package including
`ExploreCardSupport.toMapMarkers()`.

1. Port the search bar, header (query, location, count, filter/sort/list-map
   toggle) from `ExploreRoutes.Results`.
2. Port filters and sort options exactly (same filter set, same sort
   options, same default).
3. Port list-mode results using Chunk 2's card components.
4. Integrate GoogleMaps SPM package; request/configure the API key the same
   way Android reads `com.google.android.geo.API_KEY` (confirm iOS
   equivalent key setup — a separate iOS API key restricted to the app's
   bundle ID, per Google Maps Platform requirements).
5. Port map mode: render markers via a Swift port of
   `ExploreCardSupport.toMapMarkers()`, same 60-item bound, same "search
   this area" behavior, same marker-tap → card preview → "View details"
   flow, same map-tap-to-deselect.
6. Confirm Explore's map never issues a separate query beyond what feeds
   the list (per `EXPLORE.md` §6) — the iOS port must reuse the same result
   set, not add a second fetch.
7. Port trending rail if `EXPLORE.md` documents one, reusing the same
   selected-card rendering as the results list (per `EXPLORE.md` line 61's
   "exact same" rendering note).
8. Wire search/filter/sort state to a `MapsAvailability`-equivalent guard
   if the Maps SDK/API key is unavailable, matching Android's fallback
   behavior.

**Verify**: `xcodebuild test` passes; manual Simulator run of search, filter, sort, list↔map toggle, marker tap, "search this area."

**Log**: update chunk log.

---

## Chunk 7 — Detail screens & saved items

**Read (mandatory)**: `DETAIL_SCREENS.md`, `DEEP_LINKS.md`, full
`feature/details/` and `feature/saved/` packages, `core/common/SafeUrl.kt`,
`core/common/ExternalIntents.kt`.

1. Port `EventDetailScreen`, `SpecialDetailScreen`, `BusinessDetailScreen`
   with per-entity availability-state handling (cancelled/expired/
   unpublished events; expired/starts-soon specials; unavailable
   businesses) exactly matching `DetailStatusBanner`'s plain-language wording
   (never color alone).
2. Port shared detail components: `VerificationBadge` (4-state wording, never
   a raw score), `SourceInformationCard`, `LocationInformationCard`,
   `OrganizerBusinessCard`, `EngagementActionBar`, `DetailStatusBanner`,
   `DetailUnavailableState`, `ReportContentSheet`.
3. Port `EventTimeFormatter` (timezone-correct `Date` math in the event's
   own timezone + "Your local time" note when different) and
   `SpecialExpirationFormatter` using `Foundation`'s `TimeZone`/`Calendar`
   APIs to match Android's `java.time` logic exactly.
4. Port `SafeUrl`: only `http`/`https` URLs ever open; a missing/unsafe URL
   omits the action rather than crashing or opening unsafely.
5. Port outbound actions via `ExternalIntents` equivalents: share, save,
   directions (open in Maps), add-to-calendar (`EKEventStore`, matching
   Android's "never requests write-calendar permission beyond what's
   needed, defaults to 2-hour duration" behavior), call, website, coupon
   copy (with confirmation feedback matching Android's Snackbar).
6. Port cost/discount/coupon display reusing Chunk 3's formatters.
7. Port up-to-5-item similar-content rails
   (`getSimilarEvents`/`getSimilarSpecials`), resolving straight to
   "unavailable" on failure/empty with no separate retry surface.
8. Port the Saved Items screen: three sortable tabs (Events/Specials/
   Businesses), concurrent entity resolution (`async let`/`TaskGroup`
   matching Android's `coroutineScope { async }` fan-out), unresolvable
   items becoming "no longer available" (remove-only), a fresh view model
   per navigation so no stale state survives sign-out.
9. Port the standalone report flow (`report/{entityType}/{entityId}`).
10. Register Universal Links (Associated Domains capability +
    `apple-app-site-association` file on the backend/hosting) as the iOS
    equivalent of Android App Links, wired to the same detail/deep-link
    routes documented in `DEEP_LINKS.md` — coordinate the AASA file with
    whatever hosts Android's `assetlinks.json`.
11. Distinguish permanent failures (not-found/permission-denied →
    `DetailUnavailableState`, no retry) from transient ones (retryable error
    state), matching Android's `DomainResult`/`CachedValue` pattern via a
    Swift `Result`-based equivalent.

**Verify**: `xcodebuild test` passes; manual Simulator run of each detail screen's every availability state, saved-items tabs, report flow, and at least one deep link.

**Log**: update chunk log.

---

## Chunk 8 — Business management

**Split into 8a/8b (decided 2026-09-22, see `IOS_BUILD_PLAN.md`'s Chunk 8a log
entry)** — recon found the real Android feature is far larger than a single
chunk's budget once `BUSINESS_MANAGEMENT.md` and the full `feature/business/`
package (~4,900 Kotlin lines, before the write layer) were actually read,
plus a second, separate feature (Gemini-powered Business Discovery,
`feature/business/discovery/`) that isn't part of Chunk 8 at all:

- **8a (done)** — the data layer: `BusinessManagementRepository` (protocol +
  impl), `BusinessManagementWriteMaps`, `MyBusinessesDataSource`,
  `BusinessMediaDataSource`, `BusinessAnalyticsDataSource`,
  `EventFormValidation`/`SpecialFormValidation`. This is the `3b-2` slice
  Chunk 3b's handoff flagged, narrowed to business management only (not the
  Gemini-discovery repositories — see below).
- **8b (not started)** — the UI steps below: registration stepper, My
  Businesses list, dashboard, edit business, verification flow, event/special
  editors, analytics screen. Depends only on 8a, not on a Mac-verified build
  of it (same "proceed, log it" precedent Chunks 2/5/6 already set).
- **Not part of Chunk 8 at all**: `ExternalBusinessDiscoveryRepository`/
  `ExternalEventDiscoveryRepository` (3b-2's other half) and
  `feature/business/discovery/`'s UI are a Gemini-grounded business-discovery
  feature that postdates this plan — a future chunk (Chunk-10-adjacent), not
  8b.

**Read (mandatory)**: `BUSINESS_MANAGEMENT.md`, full `feature/business/`
package **excluding `feature/business/discovery/`** (`BusinessManagementGraph.kt`,
`BusinessManagementRoutes.kt`, `register/RegisterBusinessViewModel.kt`,
and every other file in the package outside `discovery/`).

1. Port business registration flow screen-for-screen (fields, validation,
   submission states) from `RegisterBusinessViewModel.kt`.
2. Port the business management navigation graph
   (`BusinessManagementGraph.kt`/`Routes.kt`) as a Swift `NavigationStack`
   sub-flow reached the same way Android reaches it (Account → My
   Businesses, plus contextual entry points from business detail and
   Home/Explore/Account CTAs — per `APP_SPEC.md` §3.1).
3. Port content management screens (create/edit events, specials) with the
   same field sets and validation as Android.
4. Port manager-access screens (invite/remove managers, permission scope)
   matching Android's owner-vs-manager capability split (managers can
   edit/publish, cannot delete business or transfer ownership).
5. Wire every write path through Chunk 3's repositories, preserving
   Android's exact Firestore write shape (same fields written, same status
   transitions).

**Verify**: `xcodebuild test` passes; manual Simulator run of registration → content creation → manager invite.

**Log**: update chunk log.

---

## Chunk 9 — Trips

**Read (mandatory)**: `TRIPS.md`, `GEMINI_ITINERARY_OPTIMIZATION.md`, full
`feature/trips/` package excluding `discovery/` (that's Chunk 10) —
`CategoryDisplay.kt`, `TripEventDiscoveryDetailScreen.kt`,
`component/DiscoveredEventCard.kt`, and trip list/create/detail/map screens.

1. Port trip list screen (create-trip CTA, existing trips list).
2. Port create-trip flow (fields, validation).
3. Port trip detail screen (itinerary display, edit/remove items).
4. Port "find events" flow within a trip.
5. Port trip map screen using the same Google Maps SDK integration from
   Chunk 6 (reuse the wrapper, don't reimplement).
6. Port `CategoryDisplay.kt` category rendering used across trip screens.
7. Port `DiscoveredEventCard` component (shared visual with discovery flow —
   coordinate exact styling with Chunk 10).
8. Port Gemini itinerary optimization UI: trigger action, loading/result
   states, how an optimized itinerary is presented and can be
   accepted/discarded — matching `GEMINI_ITINERARY_OPTIMIZATION.md` and the
   Android screen's exact states.
9. Wire the itinerary-optimization Cloud Function call (same callable name
   and payload shape as Android — this is a client call, not new backend
   logic).

**Verify**: `xcodebuild test` passes; manual Simulator run of trip creation, event discovery entry, map, and one itinerary-optimization call against the real (or emulated) backend.

**Log**: update chunk log; note the shared component coordination with Chunk 10.

---

## Chunk 10 — Gemini event discovery

**Read (mandatory)**: `GEMINI_EVENT_DISCOVERY.md`, full
`feature/trips/discovery/` package, `data/repository/ExternalEventDiscoveryRepositoryImpl.kt`.

1. Check combined line count of the spec doc + full discovery package
   before starting — if small enough per `IOS_BUILD_PLAN.md`'s 50k-token
   guidance, confirm with the user whether to fold this into Chunk 9
   instead of running it standalone.
2. Port `TripEventDiscoveryDetailScreen.kt` screen-for-screen.
3. Port `DiscoveredEventCard` (coordinate with Chunk 9 if it already ported
   this component — don't duplicate).
4. Wire the external-event-discovery Cloud Function call via Chunk 3's
   repository pattern, replicating `ExternalEventDiscoveryRepositoryImpl`'s
   request/response handling and error states exactly.
5. Port any "add discovered event to trip" action, matching Android's write
   path.

**Verify**: `xcodebuild test` passes; manual Simulator run of a discovery query end-to-end.

**Log**: update chunk log.

---

## Chunk 11 — Buzz

**Read (mandatory)**: `BUZZ.md`; confirm the exact Android source path first
(`Glob feature/buzz/**` or search `MainScreen.kt`'s nav graph for the Buzz
route) since it wasn't directly enumerated in earlier exploration — read
whatever package it resolves to in full.

1. Confirm Buzz's Android implementation location and read every file in
   that package before writing any iOS code (do not proceed on the doc
   alone for a real-time feature — see `IOS_BUILD_PLAN.md`'s "Compose
   source is the source of truth" rule).
2. Port the channel screen (post list, composer).
3. Port thread/replies screen.
4. Port the report flow (may reuse Chunk 7's `ReportContentSheet` if Android
   does the same — check before building a second implementation).
5. Port the subscription gate UI (non-Pro users blocked from posting or a
   specific Buzz capability) — wire against Chunk 12's entitlement-check
   protocol once that lands; stub against a hardcoded `false` in the
   meantime with a `// TODO(chunk-12)`-equivalent tracked in the chunk log,
   not left silent.
6. Wire real-time updates (Firestore listener → `AsyncStream`, matching
   Android's `Flow`-based channel/thread observation).

**Verify**: `xcodebuild test` passes; manual Simulator run of posting, viewing a thread, reporting.

**Log**: update chunk log, including the entitlement-gate stub status.

---

## Chunk 12 — Billing (RevenueCat + Pro gating)

**Read (mandatory)**: `REVENUECAT_ANDROID.md`, `REVENUECAT_WEB_SETUP.md`,
`STRIPE_SETUP.md`, full `core/billing/revenuecat/` package, every
subscription-gate usage site (`grep` for the gate check function/property
across the Android tree).

1. Configure RevenueCat's iOS app entry (same RevenueCat project as
   Android, new platform entry) and App Store Connect in-app purchase
   products matching Android's Play Console product IDs conceptually
   (Apple requires separate product registration per store, but same
   entitlement identifiers in RevenueCat).
2. Port the entitlement-check protocol/service from
   `core/billing/revenuecat/` — same "client-only entitlements" model
   `PROJECT_STATE.md` describes for Android (no server-side gate beyond
   what already exists).
3. Wire the RevenueCat iOS SDK: configure on launch, fetch offerings,
   present the purchase flow, listen for entitlement changes.
4. Port every gated UI site found in the read step to check the same
   entitlement identifier, replicating Android's exact gate condition (not
   a re-derived one).
5. Resolve Chunk 11's stubbed Buzz gate against this real implementation
   once both exist — update Chunk 11's TODO.
6. Port the subscription management screen (Account → Subscription):
   current plan display, upgrade/restore-purchases actions.

**Verify**: `xcodebuild test` passes; manual Simulator run using RevenueCat's sandbox/StoreKit testing configuration for a full purchase → entitlement-unlock → gated-UI-unlocks cycle.

**Log**: update chunk log; confirm Chunk 11's stub was resolved.

---

## Chunk 13 — Notifications

**Read (mandatory)**: `NOTIFICATIONS.md`, notification-related repositories/
ViewModels, the notification list screen (confirm exact path, likely
`feature/notifications/` or under `feature/account/`).

1. Enable Push Notifications capability in Xcode; upload the APNs auth key
   to the Firebase Console (Cloud Messaging settings) for the shared
   project.
2. Wire `UNUserNotificationCenter` permission request, matching wherever in
   onboarding/first-use Android asks for notification permission (per the
   onboarding "Notifications" step from Chunk 4).
3. Wire Firebase Messaging (`Messaging.messaging().apnsToken`, token
   refresh, topic subscriptions if Android uses topics vs. per-user tokens —
   check `NOTIFICATIONS.md` for which model is used).
4. Port the notification list screen pixel-matched to Android (read state,
   grouping, tap targets).
5. Port notification-tap deep-linking into Main using Chunk 7's Universal
   Links routes (not a separate deep-link mechanism).
6. Port foreground-notification presentation behavior (banner/sound/badge)
   matching whatever Android's equivalent foreground-service behavior is
   documented as.

**Verify**: `xcodebuild test` passes; manual test sending a push via Firebase Console (or `firebase messaging:send` if scripted) to a Simulator/device, confirming receipt, list display, and tap-through.

**Log**: update chunk log.

---

## Chunk 14 — Account, privacy & admin-adjacent user screens

**Read (mandatory)**: `ACCOUNT_PRIVACY.md`, relevant sections of
`ADMIN_OPERATIONS.md` (only if there's an in-app admin/moderator surface —
confirm this before reading the whole 465-line doc), full `feature/account/`
package.

1. Port profile screen (view/edit name, photo, personal details).
2. Port privacy/security settings screen exactly per `ACCOUNT_PRIVACY.md`.
3. Port "My businesses" list (links into Chunk 8's management flow).
4. Port subscription entry point (links into Chunk 12's screen).
5. Port notifications settings entry point (links into Chunk 13).
6. Port Help screen.
7. Port delete-account flow, replicating Android's exact confirmation/
   re-auth step and what gets deleted vs. retained per
   `ACCOUNT_PRIVACY.md`.
8. If Android exposes any in-app moderator/admin surface (not just the
   backend console covered by `ADMIN_OPERATIONS.md`), port it; otherwise
   explicitly log that no such surface exists client-side and this doc is
   backend-only reference.

**Verify**: `xcodebuild test` passes; manual Simulator run of profile edit, privacy settings, and delete-account flow (against a disposable test account, not a real one).

**Log**: update chunk log.

---

## Chunk 15 — Analytics & engagement wiring

**Read (mandatory)**: `ANALYTICS_AND_CONFIG.md`, `ENGAGEMENT_ANALYTICS.md`,
`EngagementRepository` and every call site (`grep` across the Android tree
for its usage — save/share/directions/etc. actions per `PROJECT_STATE.md`'s
Chunk 6 summary).

1. Port `EngagementRepository`'s `recordEngagement` call against the same
   Cloud Function Android calls (same callable name/payload).
2. Find every fire-and-forget call site in Chunks 5–14's ported screens
   (save, share, directions, add-to-calendar, call, website, coupon-copy,
   and any others discovered) and wire the matching iOS action to call
   `recordEngagement` the same way — fire-and-forget, never blocking the
   user-facing action on its result.
3. Port any remaining analytics/config wiring from `ANALYTICS_AND_CONFIG.md`
   not already covered (e.g. remote config flags, if Android reads any).
4. Cross-check against `PROJECT_STATE.md`'s Chunk 6 summary to confirm no
   action documented there was missed on iOS.

**Verify**: `xcodebuild test` passes; manually trigger a handful of engagement actions and confirm (via Firestore Console or emulator) the same `analyticsDaily` aggregate writes Android produces.

**Log**: update chunk log.

---

## Chunk 16 — Polish, accessibility, App Store submission prep

**Read (mandatory)**: `APP_SPEC.md` §1 (accessibility row), `ACCOUNT_PRIVACY.md`,
`SECRETS.md` (for what data-collection facts must appear on the privacy
label).

1. Full VoiceOver pass across every screen ported in Chunks 4–15: labels,
   traits, grouping, focus order.
2. Test Dynamic Type at maximum accessibility sizes across every screen (not
   just the Chunk 2 preview catalog).
3. Verify 44pt minimum touch targets everywhere (iOS's equivalent of
   Android's 48dp rule from `APP_SPEC.md`).
4. Build the launch screen matching the app's brand per `APP_SPEC.md` §1.
5. Assemble App Store Connect metadata: app name, description, keywords,
   category, age rating.
6. Capture required screenshot sizes for App Store listing (one full
   golden-path pass through the app in Simulator per required device size).
7. Fill out the App Store privacy "nutrition label" (data types collected —
   cross-reference `ACCOUNT_PRIVACY.md`/`SECRETS.md` for the exact facts,
   don't guess).
8. Confirm App Transport Security settings (no arbitrary-loads exceptions
   beyond what's actually needed for any documented external source in
   `EXPLORE.md`/`GEMINI_EVENT_DISCOVERY.md`).
9. Produce a TestFlight build (`xcodebuild archive` + upload via
   Transporter/Xcode Organizer) and confirm it processes successfully in
   App Store Connect.
10. Do a final side-by-side pass: run Android and iOS simultaneously through
    the same golden-path flows (sign-up → onboarding → browse → save →
    detail → trip → purchase-sandbox) and note any remaining visual/behavioral
    drift for follow-up.

**Verify**: TestFlight build processes without errors; accessibility audit (Xcode's Accessibility Inspector) shows no critical issues; side-by-side pass produces a documented (not silently accepted) drift list.

**Log**: final chunk-log entry; this closes the initial iOS build — any remaining drift items become new small chunks, not silent gaps.

---

## Summary table

| # | Chunk | Depends on |
|---|---|---|
| 1 | Xcode project foundation | — |
| 2 | Design system & tokens | 1 |
| 3 | Data model & Firestore client layer | 1 |
| 4 | Authentication & onboarding | 2, 3 |
| 5 | Home feed | 2, 3, 4 |
| 6 | Explore | 2, 3, 4 |
| 7 | Detail screens & saved items | 2, 3, 4, (5 or 6 for nav entry) |
| 8 | Business management | 2, 3, 4 |
| 9 | Trips | 2, 3, 4, 6 (shared map) |
| 10 | Gemini event discovery | 9 |
| 11 | Buzz | 2, 3, 4, (12 for gating, may stub) |
| 12 | Billing (RevenueCat) | 2, 3, 4 |
| 13 | Notifications | 2, 3, 4, 7 (deep links) |
| 14 | Account, privacy & admin-adjacent | 2, 3, 4, 8, 12, 13 (entry points) |
| 15 | Analytics & engagement wiring | 5–14 (call sites) |
| 16 | Polish & App Store submission | all |

Total: **16 chunks** (17 if Chunk 10 is split out at execution time rather
than folded into Chunk 9 — decide with a `wc -l` check when Chunk 9/10 start,
per `IOS_BUILD_PLAN.md`).
