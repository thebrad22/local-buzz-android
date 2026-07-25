# Explore — Feature Status

## Implemented screens

- `ExploreScreen.kt` (`MainRoutes.Explore`) -- search field, destination
  selector (top bar location label), Today/Tomorrow/Weekend/Free/Family
  shortcuts, recent searches (select/remove/clear-all), suggested category
  chips, trending-nearby rail (loading/empty states), offline banner.
- `ExploreResultsScreen.kt` (`ExploreRoutes.Results`) -- header (query,
  active location, result count, map-view button, sort menu, filters button
  with active-count badge), list mode with stable keys
  (`FeedItem.feedItemId`), skeleton loading, pagination footer (Load
  more/spinner), retry on error, offline banner, no-results state with a
  "Clear filters" action.
- `ExploreFiltersScreen.kt` (`ExploreRoutes.Filters`) -- result-type
  multi-select, date (Any/Today/Tomorrow/Weekend/Custom range),
  distance (5/10/25/50/Custom), price (Any/Free/Under $25/Under $50/Custom
  range, only shown when events/specials are selected), family-friendly/
  verified/source-backed/open-now toggles (each only shown when relevant to
  the selected result types), Clear All / Apply Filters with validation.
- `ExploreMapScreen.kt` (`ExploreRoutes.Map`) -- Google Maps Compose,
  event/special/business marker colors, bounded to 60 markers, marker
  selection with a bottom mini-card + "View details", recenter FAB,
  "Search this area" after camera movement, setup-required state when no
  Maps API key is configured, list-mode fallback action.
- `ExploreDestinationScreen.kt` (`ExploreRoutes.Destination`) -- city/ZIP
  search, recent destinations, use-current-location, manual entry fallback,
  "Back to my default" / explicit "Set as default" confirmation.

## Implemented domain/data layers

- `domain/usecase/explore/`: `ExploreResultType`, `ExploreSortOption`,
  `ExploreDateFilter`, `ExplorePriceFilter`, `ExploreFilters` (with
  relevance-aware `activeCount`), `ExploreSearchQuery`, `RecentSearchEntry`,
  `ExploreMapMarker`, `ExploreRepository`/`ExploreSearchBundle`,
  `QueryNormalizer`, `ExploreDateRanges`, `ExploreResultFilter`,
  `ExploreRelevanceScorer`, `ExploreResultSorter`, `ExploreResultsBuilder`
  (pure filter+sort), `SearchAndFilterExploreResultsUseCase` (fetch +
  delegate), `ExploreResultsOutcome`, `ExploreDestinationController`.
- `core/search/ExploreSearchDataSource.kt` -- the swappable search-backend
  interface.
- `data/datasource/explore/`: `FirestoreExploreSearchDataSource` (composes
  existing Event/Special/BusinessRepository nearby queries),
  `RecentSearchesStore`/`AndroidRecentSearchesStore` (DataStore),
  `ExploreDestinationStore`/`AndroidExploreDestinationStore` (DataStore),
  `ExploreDataSourceModule` (Hilt).
- `data/repository/ExploreRepositoryImpl.kt` + `ExploreRepositoryModule.kt`
  (Hilt).
- `feature/explore/`: `ExploreUiState`/`ExploreUiAction`, `ExploreViewModel`
  (SavedStateHandle-backed restoration via `ExploreStateHandleStore`),
  `ExploreCardSupport` (shared card-callback wiring + map-marker mapping),
  `MapsAvailability`, five screens, `ExploreNavigation.kt`.

## Test results (this environment)

Portable JDK 17 (`.tools/jdk-17.0.19+10`), `./gradlew`.

