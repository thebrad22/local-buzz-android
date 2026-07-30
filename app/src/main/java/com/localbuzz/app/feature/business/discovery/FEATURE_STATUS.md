# Business Discovery — status

Gemini-powered discovery of local businesses not yet registered on
LocalBuzz — the business counterpart to `GEMINI_EVENT_DISCOVERY.md`'s event
discovery, built the same way: grounded web search → structured extraction
→ server-side factuality validation → cache/quota → Android UI. See that
doc for the shared architecture pattern; this file only covers what's
specific to businesses.

## What's built

- **Backend** (`functions/src/{contracts,services,functions}/*businessDiscovery*`,
  `functions/src/functions/gemini/discoverExternalBusinesses.ts`): full
  mirror of the event-discovery pipeline, plus one addition events don't
  need — `excludeRegisteredBusinesses.ts`, which drops any discovered
  candidate matching an already-registered `active` business (by normalized
  name + proximity). Quota tracked independently of event discovery via its
  own `businessDiscoverySearchCount` field on the shared `aiUsage` doc.
  Exported from `functions/src/index.ts` (not deployed — Spark plan, same
  as every other callable in this repo). 53 test suites / 378 tests pass via
  `npm run test:rules` (includes the new `test/businessDiscovery/` suite).
- **Android**: `domain/usecase/businessDiscovery/`, `data/repository/ExternalBusinessDiscoveryRepository(.kt/Impl.kt)`,
  `data/datasource/businessdiscovery/BusinessDiscoveryFunctionsMapper.kt`,
  and a self-contained `feature/business/discovery/` flow (Setup → Results →
  Detail, one shared ViewModel). Category/radius filters are inline on the
  Setup screen rather than a separate Filters screen (businesses only have
  two filter dimensions — not enough to warrant a second screen, unlike
  events' four).
- **Claim flow**: "Claim this business" is a pure navigation action —
  `BusinessManagementRoutes.RegisterBusiness` gained optional `prefill*`
  fields, and `RegisterBusinessViewModel` applies them (only when no draft
  is being resumed) via a new `RegisterBusinessPrefill` helper. No new
  Cloud Function, no new `Business` schema fields — the wizard that opens
  is the exact same one any other registration goes through, still starting
  `unverified`/`draft`.
- **Explore integration**: `ExploreDiscoverBusinessesPrompt.kt`, a single
  opt-in card at the bottom of Explore's results (both `Content` and
  `Empty` states) — not merged into `FeedItem`'s sort/filter/relevance
  pipeline (see scope decision below). Seeded from `ExploreUiState.activeLocation.geo`,
  a field added to `ExploreActiveLocationUi` for this purpose (previously
  Explore's UI state only carried a location *label*, not its coordinates).
- **Wiring**: `businessGraph` (the full-featured registration wizard) and
  `businessDiscoveryGraph` are now both registered in `MainScreen.kt`'s
  `NavHost` — additive, alongside the pre-existing `businessScreens()`
  placeholder graph (different route types, no collision). This is the
  first time `businessGraph`/`RegisterBusinessScreen`/`RegisterBusinessViewModel`
  (as opposed to the older placeholder under `feature/business/RegisterBusinessScreen.kt`)
  have been reachable from the running app at all.

## Verification performed

- `cd functions && npm run lint && npm run build && npm test && npm run test:rules` — all pass.
- `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest :app:assembleDebug :app:lintDebug` —
  compiles clean, new tests pass, zero new lint issues. 12 pre-existing,
  unrelated failures in `AppConfigContractTest`/`PublicProfileMapperTest`/
  `AccountViewModelTest`/`AccountDeletionViewModelTest`/`EditProfileViewModelTest`/
  `LocationSettingsViewModelTest`/`UserDetailViewModelTest` were confirmed
  pre-existing (untouched, unmodified, tracked files) before concluding they
  weren't caused by this work.
- **Not verified live on-device end-to-end.** This debug build's Firebase
  config points at the local Firestore/Auth/Storage emulators (`10.0.2.2`),
  reachable only from an Android Virtual Device on the same machine — a
  real physical phone (this session used a connected Pixel 10 Pro) can't
  reach it regardless of its own network state (confirmed: WiFi + LTE both
  validated). The app's Home screen shows the same "You're offline" state
  for every feature on that device, not something specific to this one.
  Live verification of the Explore prompt → search → claim → prefilled
  wizard flow still needs either an AVD run or pointing a build at a real
  Firebase project.

## Known, deliberate scope decisions

Same three documented in the implementation plan this feature was built
from:

1. Discovered businesses are never merged into `FeedItem`'s sort-filter-
   relevance pipeline — a single opt-in Explore prompt card instead.
2. The claim flow has no duplicate-claim protection beyond what plain
   registration already lacks (no uniqueness enforcement in
   `firestore.rules` either way).
3. No separate admin-review queue for claimed businesses — they go through
   the same verification-request pipeline as any other registration.

## Integration notes for whoever picks this up next

- The category mapping from discovery categories to `BusinessCategory`
  (`BusinessDiscoveryNavigation.kt`'s `discoveryToBusinessCategoryValue`) is
  a best-effort many-to-one mapping (`"restaurant"`/`"cafe"` → `"food"`,
  etc.) — not a 1:1 taxonomy match, documented inline.
- `excludeRegisteredBusinesses.ts` scans up to 500 `active` businesses
  within a generous straight-line bound rather than a true geohash-radius
  query (no TypeScript port of `Geohash.queryBounds()` exists in
  `functions/`) — fine at this project's current data scale; revisit if the
  `businesses` collection ever grows large enough for that scan to matter.
