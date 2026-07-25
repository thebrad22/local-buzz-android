# LocalBuzz — Project State

_Last updated: 2026-07-23 — post-Chunk-6 (Detail screens, saved items, and engagement analytics)_

## Current chunk

**Chunk 6: Event/Special/Business detail screens, saved-item management,
and protected engagement analytics.** Real `EventDetailScreen`/
`SpecialDetailScreen`/`BusinessDetailScreen` (replacing Chunk 5's temporary
`HomeDetailShellScreen`) with full per-entity availability-state handling
(cancelled/expired/unpublished events, expired/starts-soon specials,
unavailable businesses), 4-state event/business verification badges with a
source-information card for externally-sourced events, cost/discount/coupon
display, timezone-correct event date/time formatting, distance/directions
against the active discovery location, up-to-5-item similar-content rails,
and Android action intents (share, save, directions, add-to-calendar, call,
website, coupon copy) — every outbound URL validated through a new
`core.common.SafeUrl`. A real Saved Items screen (`feature/saved/`) replaces
the Chunk 1 placeholder: three sortable tabs, concurrent entity resolution,
and graceful "no longer available" handling. A standalone report flow
(`report/{entityType}/{entityId}`). Deep links (`core/navigation/DeepLinks.kt`)
registered on every detail route, ready for a future Android App Links
rollout (not configured yet). `recordEngagement` (Cloud Function) is the
sole writer of `analyticsDaily` per-day engagement-aggregate counters,
called fire-and-forget from every save/share/directions/etc. action through
a new `EngagementRepository` — the first real consumer of the
`FirebaseFunctions` Hilt binding that's existed unused since Chunk 2.
Explore search, Business publishing, Buzz, Trips, Gemini, and RevenueCat
purchases remain explicitly out of scope. See `DETAIL_SCREENS.md`,
`DEEP_LINKS.md`, and `ENGAGEMENT_ANALYTICS.md` for the complete design
writeups.

## Chunk 6 summary

- **Screens & navigation** (`feature/details/{event,special,business}/`,
  `feature/saved/`): `EventDetailScreen`/`SpecialDetailScreen`/
  `BusinessDetailScreen`, each `ViewModel`/`UiState` resolving its own ID via
  `SavedStateHandle.toRoute<...>()`. All three, plus `ReportRoute`, are
  registered directly on `MainScreen`'s single flat `NavHost` (not a nested
  sub-graph) so Home cards, Saved items, business content-list rows,
  similar-content rails, and organizer cards all reach them through the same
  routes; every `navigate()` call uses `launchSingleTop = true`. Shared
  pieces live in `feature/details/component/` (`VerificationBadge`,
  `SourceInformationCard`, `LocationInformationCard`, `OrganizerBusinessCard`,
  `EngagementActionBar`, `DetailStatusBanner`, `DetailUnavailableState`,
  `ReportContentSheet`) and `feature/details/format/`
  (`EventTimeFormatter`, `SpecialExpirationFormatter`,
  `BusinessOpenStatusFormatter`, `DetailShareTextBuilder`) — deliberately
  *not* shared: loading/error UI, which every screen gets from the existing
  `core.designsystem.LoadingScreen`/`ErrorState` directly. See
  `DETAIL_SCREENS.md` §1–2.
- **Availability states**: `EventAvailability` (Active/Cancelled/Expired/
  Unpublished) and `SpecialAvailability` (Active/StartsSoon/Expired/
  Unpublished), each rendered as a plain-language `DetailStatusBanner`
  (never color alone); actions adjust per state (e.g. cancelled events hide
  the ticket button but keep Directions/Calendar). `BusinessDetail` renders
  `DetailUnavailableState` for any non-`active` business rather than a
  generic error. See `DETAIL_SCREENS.md` §3.
- **Verification and source display**: the same 4-state event/business
  verification wording from `APP_SPEC.md` (never a raw score); every
  externally-sourced event always shows `SourceInformationCard` (source
  name, last-checked date, a "verify before traveling or purchasing"
  notice); every outbound URL (ticket/source/redemption/website/social)
  passes through the new `core.common.SafeUrl` first — only `http`/`https`
  ever open, a missing/unsafe URL just omits the action. See
  `DETAIL_SCREENS.md` §4.
- **Cost, date/time, location**: cost/discount/coupon display reuses Chunk
  5's `EventCostFormatter`/`SpecialPriceFormatter` unchanged; coupon codes
  get a `Copy` action with a Snackbar confirmation. New
  `feature.details.format.EventTimeFormatter` — full `java.time`
  `ZonedDateTime` math always in the event's own timezone, with a
  supplementary "Your local time" note when the viewer's zone differs, and a
  new `SpecialExpirationFormatter` for detail-screen-specific expiration
  wording. `LocationInformationCard` never shows raw lat/long; distance is
  computed against the active discovery location (`HomeLocationStore`,
  read independently by each detail ViewModel, never passed through
  navigation arguments). See `DETAIL_SCREENS.md` §5–7.
- **Similar content**: `EventRepository.getSimilarEvents`/
  `SpecialRepository.getSimilarSpecials` — up to 5 same-category items
  within the active radius, excluding the current item; a failed or empty
  fetch resolves straight to `Unavailable` with no separate Retry surface
  (a best-effort discovery aid, not the main document). See
  `DETAIL_SCREENS.md` §8.
