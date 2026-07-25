# Trips — design writeup (Chunk D, Trips Core)

Full non-AI trip planner: trip list, create/edit, day-by-day itinerary,
adding LocalBuzz events and custom items, reordering, conflict detection,
distance, map, share, calendar, offline access, and deterministic "Basic
Optimization." Gemini event discovery and Gemini itinerary optimization are
explicitly out of scope (`APP_SPEC.md`) — this chunk ships stable contracts
for a future agent to implement against instead.

## 1. Layering

```text
feature/trips/                  — UI (routes, ViewModels, screens, components)
  create/, detail/, edit/, itemeditor/, addevent/, map/, optimize/, component/
domain/usecase/trips/           — Trips-scoped domain logic and future-Gemini contracts
  TripGeminiContracts.kt        — ExternalEventDiscovery*/TripOptimization* (see §6)
  BasicItineraryOptimizer.kt    — deterministic optimization engine (see §5)
  TripValidation.kt             — pure trip/item form validation
  ReorderTripItemsUseCase.kt / ApplyOptimizationProposalUseCase.kt
  ExternalEventDiscoveryService.kt — NOT_CONFIGURED stub (see §6)
core/itinerary/                 — pure, Android-light itinerary algorithms
  DayGrouper.kt, ConflictDetector.kt, ItineraryDistanceCalculator.kt
  ItineraryCalendarIntent.kt, TripShareTextBuilder.kt
data/repository/TripRepositoryImpl.kt (+ domain/repository/TripRepository.kt)
data/mapper/TripMapper.kt / TripItemMapper.kt (update-map additions)
```

`domain/model/Trip.kt`/`TripItem.kt`, `data/dto/TripDto.kt`/`TripItemDto.kt`,
and the existing create-path mappers are **Chunk 3 foundations, unmodified**
— their shape already covered everything this chunk needed (`status` for
archive, `isFixed`/`sortOrder` for optimization/reorder, `verificationStatus`
server-pinned to unverified). See §8 for the handful of files touched
outside this chunk's literal file-ownership list and why.

## 2. Navigation

`feature/trips/TripsRoutes.kt` defines every sub-route as its own
`@Serializable` type, entirely inside this package — `trips` itself
(`MainRoutes.Trips`) is the only route from `core/navigation`, and Trips
never adds anything to that shared registry. `TripsNavigation.kt` exposes
the exact contract this chunk's brief asked for:

```kotlin
fun NavGraphBuilder.tripsGraph(navController: NavHostController, onOpenEvent: (String) -> Unit)
```