```text
./gradlew test          -> BUILD SUCCESSFUL, 549 tests, 0 failures, 0 ignored
                            (debug + release unit test variants)
./gradlew lintDebug      -> BUILD SUCCESSFUL, 0 errors (2 real errors found
                            and fixed -- see below); 159 warnings, of which
                            80 were newly introduced by this chunk's
                            strings_explore.xml (mostly UnusedResources,
                            since the strings weren't wired into any
                            Composable yet at that point -- see below for
                            the fix)
./gradlew compileDebugKotlin -> BUILD SUCCESSFUL (confirmed independently
                            several times, before and after the string-
                            resource wiring pass below, until an unrelated
                            feature/trips/ regression appeared -- see
                            "Known limitations")
```

**The 80 new `UnusedResources`/`PluralsCandidate` warnings were a real
finding, not dismissed as a baseline.** `strings_explore.xml` had been
created with a full string catalog but most of it wasn't actually
referenced from any Composable yet. Fixed properly, not just documented
away: every screen (`ExploreScreen`/`ExploreResultsScreen`/
`ExploreFiltersScreen`/`ExploreMapScreen`/`ExploreDestinationScreen`) now
calls `stringResource(R.string....)` (and `pluralStringResource` for the
result-count text, converting the original two separate singular/plural
strings into a real `<plurals>` resource, which also fixed the
`PluralsCandidate` warnings), `ExploreShortcut` was changed from
`val label: String` to `@StringRes val labelRes: Int` so its landing-screen
chips resolve through the resource system too. The two genuinely
unwireable strings (`explore_clear_search` -- `LocalBuzzTextField` has no
content-description parameter to attach it to; `explore_destination_set_confirmation`
-- only usable from the ViewModel, which has no `@Composable` context to
call `stringResource` from) were deleted from the XML rather than left
orphaned. **This fix was applied after the `lintDebug` run above** -- a
subsequent full `lintDebug` re-run to confirm the corrected warning count
was attempted but blocked by the same `feature/trips/` regression described
under "Known limitations" below; `compileDebugKotlin` alone was re-verified
clean after every edit in this fix.

**86 new unit/ViewModel tests added this chunk**, all passing:
`QueryNormalizerTest` (7), `ExploreResultFilterTest` (19 -- Today/Tomorrow/
Weekend/Custom-range boundaries, timezone precedence, price/family/verified/
source-backed/open-now predicates), `ExploreResultSorterTest` (6),
`ExploreRelevanceScorerTest` (7), `ExploreFiltersTest` (9 -- `activeCount`
relevance rules, sort-option availability), `ExploreResultsBuilderTest` (8 --
partial failure, cache flag, `hasMore`, dedup-safety, text filtering),
`ExploreDestinationControllerTest` (8 -- default vs. active destination,
recents, set-as-default, current-location outcomes),
`ExploreCardSupportTest` (4 -- map-marker mapping, missing-coordinate
exclusion, marker cap, saved-state derivation), `ExploreStateHandleStoreTest`
(5 -- `SavedStateHandle` round-trips including custom date/price ranges),
`ExploreViewModelTest` (13 -- initial state, search, filter apply/clear,
sort-without-refetch, list/map toggle, destination selection, pagination,
retry, offline-cached, partial failure, process-recreation restoration,
signed-out save).

**Real bugs found and fixed by actually running these** (not just
written-and-assumed-correct):
1. Three `ExploreFiltersTest` cases had wrong expected counts -- they
   narrowed `resultTypes` *and* toggled another filter in the same object,
   forgetting that narrowing `resultTypes` is itself a counted active
   filter. Fixed by rewriting those three tests to compare deltas (with vs.
   without the filter under test) instead of absolute counts.
2. `FeedItemCard`/`FeedItemCallbacks` were imported from
   `feature.home.model` (where `FeedItem` itself lives) instead of
   `feature.home.component` (where the actual card composables live) --
   a real compile error in `ExploreCardSupport.kt`/`ExploreScreen.kt`/
   `ExploreResultsScreen.kt`, caught by `compileDebugKotlin`, not by review.
