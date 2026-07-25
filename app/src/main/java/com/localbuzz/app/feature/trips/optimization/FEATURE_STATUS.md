# Gemini Itinerary Optimization — Feature Status (Chunk F)

See `GEMINI_ITINERARY_OPTIMIZATION.md` (repo root) for the full design
writeup. This file is the completion report the brief asks for.

## UI completed

- `feature/trips/optimization/preferences/` — `GeminiOptimizePreferencesScreen`/
  `ViewModel`/`UiState`: pace, transport mode, max activities/day (stepper),
  minimize-travel switch, prioritize-interests (multi-select, stable IDs),
  budget sensitivity, start/end-of-day preference, meal-break spacing, a
  capped free-text notes field, "Generate Proposal" and "Use Basic
  Optimization instead." Pace/transport prefill from the trip's own saved
  values (loaded once via `TripRepository.getTrip`).
- `feature/trips/optimization/proposal/` — `GeminiOptimizeProposalScreen`/
  `ViewModel`/`UiState`: loading, quota-exceeded-specific error, generic
  error+retry, a Basic-Optimization-fallback notice banner (never implies
  Gemini ran when it didn't), stale-trip banner, summary, warnings section,
  a diff-style change list with per-item checkboxes (select changes),
  optional-alternatives section with an explicit "not verified, not
  auto-saved" disclaimer, limitations list, Apply All / Apply Selected /
  Cancel / Use Basic Optimization / Retry, an applied banner with Undo.
- `TripOptimizationRoutes.kt`/`TripOptimizationNavigation.kt` —
  `tripOptimizationGraph(navController, onReturnToTrip)` exactly matching
  the brief's required signature. Two real screens serve the brief's three
  named routes (see `GEMINI_ITINERARY_OPTIMIZATION.md` §2 for why).
- `strings_trip_optimization.xml` — every user-facing label used by both
  screens.

## Backend completed

- `functions/src/contracts/itineraryOptimization/itineraryOptimizationContracts.ts` —
  request/response Zod schemas (all model-output schemas `.strict()`),
  provider/quota/validator interfaces.
- `functions/src/services/itineraryOptimization/` — `GeminiItineraryOptimizationProvider`,
  `FakeItineraryOptimizationProvider`, `DisabledItineraryOptimizationProvider`,
  `BasicOptimizationAdapter`, `FirestoreTripOptimizationQuotaService`,
  `DefaultTripOptimizationValidator`, `conflictCheck.ts`.
- `functions/src/functions/gemini/optimizeTrip.ts` — `optimizeTripHandler`
  (the full 16-step flow) + the `onCall` export. Compiles and every test
  passes with **zero Gemini secret configured**.

## Protected factual fields

Enforced structurally, not by a separate runtime guard: every schema
carrying model output has no field for title, address, coordinates, price,
venue, source/ticket URL, or verification status — see
`GEMINI_ITINERARY_OPTIMIZATION.md` §4. `DefaultTripOptimizationValidator`
additionally rejects (triggering the Basic Optimization fallback) any
attempt to move/reorder a fixed item, an unknown item ID, a duplicate
change, or a duplicate proposed `(day, order)` slot.

## Proposal application behavior

Never applied automatically. `ApplyGeminiOptimizationProposalUseCase.apply`
re-reads current trip items, rejects a stale proposal
(`DomainError.Conflict`) rather than overwriting a manual edit made after
generation, and only ever writes selected, still-non-fixed,
`move`/`reorder` changes — same-day reorders as one batched
`batchUpdateSortOrders` call, day moves via `updateTripItem` per item (see
known limitation below). `undo` reverses the last applied proposal exactly.

## Test results

**Backend** (`cd functions`):
```text
npm run lint    -> 0 problems
npm run build   -> success
npm test        -> 127/127 passed, 10/10 suites (all itineraryOptimization
                    suites new this chunk; every other pre-existing suite
                    unchanged)
```

**Android**: `ApplyGeminiOptimizationProposalUseCaseTest.kt` (8 cases) and
`GeminiTripOptimizationModelsTest.kt` (6 cases) were written against Trips
Core's own `FakeTripRepository`, matching this codebase's established
in-memory-fake test convention. **They could not be executed in this
environment** — `./gradlew compileDebugKotlin`/`test`/`assembleDebug`
currently fail to compile *before* reaching this chunk's code, due to
pre-existing errors in other in-flight parallel chunks' files, none of
which this chunk owns or touched:

```text
core/billing/revenuecat/LiveRevenueCatClient.kt        (unresolved LogInCallback)
data/datasource/eventdiscovery/EventDiscoveryFunctionsMapper.kt (unclosed comment)
data/repository/ExternalEventDiscoveryRepositoryImpl.kt (unresolved references)
domain/usecase/trips/discovery/GeminiExternalEventDiscoveryService.kt (unresolved reference)
feature/subscription/SubscriptionScreen.kt              (unresolved LocalBuzzTopBar)
```

Verified this is not something this chunk introduced by running
`:app:compileDebugKotlin` **before** writing any of this chunk's UI code and
again after every file was in place: the error list is byte-for-byte
identical except for one real bug this chunk found and fixed in its own new
code (a nonexistent `LocalBuzzDimens.space2` reference, corrected to
`space4`). Every file in the error list above sits outside every one of
this chunk's file-ownership globs. Flagged here rather than silently
claimed as "tests passing" — re-run once those other chunks land and the
module compiles.

**Known gaps** (flagged, not silently assumed covered):
- No dedicated `GeminiOptimizePreferencesViewModelTest`/
  `GeminiOptimizeProposalViewModelTest` — the use-case layer underneath both
  (which carries essentially all the real logic — staleness, selection,
  quota-error mapping) is tested directly instead. Worth adding real
  ViewModel coverage in a follow-up once the module compiles again.
- No Compose UI tests (Preferences/Proposal screens) or instrumented
  navigation test for `tripOptimizationGraph` — same compile blocker above,
  plus this repo's own pre-existing `compileDebugAndroidTestKotlin` AAPT gap
  documented since Chunk 4 for every instrumented test in the repo.
- `FirestoreTripOptimizationQuotaService`'s actual transaction logic has no
  dedicated unit test — it needs a real `Firestore`-shaped fake or an
  emulator, and this chunk's test file is constrained to run without one
  (see `GEMINI_ITINERARY_OPTIMIZATION.md` §3). `optimizeTripHandler.test.ts`
  exercises quota *enforcement* end-to-end via an in-memory
  `TripOptimizationQuotaService` fake instead, which covers the behavior
  `optimizeTrip.ts` actually depends on.

## Naming decisions made to avoid any collision with Trips Core

- Package `feature/trips/optimization/` (not `feature/trips/optimize/`,
  Basic Optimization's own package).
- Route types prefixed `GeminiOptimize*` (`GeminiOptimizePreferencesRoute`,
  `GeminiOptimizeProposalRoute`), never `TripOptimize*`
  (`feature.trips.TripOptimizeRoute`).
- `domain/usecase/trips/optimization/GeminiTripOptimizationModels.kt` is a
  separate mirror of the backend's response shape, not an edit to
  `TripGeminiContracts.kt`'s existing `TripOptimizationProposal`/
  `TripOptimizationChange` (outside this chunk's ownership either way).

## A deliberate layering deviation

`data/repository/TripOptimizationRepository.kt` — the interface — lives in
`data/repository/`, not `domain/repository/` (every other repository
interface's home in this codebase). This chunk's file-ownership grants
write access to `data/repository/TripOptimizationRepository*` only, not
`domain/repository/`; `GenerateGeminiOptimizationProposalUseCase` (domain
layer) importing a `data.repository` interface is a documented, narrow
inversion forced by that boundary, not an accident.