- **Saved-item management** (`feature/saved/`, replacing the Chunk 1
  placeholder): `SavedViewModel`/`SavedUiState`, three independently
  sortable tabs (Events/Specials/Businesses), concurrent fan-out entity
  resolution (`coroutineScope { items.map { async { ... } } }`) — a saved
  item that fails to resolve becomes `SavedEntry.Unavailable` ("This item is
  no longer available," Remove-only), never a crash or silent drop. A fresh
  `SavedViewModel` instance per navigation means no stale cross-account
  state after sign-out, with no bespoke cache-clearing logic needed. See
  `DETAIL_SCREENS.md` §9.
- **Firestore rules** (`firestore.rules`): `events`/`specials` read rules
  widened from `status == 'published'` to `status in ['published',
  'cancelled', 'expired']` (events) / `['published', 'expired']`
  (specials) — chosen (of three documented options) so a saved
  cancelled/expired item stays reachable and clearly labeled rather than
  becoming a permission error; `draft`/`unpublished`/`removed` remain
  owner/manager/admin-only; businesses are unchanged (suspended/inactive
  stay unreadable). Businesses are excluded because `APP_SPEC.md`
  explicitly bars showing suspended/deleted business content publicly. A
  second real gap, found by writing a rules test rather than by review:
  `reports/{reportId}`'s `create` rule never restricted
  `assignedModeratorUid`/`resolution`, so a reporter could pre-file their
  own report as already-triaged — fixed by pinning both to `null` on
  create. No new Firestore indexes were needed (business-content-tab and
  similar-content queries reuse existing composite indexes from Chunk 3/5).
  See `DETAIL_SCREENS.md` §10.
- **Offline and error handling**: every detail ViewModel observes its
  document in real time (`observeEvent`/`observeSpecial`/`observeBusiness`,
  all `Flow<DomainResult<CachedValue<T>>>` — new `domain.model.CachedValue`,
  mirroring Chunk 5's `NearbyQueryPage.isFromCache`), distinguishing
  permanent failures (`NotFound`/`PermissionDenied` → `DetailUnavailableState`,
  no Retry) from transient ones (existing `ErrorState` with Retry). `business`,
  `similarEvents`/`similarSpecials`, and `distanceMiles` are independent,
  nullable pieces of UI state — no single section's failure blanks the rest
  of the screen. See `DETAIL_SCREENS.md` §11.
- **Android actions**: `core/common/ExternalIntents.kt` gained
  `launchAddToCalendar` (`ACTION_INSERT` against `CalendarContract`, never
  requests `WRITE_CALENDAR`, defaults to a documented 2-hour duration when
  `endAt` is missing) and `copyToClipboard`; `launchWebsite` now runs every
  URL through `SafeUrl` first. Every launch stays guarded against "no
  matching app installed." See `DETAIL_SCREENS.md` §12.
- **Deep links** (`core/navigation/DeepLinks.kt`, `LocalBuzzDeepLinks`):
  centralizes the `https://localbuzz.app/{events,specials,businesses}/{id}`
  URL shape; every detail route's `navDeepLink` registration resolves these
  patterns internally via Navigation Compose 2.8+ typed routes. Real
  Android App Links (hosted `assetlinks.json`, `autoVerify` intent filters,
  an actual `localbuzz.app` domain) are **not configured this chunk** —
  tapping a shared link outside the app currently opens a browser to a
  domain that doesn't resolve. See `DEEP_LINKS.md`.
- **Protected engagement analytics**: `recordEngagement`
  (`functions/src/functions/analytics/recordEngagement.ts`) is the only
  writer of `analyticsDaily/{entityType}_{entityId}_{yyyyMMdd}` (one
  `FieldValue.increment(1)` per action-type counter, no UID list, no
  per-event log). Called via new `domain.repository.EngagementRepository` /
  `EngagementRepositoryImpl` (`FirebaseFunctions` callable). Zod-validated
  request shape (`entityType`, `entityId`, one of 14 `EngagementActionType`
  values, optional `businessId`/`idempotencyKey`); entity existence checked
  with a real `.get()` before any aggregate write. Per-hour idempotency
  dedup for `detail_view` impressions (`analyticsDedup/{key}`) and a 60
  calls/minute per-uid rate limit (`engagementRateLimits/{uid}_{yyyyMMddHHmm}`),
  both checked/incremented inside the same transaction as the aggregate
  write. `request.auth` required for every call (no anonymous/guest auth
  exists — decision #5). **Not deployed in this environment** — this
  project remains on the Firebase Spark plan, which cannot host Cloud
  Functions at all (same constraint as `provisionUserProfile.ts`); every
  Android call site treats `recordEngagement` as fire-and-forget and
  non-fatal, so it's a silent no-op in production until a future Blaze
  upgrade. Written, linted, built, and tested against the real Firestore
  emulator exactly like every other Function in this repo. See
  `ENGAGEMENT_ANALYTICS.md`.
- **Seed data** (`functions/scripts/seed-emulator-data.js`): two events
  added — one ticketed (exercises the ticket-open action/button) and one
  explicitly source-backed (exercises `SourceInformationCard`) — bringing
  the event count to 16 (up from 14).

## Chunk 6 architecture decisions (flagged for visibility)

40. **Cancelled/expired events and specials stay publicly readable
    (`firestore.rules`), not routed through a trusted callable or a
    duplicated snapshot field on `SavedItem`** — of the three strategies
    `DATA_MODEL.md`/`SECURITY.md` had flagged, loosening two already-mostly-
    public read gates was correct-sized for a Spark-plan project that can't
    deploy a callable anyway; businesses are deliberately excluded since
    `APP_SPEC.md` bars showing suspended/deleted business content publicly.
    See `DETAIL_SCREENS.md` §10.
41. **Detail/report routes live on the same flat `NavHost` as every other
    top-level route**, not a nested sub-graph — extends decision #39
    (Chunk 5's `HomeSeeAllScreen`/back-stack-entry-reuse reasoning) so every
    navigation source (Home cards, Saved items, business content tabs,
    similar-content rails, organizer cards) shares one set of routes and
    one `navController`.
42. **Detail ViewModels resolve their ID via `SavedStateHandle.toRoute<...>()`**,
    a deliberate departure from the existing ad-hoc "pass `businessId` as a
    plain Composable parameter" pattern still seen in the placeholder
    Business management screens — these are real, testable ViewModels that
    need their ID at construction time.
43. **`recordEngagement` calls are fire-and-forget and never block or fail
    the user-visible action they accompany** — since this project can't
    deploy the Function at all on the Spark plan, treating it as anything
    but best-effort would make every Save/Share/Directions action fail in
    production today. Revisit once Blaze is enabled and the Function is
    actually deployed.
44. **`DetailLoadingState`/`DetailErrorState` wrapper components were
    deliberately not created** — every detail screen reuses
    `core.designsystem.LoadingScreen`/`ErrorState` directly rather than
    adding a redundant one-line indirection around them.
45. **Similar-content sections resolve failures to a plain `Unavailable`
    state with no dedicated Retry control** — consistent with treating
    similar-content as a best-effort discovery aid stacked on top of the
    main document's own (fully retryable) error handling, not a
    first-class failure surface of its own.

## Chunk 6 verification (commands run, this environment)

```text
cd functions
npm run lint                                -> 0 problems
npm run build                               -> success
npm test                                    -> 7/7 passed (unchanged --
                                                no new plain-unit-test
                                                Functions logic beyond
                                                recordEngagement, which is
                                                Firestore-backed and tested
                                                under test:rules instead)
npm run test:rules (real Firestore+Storage
   emulators, maxWorkers: 1)                -> 163/163 passed, 16/16 suites
                                                (was 136/14 post-Chunk-5;
                                                +27 tests / +2 suites:
                                                recordEngagement.test.ts (new,
                                                8 tests) and
                                                reports.rules.test.ts (new,
                                                15 tests, incl. the
                                                assignedModeratorUid/
                                                resolution pinning fix),
                                                plus cancelled/expired-read
                                                coverage added to
                                                events.rules.test.ts /
                                                specials.rules.test.ts)

./gradlew test lint assembleDebug           -> BUILD SUCCESSFUL
```

**Android unit tests: 313/313 passed, 0 failures** (was 271 post-Chunk-5;
+42 new this chunk): `SafeUrlTest` (12), `EventTimeFormatterTest` (9),
`BusinessOpenStatusFormatterTest` (6), `SpecialExpirationFormatterTest` (5),
`EventDetailViewModelTest` (10) — plus every carried-over Chunk 1–5 suite
still passing unchanged. **Known gap, flagged rather than silently
claimed as covered**: `SpecialDetailViewModel`/`BusinessDetailViewModel`/
`SavedViewModel`/`EngagementRepositoryImpl` have no dedicated unit test file
this chunk — only `EventDetailViewModel` got one. `SpecialDetailViewModel`/
`BusinessDetailViewModel` mirror `EventDetailViewModel`'s already-tested
shape closely; `EngagementRepositoryImpl` is a thin fire-and-forget callable
wrapper. Worth adding real coverage in a follow-up rather than assumed safe
indefinitely.

**Lint: 0 errors, 51 warnings** — identical to the Chunk 5 baseline. Found
and fixed one real error on the first pass: `NonObservableLocale` in the new
`SourceInformationCard.kt` (`Locale.getDefault()` used inside a `Composable`
for date formatting, which doesn't recompose on a locale change — fixed by
reading `LocalConfiguration.current.locales[0]` instead). The first lint
pass also surfaced 2 new `ModifierParameter` warnings (`modifier` not the
first optional parameter) on the new `DetailUnavailableState.kt` and on
`OnboardingStepScaffold.kt` (touched this chunk for the new Review step) —
found and fixed by reordering each function's parameter list, re-verified
back to a net-zero warning delta against Chunk 5's 51.

**`assembleDebug`**: produced `app/build/outputs/apk/debug/app-debug.apk`
(35.4 MB).

**Compose instrumented tests**: not executed — same pre-existing
`compileDebugAndroidTestKotlin` AAPT resource-linking gap documented since
Chunk 4 (see Known Issues).

## Chunk 5 summary

- **Domain layer**: `NearbyMatch<T>`/`NearbyQueryPage<T>`
  (`domain/model/NearbyMatch.kt`) — every nearby-radius repository method
  now returns distance-annotated results plus an `isFromCache` flag,
  replacing the bare entity lists from Chunk 3.
  `domain/time/HomeDateRanges.kt` — pure, `Clock`-injected Today/Weekend
  boundary math and event-day-overlap checks (`java.time` only, DST-safe by
  construction). `EventRepository`/`SpecialRepository`/`BusinessRepository`
  gained optional `category`/`limit` parameters on their nearby-query
  methods.
- **`GeoQueryExecutor`** extended to cap every bounded per-cell query with
  `.limit()` and to propagate Firestore's `QuerySnapshot.metadata.isFromCache`
  up through the merge — the mechanism Home's offline/stale banner reads
  (`HOME_FEED.md` §7). Documented pagination strategy: bounded local-cache
  re-slicing, not a persistent cross-bound cursor (`HOME_FEED.md` §8).
- **Ranking** (`feature/home/ranking/`): `HomeFeedRanker` (6-factor weighted
  score: distance/time-relevance/interest-match/verification/popularity/
  freshness), `SponsoredPlacementPolicy` (max 1 sponsored per 6 organic,
  never repeats within one call, still shows sponsored-only content when
  there's no organic backdrop), `RankHomeContentUseCase` (partitions
  organic/sponsored, ranks each, applies placement, excludes sponsored
  entirely for Pro users via `core.billing.EntitlementRepository`).
- **Location**: `HomeLocationStore` (DataStore — active discovery location,
  radius override, up to 5 recent locations, selected category chip, last
  refresh timestamp; distinct from the onboarding-set default in
  `PrivateProfile`), `HomeLocationController` (use-current-location/search/
  manual-entry/select/clear-temporary/set-as-default/change-radius, wraps
  `LocationRepository` + the store + `UserRepository`).
- **`LoadHomeFeedUseCase`** — one concurrent one-shot fetch per collection
  per refresh, each independently success/failure so one query failing
  never blanks the other sections.
- **`HomeViewModel`** (full rewrite from the Chunk 1 placeholder) —
  typed `HomeUiState` (per-section `SectionUiState.{Loading,Content,Empty,
  Error}`, `HomeOfflineState`, location/radius/category state, location-
  sheet state, report-sheet state), a comprehensive `HomeUiAction` set
  (refresh, category/location/radius changes, save/unsave, share/
  directions/report, load-more/retry-section), optimistic save/unsave with
  rollback on failure, a real-time saved-items listener, debounced location
  search, and bounded in-memory pagination (`displayLimits` per section,
  reset on every refresh).
- **UI** (`feature/home/`): full `HomeScreen` rewrite (top bar, location/
  radius row, offline banner, category chips, five feed sections each with
  Loading/Content/Empty/Error rendering, pull-to-refresh, location-selector
  `ModalBottomSheet`, report `AlertDialog`), `EventCard`/`SpecialCard`/
  `BusinessCard` (every field/state/action from `APP_SPEC.md`, merged
  accessibility descriptions, distinct save/sponsored/verified/cancelled/
  expired announcements), `FeedItemCard` (sealed-type dispatcher shared by
  Home's Recommended rail and `HomeSeeAllScreen`), `HomeLocationSheetContent`,
  `ReportDialog`. `HomeSeeAllScreen` reuses the *same* `HomeViewModel`
  instance (scoped to the `MainRoutes.Home` back-stack entry) instead of
  re-querying. `HomeDetailShellScreen` is a temporary, functional shell
  (Chunk 6 replaces it) that takes the tapped card's already-loaded title
  rather than re-fetching.
- **`core/common/ExternalIntents.kt`** — safe map/dial/browser/Sharesheet
  `Intent` builders (never assumes Google Maps is installed; `ACTION_DIAL`
  not `ACTION_CALL`; every launch guarded against no matching app).
- **Firestore**: `firestore.indexes.json` gained one real index —
  `businesses`: `status+geohash` — a genuine gap since Chunk 3 (the
  existing `status+category+geohash` index does *not* serve a query that
  skips the middle `category` field; every unfiltered nearby-business query,
  including this chunk's own "New Local Businesses"/default-chip Recommended
  mix, needed it). No `firestore.rules` changes were needed — the existing
  `status == 'published'`/`'active'` read gates already correctly support
  Home's public/authenticated read queries. Added rules-test coverage for
  removed/cancelled events, removed specials, sponsored-field protection on
  specials, and inactive businesses (`functions/test/rules/`).
- **Seed data** (`functions/scripts/seed-emulator-data.js`) expanded to 14
  events (8 categories, a today event, a weekend event, several future
  events, one sponsored, one overnight/crosses-midnight, one outside the
  search radius, one expired, one cancelled, one draft), 7 specials
  (including a sponsored one, a free/no-original-price one, one outside the
  radius, one expired, one draft), 7 businesses (verified/unverified/
  suspended/inactive statuses, a recent one and an old one for "New on
  LocalBuzz", one outside the radius) — every name still carries "Sample"/
  "Demo". Verified idempotent (re-run twice against a live emulator, no
  errors) and read back document-by-document to confirm counts/fields.

## Chunk 5 architecture decisions (flagged for visibility)

33. **Date/recency filtering (Today/Weekend/active-specials/new-businesses)
    happens in memory over an already geohash-bounded, status-filtered
    batch, not as a further Firestore query clause** — Firestore can't
    combine a second range filter with the geohash range filter in one
    query. See `HOME_FEED.md` §2/§9.
34. **Pagination is bounded local-cache re-slicing, not a real cursor** —
    there's no way to build a persistent cursor over a distance-sorted,
    multi-bound-merged result set. `HomeViewModel` keeps the full ranked
    batch (up to the 60-item fetch cap) in memory and `LoadMore` just
    reveals more of it. See `HOME_FEED.md` §8.
35. **`Save`/`Report`/`ShareItem`/`OpenDirections`/`OpenEvent`/`OpenSpecial`/
    `OpenBusiness` are `HomeUiAction`s used only for analytics logging** —
    the actual Android `Intent`/navigation side effect is performed by the
    Composable (which has a `Context`/`NavController`, deliberately never
    threaded into `HomeViewModel`), dispatched alongside the action.
36. **`ChangeDiscoveryLocation`/`ChangeDiscoveryRadius`/"set as default"/
    recents are one cohesive `HomeLocationController` class, not five
    single-method use-case classes** — they share the same store and
    orchestration; splitting them further would have been ceremony over
    substance, consistent with this project's stated aversion to premature
    abstraction.
37. **`SaveItem`/`UnsaveItem`/`ReportItem` call their repositories directly
    from `HomeViewModel`**, not through a dedicated use-case class each —
    each is a single pass-through call with no additional logic.
38. **Business category matching (category chips → `Business.category`) is
    a best-effort exact string match**, since `Business.category` is still a
    free-form string with no enforced taxonomy (that arrives with Chunk 8's
    Business management). Documented as a known limitation, not silently
    assumed to work.
39. **`HomeSeeAllScreen` and card-tap detail shells are registered on the
    same `NavHost` as `MainRoutes.Home`** (not a nested sub-graph)
    specifically so `navController.getBackStackEntry(MainRoutes.Home)` can
    locate the still-on-the-back-stack Home entry and reuse its
    `HomeViewModel` instance.

## Chunk 5 verification (commands run, this environment)

```text
cd functions
npm run lint                                -> 0 problems
npm run build                               -> success
npm test                                    -> 7/7 passed (unchanged --
                                                no new plain-unit-test
                                                Functions logic this chunk)
npm run test:rules (real Firestore+Storage
   emulators, maxWorkers: 1)                -> 136/136 passed, 14/14 suites
                                                (was 129/14 post-Chunk-4;
                                                +7 new tests: 3 events +
                                                2 specials + 2 businesses)

node functions/scripts/seed-emulator-data.js
   (against a real Firestore emulator)      -> seeded 14 events, 7 specials,
   7 businesses (up from 3/2/2) -- verified idempotent (re-ran cleanly) and
   read back every document's id/status to confirm counts and field shapes

./gradlew test lint assembleDebug           -> BUILD SUCCESSFUL, 109
   actionable tasks
```

**Android unit tests: 271/271 passed, 0 failures** (was 209 post-Chunk-4;
+62 new this chunk): `HomeDateRangesTest` (11, incl. a real DST-crossing
weekend), `HomeFeedRankerTest` (8), `SponsoredPlacementPolicyTest` (6),
`DistanceFormatterTest` (4), `PriceFormatterTest` (6),
`SpecialPriceFormatterTest` (5), `BusinessHoursCalculatorTest` (9, incl.
overnight intervals and a special-hours override), `HomeViewModelTest`
(rewritten from the Chunk 1 placeholder, 15 cases: initial load, no-
location empty state, partial/total section failure, offline-cached vs.
offline-no-cache, Pro-vs-free sponsored visibility, category/radius
changes, optimistic save + rollback, report-reason validation + success,
bounded pagination reveal, concurrent-refresh guard) — plus every
carried-over Chunk 1–4 suite still passing unchanged.

**Lint: 0 errors, 51 warnings** — identical count to the Chunk 4 baseline.
Found and fixed 4 new `UseKtx` warnings in the first pass (`ExternalIntents.kt`
using `Uri.parse(...)` instead of the `.toUri()` KTX extension); re-verified
after the fix that Chunk 5 contributes zero net-new warnings (the 2
remaining `UseKtx` instances predate this chunk, in `AccountStatusScreen.kt`
and `OnboardingViewModel.kt`).

**`assembleDebug`**: produced `app/build/outputs/apk/debug/app-debug.apk`
(35.4 MB).

**Compose instrumented tests**: `HomeScreenTest.kt` written (top bar,
notification icon, location-selector open, category chip render/select,
section headers) following the exact `HiltAndroidRule` +
`createAndroidComposeRule<MainActivity>()` pattern of every prior
instrumented test in this repo. **Not executed** — confirmed by actually
running `./gradlew :app:compileDebugAndroidTestKotlin`, which fails with
the *exact same* pre-existing `AAPT: error: resource style/Theme.LocalBuzz
not found` documented in this file's Known Issues since Chunk 4. This
predates Chunk 5 (every instrumented test file in the repo is blocked by
it, not just Home's), so it's flagged here again rather than silently
worked around.

## Post-Chunk-4 change — real Firebase project connected, Spark-plan provisioning

Two changes made after Chunk 4 landed, both verified in this environment:

1. **A real Firebase project is now connected** — `local-buzz-48850`.
   Android apps registered for both `com.localbuzz.app` (release) and
   `com.localbuzz.app.debug` (the debug build's `applicationIdSuffix`,
   discovered as a real gap when `assembleDebug` failed with "No matching
   client found for package name 'com.localbuzz.app.debug'" the first time
   a real `google-services.json` existed) — each with its debug-keystore
   SHA-1/SHA-256 registered. Email/Password and Google sign-in providers
   enabled; OAuth consent (Google Auth Platform) auto-configured to
   "In production" / External, which needs no test-user allowlist for the
   non-sensitive scopes this app requests. Firestore created (production
   mode, `us-central1`). `app/google-services.json` is in place, embedding
   both app entries. Firebase CLI (`functions/node_modules/.bin/firebase`)
   is logged in and `.firebaserc` points at `local-buzz-48850`.
   Storage and Cloud Functions are **not yet deployed** — both require the
   Blaze plan, which this project intentionally isn't on (see next point).
   App Check is still unregistered (unchanged from Chunk 4).

2. **Account provisioning reverted from a trusted Cloud Function to a
   validated client-side create**, so registration/sign-in work without
   ever needing the Blaze plan. Cloud Functions (any Cloud Function at
   all, even a trivial one) require Blaze — Firebase Authentication itself
   does not. Chunk 4's `provisionUserProfile` callable is kept in the repo,
   unused, as a drop-in replacement for this path if/when the project
   upgrades to Blaze (see its updated doc comment). Changed:
   - `firestore.rules` — `users/{uid}` and `publicProfiles/{uid}` `create`
     rules changed from `if false` back to a validated
     `isOwner(uid) && <every privileged field pinned to its only safe
     value>` rule (matching Chunk 3's original shape, before Chunk 4
     tightened it).
   - `UserRepositoryImpl.provisionUserIfMissing` now runs a client-side
     Firestore transaction (get both docs, create whichever is missing)
     instead of calling the Cloud Function — same idempotency guarantee,
     using the already-existing `userAccountCreateMap`/
     `publicProfileCreateMap` mappers. Needed adding `Lazy<FirebaseAuth>`
     to the constructor (to read the signed-in `uid`/`email`) and removing
     `Lazy<FirebaseFunctions>`.
   - Deleted `data/datasource/functions/FirebaseFunctionsSupport.kt`
     (the generic `callableCall` helper) — dead code once its only caller
     was gone; `FirebaseHealthRepositoryImpl`'s `healthCheck` call is
     independent and untouched.
   - `functions/test/rules/users.rules.test.ts` /
     `publicProfiles.rules.test.ts` — flipped the "client cannot create"
     tests to "client can create with a valid payload", added new tests
     for every privileged-field-tampering attempt on create (`roles`,
     `accountStatus`, `onboardingComplete`, `isBusinessOwner`,
     `supporterBadge`, non-null `bio` on create, creating for another
     uid).
   - `SECURITY.md` §1.1 and `DATA_MODEL.md` §12 updated to describe the
     reverted model.

   **Verification (this environment):**
   ```text
   cd functions
   npm run lint                                -> 0 problems
   npm run build                               -> success
   npm run test:rules (real Firestore+Storage
      emulators)                               -> 129/129 passed, 14/14
                                                   suites (was 123/123 —
                                                   +6 new create-validation
                                                   tests)

   ./gradlew test lint assembleDebug           -> BUILD SUCCESSFUL, 109
      actionable tasks (56 executed, 1 cached, 52 up-to-date)
   ```
   Android: **209/209 unit tests passed, 0 failures** (unchanged count —
   no new Kotlin unit test file added, existing suites still cover
   `UserRepositoryImpl` indirectly via `OnboardingViewModelTest`/
   `AppStartStateRepositoryTest` fakes). Lint: **0 errors, 51 warnings**
   (identical to the Chunk 4 baseline — no new warnings).
   `app/build/outputs/apk/debug/app-debug.apk` produced (35.3 MB), built
   against the real `google-services.json` for the first time.

## Chunk 4 summary

- **Domain layer**: `AuthUser`, `AuthState`, `SignInMethod`,
  `EmailVerificationState`, `OnboardingProgress`, `LocationSelection` (+
  `LocationSource`, `LocationAccuracyCategory`), `LocationPermissionState` (+
  `LocationFetchResult`), `InterestCategory` (12 stable IDs, a deliberately
  separate taxonomy from `EventCategory` — see that file's doc comment),
  `GenderOption`. `DomainError` gained 7 auth-specific cases
  (`InvalidCredentials`, `EmailAlreadyInUse`, `WeakPassword`, `UserDisabled`,
  `TooManyRequests`, `RequiresRecentLogin`, `Cancelled`). New pure-logic
  validators: `domain/validation/AuthValidation.kt`,
  `domain/validation/OnboardingValidation.kt` (both unit-tested directly,
  no Android dependency).
- **`AuthRepository` / `FirebaseAuthRepositoryImpl`** — every method from
  the spec (`observeAuthState`, register/sign-in/Google-sign-in, email
  verification, password reset, sign-out, delete account, reauthenticate ×2,
  `currentUser()`). `FirebaseErrorMapper.kt` extended to map
  `FirebaseAuthException` subclasses, `FirebaseFunctionsException`, and
  `StorageException` alongside the existing Firestore mapping — one shared
  `toDomainError()` for every Firebase SDK now.
- **Trusted account provisioning**: `functions/src/functions/provisionUserProfile.ts`
  (callable, idempotent via a Firestore transaction, Admin SDK) is now the
  only writer of `users/{uid}`/`publicProfiles/{uid}` creation.
  `firestore.rules` tightened accordingly (`create: if false` on both,
  update rules unchanged) — a real, tested behavior change from Chunk 3;
  see `SECURITY.md` §1.1. Called by the Android app right after email
  registration succeeds and after every Google sign-in.
- **Google Sign-In**: `core/auth/GoogleWebClientId.kt` (runtime
  `Resources.getIdentifier` lookup, never a compile-time `R.string`
  reference — preserves this project's "compiles with no
  `google-services.json`" invariant), `GoogleSignInController` (Credential
  Manager + the `googleid` library, the only place a Credential Manager
  type is touched), `GoogleSignInButton` (shared by Sign In/Create Account).
- **App-start routing**: `AppStartDestination` expanded from 3 to 6 values
  (`AUTHENTICATION`, `VERIFY_EMAIL`, `ONBOARDING`, `MAIN`, `ACCOUNT_STATUS`,
  `DELETION_PENDING`). `AuthAppStartStateRepository` replaces Chunk 1's
  `DefaultAppStartStateRepository`, composing `AuthRepository.observeAuthState()`
  with `UserRepository.observeUserAccount()` (only while signed in and
  verified) via `flatMapLatest`. Every top-level transition in the app
  (sign-in success, registration success, email verified, onboarding
  completed, sign-out) routes back through `SplashRoute` with the entire
  back stack cleared (`navigateToSplashAndResolve()`,
  `core/navigation/NavigationExtensions.kt`) rather than each screen
  choosing its own next destination — Splash is the only place that ever
  does, which is what makes "no navigation loops" and "no Back reveals
  authenticated content after sign-out" straightforward to reason about.
- **Location layer**: `core/location/FusedLocationProvider.kt` (real
  Play Services one-shot fix, last-known-first, never continuous updates),
  `AndroidGeocoderRepository` (search + manual + reverse geocoding via the
  platform `Geocoder`, checks `Geocoder.isPresent()`), `DefaultTimezoneResolver`
  (falls back to the device timezone — no reliable offline coordinate→IANA
  API exists, an explicitly sanctioned limitation), `AndroidLocationRepository`
  (the onboarding-facing composition of all three).
- **Onboarding rebuild** (all 8 steps, `feature/onboarding/`): Name/Photo
  (Android Photo Picker, no broad media permission), Location (device via
  runtime permission + `shouldShowRequestPermissionRationale` for
  denied-vs-permanently-denied, search, manual entry, explicit "set location
  later"), Search Radius (5/10/25/50/custom), Interests (12-category grid,
  select all/clear), Optional Details (date-of-birth picker + gender, both
  skippable, never copied to any public document), Notifications (9
  category toggles + `POST_NOTIFICATIONS` runtime request on API 33+, never
  blocking), Review (new step — summary + per-section Edit links), Completion
  (triggers the real write on entry, retries safely on failure, only then
  shows "Start Exploring"). `OnboardingDraftStore` (DataStore, one JSON blob
  per uid via `data/local/OnboardingDraftDto.kt` — kept out of `domain/model`
  so `kotlinx.serialization` never touches the domain layer) persists the
  draft across full app restarts; a Hilt ViewModel already survives
  configuration changes on its own, so `SavedStateHandle` wasn't layered on
  top of that redundantly — see `OnboardingViewModel.kt`'s doc comment.
- **`UserRepository.completeOnboarding`** — the one atomic write Completion
  performs: a Firestore *transaction* (not just a batch), so it can read
  `private/profile` first and only stamp `createdAt`/`schemaVersion` the
  first time that document is written, never re-stamping on a retry.
  Updates `private/profile`, `publicProfiles/{uid}`, and
  `users/{uid}.onboardingComplete = true` (last) in one call.
- **Profile image upload**: `FirebaseProfileImageRepositoryImpl` — two-pass
  sampled decode (bounds first, then a sized decode, so a huge original is
  never fully loaded before scaling), iterative JPEG-quality reduction to
  stay under the existing 5 MB Storage cap, UUID filename, upload progress
  callback. No Storage rules change needed (the path was already
  owner-writable from Chunk 3).
- **`SessionCoordinator`** (`core/auth/`) — the one place sign-out logic
  lives (Firebase sign-out + clear the onboarding draft); every "Sign out"
  action in the app (Account screen, Verify Email's "Change account",
  Account Status screen) now goes through it instead of calling
  `AuthRepository.signOut()` directly. `MainScreen`/`mainGraph` gained an
  `onSignedOut` callback threaded from the *root* NavHostController down
  into the nested Main-graph NavHost, since `MainScreen` owns its own
  separate `NavController` that has no route back to `SplashRoute` — a real
  bug caught while wiring Account's sign-out action, not a hypothetical one.
- **New screens**: `AccountStatusScreen`/`AccountStatusViewModel` (shared by
  both `AccountStatusRoute` and `DeletionPendingRoute` — observes the live
  account document itself rather than trusting a value passed at navigation
  time, so it can't go stale if an admin lifts a suspension while the
  screen is open).
- **Dependencies added**: `androidx.datastore:datastore-preferences` (1.1.7),
  `org.mockito.kotlin:mockito-kotlin` (5.4.0, test-only — needed to mock
  `FirebaseUser`'s abstract-class surface for `AuthUserMapperTest`, the one
  place this codebase couldn't just construct a real instance or use a
  hand-written fake).

## Chunk 4 architecture decisions (flagged for visibility)

1. **Provisioning via a callable Cloud Function, not an Auth trigger** —
   matches the spec's own stated preferred approach; keeps provisioning
   synchronous from the Android app's point of view (call it, then proceed)
   rather than racing an eventually-consistent trigger.
2. **Onboarding completion is a client-side Firestore *transaction*, not a
   new Cloud Function** — the three documents touched are all owner-scoped
   with rules that already allow every field being written; a transaction
   gives the same atomicity a dedicated Function would, plus the
   read-before-write needed to avoid re-stamping `createdAt`.
3. **Google Sign-In's Web client ID is resolved at runtime, never a
   compile-time `R.string` reference** — see the Google Sign-In bullet
   above.
4. **`AppStartDestination` grew from 3 to 6 values**, and every screen
   bounces through Splash for the next destination instead of choosing one
   itself (decision #13 from Chunk 1 — "`AppStartStateRepository` is the
   only seam Splash depends on" — extended so it's also the only *router*,
   not just the only *resolver*).
5. **No guest/anonymous auth** — omitted per the spec's own instruction
   rather than shipping a dead "Continue as guest" button.
6. **Android Photo Picker only, no camera capture** — no `CAMERA` permission,
   no broad media/storage permission anywhere in the manifest.
7. **`OnboardingDraftStore` is an interface + `AndroidOnboardingDraftStore`
   impl**, not a single concrete DataStore-backed class — purely so
   `OnboardingViewModel` is unit-testable with a plain in-memory fake
   instead of needing Robolectric just to exercise a real DataStore.

## Chunk 4 — versions added

| Component | Version | Notes |
|---|---|---|
| `androidx.datastore:datastore-preferences` | 1.1.7 | Onboarding draft persistence (`OnboardingDraftStore`). |
| `org.mockito.kotlin:mockito-kotlin` | 5.4.0 | Test-only; pulls in Mockito 5.x (inline mock maker bundled by default) — used only for `FirebaseUser`, which has no practical hand-written-fake path given its abstract-class surface. |

## Chunk 4 verification (commands run, this environment)

```text
cd functions
npm run lint                                -> 0 problems
npm run build                               -> success
npm test                                    -> 7/7 passed (unchanged — no
                                                new plain-unit-test Functions
                                                logic beyond provisionUserProfile,
                                                which is Firestore-backed and
                                                tested under test:rules instead)
npm run test:rules (real Firestore+Storage
   emulators, maxWorkers: 1)                -> 123/123 passed, 14/14 suites
                                                (was 116/13 in Chunk 3; +7
                                                tests / +1 suite for
                                                provisionUserProfile.test.ts,
                                                plus the two existing
                                                users/publicProfiles create
                                                tests updated to assert the
                                                new deny-create behavior)

./gradlew test lint assembleDebug           -> BUILD SUCCESSFUL, 105
   actionable tasks (34 executed, 1 cached, 70 up-to-date)
```

**Android unit tests: 209/209 passed, 0 failures, 0 ignored** (both `debug`
and `release` unit-test variants) — includes every new suite this chunk:
`FirebaseErrorMapperTest` (extended, 29 cases), `AuthUserMapperTest` (7),
`FirebaseAuthRepositoryImplTest` (7), `AppStartStateRepositoryTest`
(rewritten against `AuthAppStartStateRepository`, 11 cases),
`AuthValidationTest` (15), `OnboardingViewModelTest` (rewritten, 14 cases
covering step transitions, location denied/resolved/deferred, interest
toggling, optional-details validation, notification-permission denial,
completion success/failure/retry, and draft restoration) — plus every
carried-over Chunk 1–3 suite still passing unchanged.

**Lint: 0 errors, 51 warnings.** Found and fixed 2 real errors on the first
run — `MissingPermission` on `FusedLocationProvider.kt`'s two Play Services
calls (lint doesn't trace the permission check through a separate helper
method back to the call site, a documented false positive for this exact
shape; suppressed with a comment explaining why the check is actually
correct). One new warning (`DiscouragedApi` on `GoogleWebClientId.kt`'s
`getIdentifier` call) is expected and suppressed with justification — the
deliberate design in decision #3/#30 above. Verified the remaining warning
count against Chunk 3's 47: the delta is version-freshness noise
(`GradleDependency`/`NewerVersionAvailable` for the two new dependencies
plus normal drift) and the two intentional, justified suppressions above —
no new unaddressed issues.

**`assembleDebug`**: produced `app/build/outputs/apk/debug/app-debug.apk`
(33 MB).

**Functions**: lint/build/test all clean; 123/123 rules tests passed
against the real Firestore + Storage emulators.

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
- **A real Firebase project (`local-buzz-48850`) is now connected** — see
  "Post-Chunk-4 change" above. `app/google-services.json` exists for both
  `com.localbuzz.app` and `com.localbuzz.app.debug`, Email/Password +
  Google providers are enabled, SHA-1/SHA-256 fingerprints are registered
  for both apps, and OAuth consent is configured. Still outstanding: no
  AVD/physical device has actually run the app against this real project
  yet (no Android repository call has been exercised through a running
  Android app/emulator in this environment — same limitation noted since
  Chunk 1), and Storage/Cloud Functions remain undeployed pending a Blaze
  upgrade.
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

- **`compileDebugAndroidTestKotlin`'s resource-linking step fails in this
  environment** — `processDebugAndroidTestResources` errors with `AAPT:
  error: resource style/Theme.LocalBuzz not found` regardless of whether
  the theme reference in `app/src/androidTest/AndroidManifest.xml` is
  qualified or not. This is a newly-discovered, pre-existing gap (not
  introduced by this chunk — no Chunk 1–3 file touches this), distinct from
  the already-documented "no AVD available" limitation: it means the
  instrumented test *APK itself* doesn't currently build in this
  environment, not just that it can't run on a device. Every instrumented
  test file in `app/src/androidTest/` (`AuthNavigationTest.kt`,
  `OnboardingNavigationTest.kt`, `AccountNavigationTest.kt`,
  `BottomNavigationTest.kt`, `SplashScreenTest.kt`) was updated to match
  this chunk's real screens and reads as correct, but none of them have
  been compiled or run — flagging this honestly rather than claiming
  otherwise. Worth investigating as its own follow-up (likely an AGP/AAPT2
  test-resource-linking configuration issue, not a code bug).
- Google Sign-In is code-complete and all its Console prerequisites now
  exist (real project, registered SHA fingerprints, OAuth consent — see
  "Post-Chunk-4 change" above) but is still not live-tested — no
  AVD/physical device is available in this environment, and Credential
  Manager's Google flow cannot be simulated against the Auth emulator. See
  `AUTH_SETUP.md` §8.
- None blocking beyond the above. AGP 9.x migration is a deliberate,
  documented deferral (see decision note above), not an oversight.
- App Check is installed/configured in code for both build variants but
  **not yet registered in the (now-connected) `local-buzz-48850` project**.
  Tracked as an open task — see `FIREBASE_SETUP.md` §7.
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

New for Chunk 4:

26. **Account provisioning moved server-side** — `provisionUserProfile`
    (trusted callable) is now the only writer of `users/{uid}`/
    `publicProfiles/{uid}` creation; `firestore.rules` denies client
    `create` on both outright. See `SECURITY.md` §1.1.
27. **Onboarding completion is a client-side Firestore transaction, not a
    new Cloud Function** — see the Chunk 4 architecture decisions section
    above for the full reasoning.
28. **Every top-level navigation transition bounces through `SplashRoute`**
    rather than each screen choosing its own next destination — extends
    decision #13 so `AppStartStateRepository`/`AuthAppStartStateRepository`
    is the only *router*, not just the only *resolver*.
29. **`MainScreen` needs its `onSignedOut` callback threaded in from the
    root `NavHostController`**, not derived from its own nested one — a
    real bug (not hypothetical) caught while wiring Account's sign-out
    action: `MainScreen` owns a separate `NavController` for the 5 bottom-nav
    tabs, which has no route back to `SplashRoute` (that only exists on the
    root graph). Any future screen inside the Main graph that needs to
    reach Splash/Auth needs the same threaded-callback treatment, not a
    direct `navController.navigate(SplashRoute)` call.
30. **Google Sign-In's Web client ID is resolved by resource name at
    runtime** (`Resources.getIdentifier`), never a compile-time `R.string`
    reference — preserves the "compiles with no `google-services.json`"
    invariant established in Chunk 1/2. See `AUTH_SETUP.md` §5.
31. **`OnboardingDraftStore` is an interface**, not a single concrete
    DataStore-backed class — purely for `OnboardingViewModel`'s
    testability (a plain in-memory fake, no Robolectric needed).
32. **`mockito-kotlin` added as a test-only dependency** — the one place
    this codebase's existing patterns (real/reflective instances, hand-
    written fakes) weren't practical: mocking `FirebaseUser`'s abstract-
    class surface for `AuthUserMapperTest`.

New post-Chunk-4:

33. **Account provisioning reverted from a trusted Cloud Function to a
    rules-validated client-side create** — the project runs on the free
    Spark plan (no billing upgrade), which cannot deploy Cloud Functions at
    all; Firebase Authentication itself has no such restriction. See
    "Post-Chunk-4 change" above and `SECURITY.md` §1.1. Revisit (swap
    `firestore.rules`' `create` back to `if false`, point
    `UserRepositoryImpl` back at the kept-but-unused `provisionUserProfile`
    callable) once/if the project upgrades to Blaze.
34. **A second Firebase Android app is registered for
    `com.localbuzz.app.debug`**, separate from the release
    `com.localbuzz.app` one — `app/build.gradle.kts`'s debug build type
    applies `applicationIdSuffix = ".debug"`, so the debug variant's real
    application ID never matches a `google-services.json` entry scoped only
    to the release ID. A real, not hypothetical, `assembleDebug` failure
    ("No matching client found for package name 'com.localbuzz.app.debug'")
    caught this the first time a real `google-services.json` existed in
    this repo. Both Firebase apps share the same debug-keystore SHA-1/
    SHA-256 (one physical keystore, two registered package names).

## Phase list (overall project roadmap)

- [x] **Phase 0** — Planning
- [x] **Phase 1** — Native Android foundation
- [x] **Phase 2** — Firebase project and emulator setup
- [x] **Phase 3** — Firestore schema and security rules
- [x] **Phase 4** — Authentication and onboarding
- [x] **Phase 5** — Home discovery feed
- [x] **Phase 6** — Details and saved items (this chunk)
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
"Chunk 7: implement Explore — search, filter chips, a full filters bottom sheet (category/date/price/distance/accessibility/specials-only), list/map segmented results, map mode with clustered category-colored markers, sort (relevance/distance/date/popularity), recent searches, and suggested categories — reusing Home's location selector and discovery cards."