3. `Icons.Filled.List` aliased via `import ... as ListIcon` then referenced
   as a bare `ListIcon` -- extension properties need their receiver even
   when aliased (`Icons.Filled.ListIcon`, not `ListIcon`); also migrated to
   the non-deprecated `Icons.AutoMirrored.Filled.List`.
4. Two real Android Lint errors (not warnings): `UnrememberedGetBackStackEntry`
   (keyed `remember` on `navController` instead of the calling composable's
   own `NavBackStackEntry` -- fixed to match `HomeNavigation.kt`'s exact
   pattern) and `UnrememberedMutableState` (`MarkerState` created inline
   inside a `forEach` over the map's marker list without `remember`/`key` --
   fixed with `key(marker.id) { remember { MarkerState(...) } }`).
5. 80 new `UnusedResources`/`PluralsCandidate` lint warnings from
   `strings_explore.xml` not actually being referenced anywhere -- see the
   "Test results" section above for the full fix (every screen now uses
   `stringResource()`/`pluralStringResource()`, `ExploreShortcut` carries a
   `@StringRes` id instead of a raw label, and the two truly unwireable
   strings were deleted rather than left orphaned).

## Known limitations

See `EXPLORE.md` §9 for the full list (in-memory-only text search, no
specials→business-name join in Explore, plain-text custom date/price range
inputs, no marker clustering, coarse "search this area" radius, compact
selected-map-marker actions, no external search-provider adapter). Note:
`EXPLORE.md` was originally drafted before the `strings_explore.xml` wiring
fix described above landed -- that document's §9 entry about strings has
been superseded; every declared string is now referenced from a Composable
except the two deleted ones.

**`./gradlew test lint assembleDebug` could not be run to a clean finish in
this environment.** `feature/explore/`'s own code was independently verified
clean (`compileDebugKotlin` green, `test` green with 549/549 passing,
`lintDebug` green with 0 errors) across several isolated runs. While
attempting the combined `test lint assembleDebug` sequence, the shared
working tree's `feature/buzz/` and then `feature/trips/` picked up real,
unrelated compile errors mid-session (consistent with another
chunk/session actively editing those features concurrently in this same
directory) -- `feature/buzz/BuzzScreen.kt`'s error resolved itself on a
retry; `feature/trips/TripsNavigation.kt`/`TripDetailScreen.kt`'s did not
within several retries and requires Trips-specific navigation design
judgment (a new `onOpenTrip` callback with no obvious destination) that is
out of this chunk's scope to guess at. **Explore itself introduces zero new
compile errors, lint errors, or test failures** in every run performed;
`assembleDebug` specifically should be re-verified once Trips is green.

## Compose instrumented tests

`app/src/androidTest/java/com/localbuzz/app/ui/ExploreNavigationTest.kt`
written (search entry + submit, shortcut selection, filters open/clear,
list/map toggle, destination-screen entry point) following the exact
`HiltAndroidRule` + `createAndroidComposeRule<HiltTestActivity>()` +
standalone single-feature `NavHost` pattern `OnboardingNavigationTest.kt`
already uses. **Not executed** in this environment -- blocked by the same
pre-existing `compileDebugAndroidTestKotlin` AAPT resource-linking gap
documented since Chunk 4 (`PROJECT_STATE.md`), which affects every
instrumented test file in this repo, not just this chunk's.

## Integration requirements

See `feature/explore/INTEGRATION_REQUIREMENTS.md`. Summary: root nav
registration and the Maps Gradle dependency already existed and needed no
change; the one genuine gap is a Google Maps API key `<meta-data>` entry in
`AndroidManifest.xml` (map mode degrades gracefully without it today). No
Firestore rules or index changes are needed for this chunk's actual query
shapes.

## Shared-file changes still needed

None for this chunk's own functionality. The only outstanding external
dependency is the Maps API key manifest entry above, which is a Console/
secrets-management task, not a code change this chunk could safely make
itself (`AndroidManifest.xml` is out of file-ownership bounds, and no key
value exists to put there without fabricating one).