registering all 9 routes (`trips`, `trips/create`, `trips/{tripId}`,
`trips/{tripId}/edit`, `trips/{tripId}/item/create`,
`trips/{tripId}/item/{itemId}/edit`, `trips/{tripId}/map`,
`trips/{tripId}/find-events`, `trips/{tripId}/optimize`) directly on
whatever flat `NavHost` the caller passes — matching this codebase's
established "no nested sub-graphs" convention (`PROJECT_STATE.md` decisions
#39/#41) so Trips composes with the rest of the app exactly like
Home/Explore/Buzz/Details do. `onOpenEvent` is how "Add LocalBuzz event"
and "Find Events" reach `EventDetailRoute` without `feature/trips` importing
`core/navigation` types it doesn't otherwise need.

A second function, `tripsScreens(navController)`, is a **temporary shim**
matching `MainScreen.kt`'s *current* (unmodified) call site — see
`feature/trips/INTEGRATION_REQUIREMENTS.md` for the one-line change that
retires it.

## 3. "Find Events" and "Add LocalBuzz event" are the same screen

The brief's own route list has exactly one route for this
(`trips/{tripId}/find-events`), not two — so `feature/trips/addevent/`
(`AddEventScreen`/`AddEventViewModel`) implements both features at once:
saved events, events published near the trip's destination, an "Add to
trip" action, plus the destination/dates/interest-filter summary and the
external-discovery status card the "Find Events preparation screen"
requirement calls for. See that file's doc comment.

## 4. Conflict detection (`core/itinerary/ConflictDetector.kt`)

Pure, deterministic, no wall-clock dependency (every check compares items
to each other or to the trip's own date range — "now" is never consulted,
so this needed no injected `Clock` to be fully testable). Six checks, each
independently unit-tested:

| Type | Severity | Trigger |
|---|---|---|
| `TIME_OVERLAP` | Warning | Two items overlap and at least one is flexible — resolvable by reordering |
| `IMPOSSIBLE_SAME_TIME` | Blocking | Two **fixed** items overlap — can't be resolved by reordering alone |
| `END_BEFORE_START` | Blocking | An item's end time isn't after its start time |
| `OUTSIDE_TRIP_DATES` | Warning | An item's date falls outside the trip's start/end range |
| `DUPLICATE_EVENT` | Warning | The same `eventId` appears on more than one item |
| `MISSING_TIME` | Info | An item has a date but no start time yet — not an error |

Overlap detection is scoped per day via `DayGrouper` first, so identical
times on different days never conflict. Severity, not color alone, drives
`ConflictBadge`'s icon+text (`APP_SPEC.md` §10 accessibility).

## 5. Distance and timezone-aware day grouping

`ItineraryDistanceCalculator.computeDaySegments` computes Haversine
distance (`core.location.GeoDistance`, the same engine Home/Explore already
use) between **consecutive** items in a day's order — never a full
combination matrix, and always `null` (never guessed) when either endpoint
lacks coordinates. It's presented as "X.X mi from previous stop," never as
an estimated drive/transit time — no routing provider is configured.

`DayGrouper` buckets items by `TripItem.date` (already a timezone-agnostic
`LocalDate`, per `DATA_MODEL.md` §3 — "a trip day is a calendar concept").
The actual timezone-aware conversion happens **upstream**, at the one place
an absolute instant becomes a trip-item date/time: `AddEventViewModel`
converts `Event.startAt`/`endAt` (`Instant`) into `LocalDate` + `HH:mm`
using `ZoneId.of(event.timezone ?: trip.timezone ?: systemDefault)` before
ever constructing the `TripItem`.

## 6. Basic Optimization and the Gemini contracts

`domain/usecase/trips/TripGeminiContracts.kt` defines the stable shapes a
future Gemini discovery/optimization agent must produce —
`ExternalEventDiscoveryRequest/Result/Candidate` and
`TripOptimizationRequest/Proposal/Change/Warning`. `BasicItineraryOptimizer`
(this chunk's real, shipped optimizer) produces `TripOptimizationProposal`
in that exact same shape, tagged `generatedBy = OptimizationSource.BASIC`,
so a later Gemini implementation is a drop-in second producer of the same
contract — no UI/apply/undo code needs to change.

**Algorithm** (per day): fixed items keep their exact slot and never appear
in `changes`. The remaining ("flexible") slots are refilled with a
reordered flexible sequence — a greedy nearest-neighbor walk from the day's
first fixed item (grouping geographically close items) **only if every
flexible item that day has coordinates**; otherwise it falls back to
sorting by existing start time and flags a `LOW_CONFIDENCE` warning
explaining why (never guesses a coordinate). **Only `sortOrder` is ever
proposed as changed** — `date`/`startTime`/`endTime` are never touched by
this optimizer, which is what makes "never alter factual event times"
true by construction rather than by a separate guard. Existing conflicts
are attached as warnings, never silently resolved by moving a time.

**Apply/Undo**: `ApplyOptimizationProposalUseCase.apply` writes each
change's `proposedSortOrder` in one batch; `.undo` writes the same changes'
`previousSortOrder`, reversing it exactly. Nothing is written until the
user taps Accept on the diff-style preview (`OptimizeScreen`) — never
silently applied.

## 7. Reordering

`feature/trips/detail` offers **Move Up/Move Down** buttons (the brief's
"accessible" alternative to drag-and-drop — see `TRIPS.md` decision
rationale in `FEATURE_STATUS.md`), scoped to swapping an item with its
neighbor *within the same day*. `ReorderTripItemsUseCase` persists the
day's new item-ID order as **one batched Firestore write**
(`TripRepository.batchUpdateSortOrders`), never one write per intermediate
drag position. `sortOrder` is a per-day tiebreaker, not a global sequence
that must stay unique across days — `DayGrouper.WITHIN_DAY_ORDER` sorts by
start time first, `sortOrder` only breaks ties among same/missing-time
items, so cross-day `sortOrder` reuse is harmless by design.

## 8. Files touched outside the literal file-ownership list

The brief's allowlist is `feature/trips/`, `domain/usecase/trips/`,
`data/repository/TripRepository*`, `data/datasource/trips/`,
`core/itinerary/`, `strings_trips.xml`, `TRIPS.md`. Three more files were
extended (never fields/behavior *removed*, only additive):

- `domain/repository/TripRepository.kt` — the interface
  `data/repository/TripRepositoryImpl.kt` implements; extending one without
  the other doesn't compile.
- `data/mapper/TripMapper.kt` / `TripItemMapper.kt` — gained
  `tripUpdateMap`/`tripItemUpdateMap` alongside the existing
  `tripCreateMap`/`tripItemCreateMap`, needed for `updateTrip`/`updateTripItem`.

Both are Trips-exclusive files no other parallel chunk agent would
plausibly touch (they don't appear in any other chunk's "do not modify"
list either). `domain/model/Trip.kt`/`TripItem.kt` and
`data/dto/TripDto.kt`/`TripItemDto.kt` were **not** touched — their
Chunk-3 shape already covered every field this chunk needed.

## 9. Offline

Every read path (`observeTrip`, `observeUserTrips`, `observeTripItems`) is
a real-time Firestore listener returning `CachedValue<T>`/
`CachedValue<List<T>>` (`isFromCache` from `QuerySnapshot`/
`DocumentSnapshot.metadata.isFromCache`), the same mechanism Home/Detail
screens already use — surfaced as a non-blocking `OfflineBanner`, never a
hard error. Firestore's own persistence cache (already enabled app-wide)
is what makes "previously loaded trips remain viewable offline" and "edits
queue and sync on reconnect" true without any bespoke WorkManager/queue
code — see `FEATURE_STATUS.md` for why `androidx-work-runtime-ktx` (present
in the version catalog but not applied as a dependency) wasn't wired up
this chunk.

## 10. Maps

`play-services-maps`/`maps-compose` are already dependencies (added
"prepared for later chunk" in a prior chunk). No
`com.google.android.geo.API_KEY` `<meta-data>` exists in
`AndroidManifest.xml` yet, and this chunk cannot add one (Manifest edits
are outside Trips Core's ownership). `feature/trips/map/MapsAvailability.kt`
checks for that meta-data at runtime and renders a "Setup required" state
plus a working list-view fallback instead of attempting to load a map that
can't render. See `INTEGRATION_REQUIREMENTS.md` for the exact meta-data
entry needed.

## 11. Sharing and calendar

`core/itinerary/TripShareTextBuilder` formats a trip or single item as
plain text for `ExternalIntents.launchShare` (already shared, reused
as-is) — day-by-day summary, times, venues, never a Firestore document ID
or path. `core/itinerary/ItineraryCalendarIntent` builds an `ACTION_INSERT`
Calendar intent per item (mirrors `ExternalIntents.launchAddToCalendar`'s
Event-specific version but generic over any `TripItem`) — never requests
`WRITE_CALENDAR`, missing end time defaults to a documented 2-hour
duration. Its field computation (`buildFields`) is a separate pure function
from the actual `Intent`/`startActivity` call specifically so it's
unit-testable on the JVM without Robolectric.
