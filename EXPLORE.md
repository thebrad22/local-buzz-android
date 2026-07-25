# LocalBuzz — Explore (Chunk: Explore search and map)

Companion to `APP_SPEC.md` §4.2, `DATA_MODEL.md`, `SECURITY.md`, `HOME_FEED.md`,
and `DETAIL_SCREENS.md`. Covers the Explore search/filter/sort/map experience
built in this chunk: architecture, search strategy, pagination, destination
selection, map mode, and known limitations.

---

## 1. Screen structure and navigation

Five routes, all registered by `feature/explore/ExploreNavigation.kt`'s
`exploreScreen(navController)`:

```text
MainRoutes.Explore   -- landing: search field, recent searches, suggested
                         categories, shortcuts, trending nearby
ExploreRoutes.Results -- header (query, location, count, filter/sort/list-map),
                         list mode
ExploreRoutes.Filters -- dedicated filter screen (not a bottom sheet)
ExploreRoutes.Map     -- Google Maps Compose map mode
ExploreRoutes.Destination -- destination search/current-location/manual/recents
```

Every sub-route shares one `ExploreViewModel` instance scoped to the
`MainRoutes.Explore` back-stack entry (`navController.getBackStackEntry(MainRoutes.Explore)`,
keyed via `remember(currentEntry)` per the calling composable's own entry --
mirrors `feature.home.HomeNavigation`'s identical pattern and satisfies the
`UnrememberedGetBackStackEntry` lint rule the same way Home's code does).

### Architecture decision: no `exploreGraph(onOpenEvent, onOpenSpecial, onOpenBusiness)`

This chunk's original brief asked for a
`fun NavGraphBuilder.exploreGraph(navController, onOpenEvent, onOpenSpecial, onOpenBusiness)`
function for "the integration agent" to register later. Ground truth in this
working tree is different: `MainRoutes.Explore` **is already registered**
in `core/navigation/MainScreen.kt` via `exploreScreen(navController)` --
matching the actual, already-existing function name/signature -- and
`EventDetailRoute`/`SpecialDetailRoute`/`BusinessDetailRoute`/`ReportRoute`
(Chunk 6, `DETAIL_SCREENS.md`) are **already registered on that same flat
`NavHost`**. That means:

- Keeping the existing `exploreScreen(navController: NavHostController)`
  signature (not renaming to `exploreGraph(...)` with extra callback
  params) is required for `MainScreen.kt` to keep working as-is -- and
  since `MainScreen.kt`/the root `NavHost` are out of this chunk's file
  ownership, this wasn't a choice, it was the only signature that compiles
  against the existing call site.
- Card-tap/marker "View details" navigation calls
  `navController.navigate(EventDetailRoute(id))` etc. **directly**, exactly
  like `feature.home.HomeNavigation` already does -- no callback threading
  needed, and no further "integration" step required for detail navigation.
- `ExploreRoutes` (the four sub-route types) are declared locally in
  `feature/explore/ExploreNavigation.kt`, not in the central
  `core.navigation.AppRoutes.kt` -- Navigation Compose's type-safe
  `composable<T>()` only requires `T` to be `@Serializable`, not declared
  in any particular file.

## 2. Reused UI

Explore's result list/trending rail/map selected-card render the exact same
`FeedItem` sealed model and `EventCard`/`SpecialCard`/`BusinessCard`/`FeedItemCard`
Home already built (`feature.home.model.FeedItem`,
`feature.home.component.*`) -- no parallel card model was created. Save/
share/directions/report wiring (`feature/explore/ExploreCardSupport.kt`)
mirrors `HomeViewModel`'s documented split: the ViewModel only logs
analytics for share/directions, the Composable (which has a real `Context`)
performs the actual `Intent` (`core.common.ExternalIntents`,
`feature.home.format.HomeShareTextBuilder`, both reused unchanged). Report
taps navigate straight to the existing global `ReportRoute(entityType, entityId)`
(Chunk 6) rather than rebuilding Home's in-place `ReportDialog`/
`ReportSheetUiState` machinery.

`feature.home.format.BusinessHoursCalculator` is reused unchanged for the
open-now filter.

## 3. Search architecture

Firestore is not a full-text search engine. Two interfaces, per the brief:

- `core.search.ExploreSearchDataSource` -- the swappable backend. Today's
  only implementation (`data.datasource.explore.FirestoreExploreSearchDataSource`)
  **composes the existing geohash-bounded `EventRepository`/
  `SpecialRepository`/`BusinessRepository` nearby-query methods** rather
  than re-implementing `GeoQueryExecutor` calls directly against Firestore
  a second time -- that logic (bounds, merge-by-id, exact Haversine filter,
  sort, cap) is already correct and already covered by Chunk 3/5's rules
  and repository tests. A future Algolia/Typesense/Meilisearch-backed
  implementation could satisfy this same interface with zero change to
  `ExploreRepositoryImpl` or any filtering/ranking/UI code -- no such
  provider is configured by this chunk.
- `domain.usecase.explore.ExploreRepository` -- the domain-facing
  orchestrator (`ExploreRepositoryImpl`, `data/repository/`). Only queries
  the collections the selected result types actually ask for, concurrently,
  mirroring `LoadHomeFeedUseCase`'s one-fetch-per-collection pattern.

### Why text matching happens in memory, not as a Firestore query

Every `Event`/`Special`/`Business` already has a `normalizedTitle`/
`normalizedName` field (written at create time), so in principle a second
Firestore range filter (`normalizedTitle >= q`, `< q + `) could serve
prefix search server-side. Two things rule that out for this chunk:
Firestore can't combine a second range filter with the geohash range filter
in one query without a new composite index, and this chunk's file-ownership
boundary explicitly excludes `firestore.indexes.json`. So text/prefix
matching (`domain.usecase.explore.QueryNormalizer`), date/price/family/
verified/source-backed/open-now filtering (`ExploreResultFilter`), and
local relevance scoring (`ExploreRelevanceScorer`) all happen **in memory
over the already geohash-bounded, status-filtered batch** -- the exact same
architecture `HOME_FEED.md` §2/§9 already uses for Today/Weekend date-window
filtering. This is **not** typo-tolerant, stemming, or fuzzy/semantic search
-- see `QueryNormalizer`'s doc comment -- and is never claimed to be.

### Filter/sort re-application without a network round-trip

`domain.usecase.explore.ExploreResultsBuilder` is the pure filter+sort step,
factored out of `SearchAndFilterExploreResultsUseCase` (which also performs
the network fetch). `ExploreViewModel` caches the last-fetched
`ExploreSearchBundle` + the query used to fetch it; a change that only
affects in-memory filtering (sort option, price/date/family/verified/
open-now/source-backed toggle, the text query itself) re-runs
`ExploreResultsBuilder.build` directly against that cached bundle -- no new
Firestore query. A change to result types, category, radius, or the active
destination re-runs the full `SearchAndFilterExploreResultsUseCase` (a real
fetch). This is what makes sort/quick-filter changes feel instant.

## 4. Pagination

Bounded re-fetch with a growing `limitPerType`, mirroring `HOME_FEED.md` §8's
documented precedent -- **not** a persistent cursor over a merged,
distance-sorted result set (Firestore has no such cursor concept, and a
per-geohash-bound `startAfter` can't be composed into one coherent page
boundary once bounds are interleaved by distance). `Load more` increases
`limitPerType` by `ExploreSearchQuery.PAGE_STEP` (20), capped at
`MAX_LIMIT_PER_TYPE` (90), and re-fetches. `hasMore` reflects the *raw*
fetched-match count against the requested limit, computed before any
in-memory filter trims it -- there may be more underlying data even when the
post-filter, on-screen count is small (documented, not silently hidden).
Every user-driven change that isn't itself a `LoadMore` resets
`limitPerType` back to the default before its next fetch/re-filter.

## 5. Destination selection

`domain.usecase.explore.ExploreDestinationController` +
`data.datasource.explore.ExploreDestinationStore` (its own DataStore,
`"explore_destination"`) are **entirely separate** from
`feature.home.usecase.HomeLocationController`/`data.local.HomeLocationStore`
and from the user's real onboarding-set default
(`PrivateProfile.homeGeo`/etc). Browsing another city in Explore never
overwrites Home's active location or the user's default unless they
explicitly confirm "Set as Default" (`ExploreDestinationController.setAsDefault`,
which writes through the same `UserRepository.updatePrivateProfile` call
`HomeLocationController.setAsDefault` uses, converging both features' "Set
as Default" actions on one source of truth). "Use current location" never
continuously tracks location -- one `LocationRepository.getCurrentDeviceLocation()`
call per tap, same contract Home's location selector already uses.

## 6. Map mode

Google Maps Compose (`com.google.maps.android:maps-compose`,
`com.google.android.gms:play-services-maps`) -- **the Gradle dependency
already exists** in `gradle/libs.versions.toml`/`app/build.gradle.kts`
("prepared for the location/maps chunk"), so this chunk didn't need to add
it. Markers are built directly from the same `FeedItem` list mode renders
(`ExploreCardSupport.toMapMarkers()`), never a separate query, bounded to 60
markers, colored by result type (azure=events, orange=specials,
violet=businesses). Marker tap selects it (bottom card with title/distance/
"View details"); map tap deselects. "Search this area"
(`ExploreUiAction.SearchThisArea`) appears once the camera has moved and
settled, re-running a full search centered on the panned viewport radius
without touching the user's chosen destination. "Recenter" resets the
camera to the active location. Location permission handling is delegated
entirely to `LocationRepository`/`ExploreDestinationController` -- the map
itself never requests permission.

`feature/explore/MapsAvailability.kt` reads the same
`com.google.android.geo.API_KEY` `<meta-data>` entry the Maps SDK itself
reads (via `PackageManager`, no `AndroidManifest.xml` edit needed) to detect
whether a real key is configured. If not, map mode shows a "Map setup
required" state with a "Switch to list" action instead of a blank or
crashing map -- list mode is fully functional either way. See
`feature/explore/INTEGRATION_REQUIREMENTS.md` for the exact manifest
metadata a future chunk/session needs to add.

## 7. State restoration

`feature/explore/ExploreStateHandleStore.kt` persists search query,
filters, sort, and display mode into a Hilt-injected `SavedStateHandle`
(a plain `Bundle` under the hood) using only primitive values -- no
`@Serializable` annotation was added to any `domain.usecase.explore` type,
matching this codebase's "domain models never touch a serialization
framework" convention (`OnboardingDraftDto`'s precedent). This is what
satisfies "state restoration after navigation and process recreation," not
just in-app back/forward navigation.

## 8. Recent searches

`data.datasource.explore.RecentSearchesStore` (DataStore,
`"explore_recent_searches"`) stores only search text, an approximate
destination label, the selected result type, and a timestamp -- never exact
coordinates. Capped at 10 entries (`RecentSearchEntry.MAX_ENTRIES`), deduped
by (text, result type), most-recent-first.

## 9. Known limitations

- **Text search is prefix/substring matching over an in-memory batch, not a
  server-side full-text index** -- see §3. No typo tolerance, stemming, or
  semantic/fuzzy matching is claimed.
- **Specials never join a business name in Explore** (unlike Home's
  best-effort join) -- `FeedItem.SpecialItem.businessName` is always `null`
  here, so `SpecialCard` shows its "Local business" fallback text. Adding
  the join would mean carrying the businesses batch into the specials
  construction path; not done this chunk to keep `ExploreResultsBuilder`
  simple, since Explore's specials aren't usually viewed alongside the same
  refresh's businesses the way Home's are.
- **Date-range and price-range custom filters use plain text fields**
  (`yyyy-mm-dd`, numeric), not a native `DatePickerDialog`/range slider --
  validated before Apply is enabled, but not the fanciest possible input UI.
- **Map mode has no marker clustering** (only a bounded count) and the
  selected marker isn't visually distinguished from the others (only its
  bottom card differs) -- acceptable at the current 60-marker cap.
- **"Search this area" re-fetches with the existing radius filter recentered
  on the camera position**, not a radius derived from the actual visible
  viewport/zoom level -- a real "visible bounds to radius" conversion is a
  reasonable follow-up.
- **The selected map result's mini-card only offers "View details"**, not
  the full save/share/directions/report action set list mode's cards have
  -- intentional, to keep that transient card compact.
- **No Algolia/Typesense/Meilisearch adapter is implemented** -- deliberately
  out of scope per this chunk's own instruction; `ExploreSearchDataSource`
  is the seam a real one would implement.

## 10. Analytics events

`explore_searched`, `explore_shortcut_selected` (`shortcut` param),
`explore_destination_changed`, plus the same `content_card_opened`/
`content_saved`/`content_shared`/`directions_opened` events Home logs (each
carries `surface: "explore"` in addition to `content_type`, so the two
surfaces are distinguishable in analytics without a separate event-name
scheme).
