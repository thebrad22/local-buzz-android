# Gemini Itinerary Optimization — design writeup (Chunk F)

Secure, Gemini-assisted itinerary optimization: load a trip's canonical
items, ask Gemini (via a Cloud Function) to propose a re-plan, validate the
response so it can never alter a factual detail, show a before/after
preview with conflict/distance warnings and optional alternatives, and
apply only what the user explicitly selects — with undo, and an automatic
fallback to deterministic Basic Optimization when Gemini is unavailable.

## 1. Layering

```text
feature/trips/optimization/            — UI (routes, ViewModels, screens)
  preferences/                         — GeminiOptimizePreferencesScreen/ViewModel/UiState
  proposal/                            — GeminiOptimizeProposalScreen/ViewModel/UiState
  TripOptimizationRoutes.kt / TripOptimizationNavigation.kt
domain/usecase/trips/optimization/     — domain contracts + use cases
  GeminiTripOptimizationModels.kt      — Kotlin mirror of the backend response contract
  TripOptimizationPreferences.kt
  GenerateGeminiOptimizationProposalUseCase.kt
  ApplyGeminiOptimizationProposalUseCase.kt
data/repository/TripOptimizationRepository(.kt/Impl.kt/Module.kt)
data/datasource/tripoptimization/OptimizeTripCallableDataSource.kt

functions/src/functions/gemini/optimizeTrip.ts        — the callable itself
functions/src/contracts/itineraryOptimization/        — Zod schemas + shared types
functions/src/services/itineraryOptimization/         — provider architecture
  geminiItineraryOptimizationProvider.ts, fakeItineraryOptimizationProvider.ts,
  disabledItineraryOptimizationProvider.ts, basicOptimizationAdapter.ts,
  quotaService.ts, validator.ts, conflictCheck.ts
functions/test/itineraryOptimization/                 — tests (see §9)
```

`domain/usecase/trips/TripGeminiContracts.kt`, `BasicItineraryOptimizer.kt`,
`ApplyOptimizationProposalUseCase.kt`, and `feature/trips/optimize/` (all
Trips Core, Chunk D) are **untouched**. This chunk's Kotlin contracts
(`GeminiTripOptimizationModels.kt`) are a deliberate, separate mirror of the
backend's actual response shape rather than an extension of
`TripGeminiContracts.kt`'s `TripOptimizationProposal` — that file is outside
this chunk's file-ownership, and its shape predates several fields this
chunk's backend actually needed (`itemsVersion`, `usedFallback`, `alternatives`
as a first-class list, `model` as a free string). See `FEATURE_STATUS.md` for
the full list of naming decisions made to avoid any collision with Trips
Core's own types.

## 2. Navigation

Three logical steps from the brief collapse to two real screens —
[GeminiOptimizePreferencesRoute] is both the flow's entry point and its
preferences step; there's no separate blank landing screen between them
(mirrors Trips Core's own "Find Events"/"Add LocalBuzz event" consolidation,
`TRIPS.md` §3). `tripOptimizationGraph(navController, onReturnToTrip)`
registers both on whatever flat `NavHost` the caller passes, matching this
codebase's "no nested sub-graphs" convention. `onReturnToTrip` is used once
a proposal is actually applied (or the flow is abandoned from the very
first screen), so the user lands back on Trip Detail rather than retracing
this flow's own back stack.

The "Use Basic Optimization" action on both screens navigates directly to
Trips Core's own `feature.trips.TripOptimizeRoute`/`OptimizeScreen` — a
deliberate, narrow import of that one public route type (no file under
Trips Core's ownership is modified). "Reuse deterministic Basic
Optimization" only means something if this package actually reaches the
real screen instead of reimplementing it client-side.

## 3. Backend flow (`optimizeTrip.ts`)

`optimizeTripHandler` implements the brief's 16-step flow. Two notable
departures from this repo's existing callable-Function pattern
(`moderateBuzzMessage.ts`/`reviewVerificationRequest.ts`), both driven by
this chunk's file-ownership boundary:

- **All Firestore access is injected** (`OptimizeTripDataAccess`), not read
  through the Admin SDK `firestore` singleton directly. This chunk's test
  file must live at `functions/test/itineraryOptimization/`
  (file-ownership), which runs under the default no-emulator `npm test`,
  not `test:rules` — unlike every other handler-level test in this repo.
  Injecting data access makes ownership/quota/staleness/fallback logic
  fully testable with plain in-memory fakes.
- **Quota enforcement and usage recording are the same transaction**
  (`FirestoreTripOptimizationQuotaService.checkAndConsume`, writing
  `aiUsage/{uid}/days/{yyyyMMdd}.optimizationCount`) — steps 8 and 16 of the
  brief are one write, matching `moderateBuzzMessage.ts`'s own
  `checkAndConsumeRateLimit` shape.

**Stale-trip detection at generation time**: the request carries an
optional `clientItemsVersion`; if it doesn't match a fresh
`itemCount:maxUpdatedAtMillis` fingerprint of the canonical items, the
Function rejects with `failed-precondition` rather than optimizing against
data the client's own view has already diverged from. The returned
proposal also carries this same fingerprint as `itemsVersion`, which
Android re-checks before *applying* (see §6) — two independent staleness
checks for two different moments (before spending a Gemini call/quota unit,
and before writing).

## 4. Why factual fields can never be altered — by construction

Every schema that carries model output (`GeminiChangeSchema`,
`GeminiOptimizationResponseSchema`, all Zod `.strict()`) has no field for
title, address, coordinates, price, venue, source URL, ticket link, or
verification status. A model response attempting to introduce one fails
schema validation before any semantic check even runs — mirroring
`BasicItineraryOptimizer.kt`'s own "never alter factual event times... true
by construction rather than by a separate guard." Only `date`/`sortOrder`
(via `oldDay`/`newDay`/`oldOrder`/`newOrder`) can ever move, and only for a
non-fixed item — `DefaultTripOptimizationValidator` additionally rejects
(triggering the Basic Optimization fallback) any response that moves or
reorders an item where `TripItem.isFixed` is `true`, an unknown item ID, a
duplicate change for the same item, or two changes proposing the same
`(day, order)` slot.

**Day moves**: `TripGeminiContracts.kt`'s existing
`TripOptimizationChangeType.DAY_MOVED` anticipates a future optimizer moving
items across days; there's no separate "date flexible" field on `TripItem`,
so this chunk treats `isFixed == false` as sufficient permission for a day
move, same as it is for a same-day reorder.

## 5. Provider architecture

`ItineraryOptimizationProvider` has four implementations, selected by
`optimizeTrip.ts`'s `resolveProvider()`:

| Provider | When used | Never throws — degrades to |
|---|---|---|
| `GeminiItineraryOptimizationProvider` | Production, `GEMINI_API_KEY` secret set | `unavailable`/`invalid_response`/`timeout` |
| `FakeItineraryOptimizationProvider` | Firestore emulator (`environment.isEmulator`) | — (always `ok`) |
| `DisabledItineraryOptimizationProvider` | Production, no secret configured | always `unavailable` |
| `BasicOptimizationAdapter` | Automatic fallback whenever the primary provider isn't `"ok"`, or its response fails validation | — (always `ok`) |

`BasicOptimizationAdapter` is a TypeScript port of
`BasicItineraryOptimizer.kt`'s exact algorithm (fixed items keep their slot;
a greedy nearest-neighbor walk when every flexible item that day has
coordinates, else sort by existing start time, flagging `low_confidence`) —
so the backend never hard-fails just because Gemini is unavailable. This is
distinct from (and complementary to) the Android "Use Basic Optimization"
button, which instead sends the user to Trips Core's own separate,
already-shipped screen entirely. The project compiles and every test in
`functions/test/itineraryOptimization/` passes with **zero Gemini secret
configured** (brief requirement).

`computeConflictWarnings`/`computeDistanceWarnings` (`conflictCheck.ts`) run
uniformly over *any* provider's output — conflict/distance warnings never
depend on which provider produced the reorder. Conflicts are marked
`conflict_resolved` when the proposal's day plans move one side to a
different day than canonical had them on, `conflict_remaining` otherwise.
Distance warnings only ever report straight-line distance
(`GEMINI_ITINERARY_OPTIMIZATION.md` — no routing provider exists) and
always say travel time is unknown, never inventing a duration.

## 6. Quota

`aiUsage/{uid}/days/{yyyyMMdd}` (already reserved in `DATA_MODEL.md`/
`APP_SPEC.md` for exactly this) — Free: 1/day, Pro: 10/day
(`FREE_DAILY_OPTIMIZATION_QUOTA`/`PRO_DAILY_OPTIMIZATION_QUOTA`). Pro status
is read server-side from `entitlements/{uid}.activeEntitlements` via the
Admin SDK — never trusted from the client. `firestore.rules`' existing
`aiUsage` rule (server-write, owner-read) needed no change; the Function
uses the Admin SDK, which bypasses rules entirely.

## 7. Proposal application (Android)

`ApplyGeminiOptimizationProposalUseCase.apply` re-reads the trip's current
items and rejects with `DomainError.Conflict` if
`computeItemsVersion(currentItems) != proposal.itemsVersion` — a stale
proposal (the trip changed since generation, e.g. a manual edit) is never
silently overwritten; the UI requires regeneration. Only
`GeminiTripOptimizationChange.isApplicable` changes (`move`/`reorder` with a
non-null proposed order) for items still not fixed in the fresh read are
ever written — `keep`/`suggest_removal`/`suggest_alternative`/
`add_optional_break` are informational only, never producing a write.

A same-day reorder is one batched `TripRepository.batchUpdateSortOrders`
call (matching Basic Optimization's own apply path). A day move
additionally needs one `TripRepository.updateTripItem` call per item — the
only method able to write `TripItem.date` — since `TripRepository` (owned by
Trips Core) has no batched date-update method. **Known limitation**: day
moves are therefore not part of the same single batch as same-day reorders;
flagged rather than silently claimed as fully batched. `undo` reverses the
exact same changes using their `previousOrder`/`previousDay`.

## 8. Preferences UI

Pace, transportation mode, maximum activities/day, minimize travel,
prioritize interests (stable `InterestCategory` IDs, never free text),
budget sensitivity, start-of-day/end-of-day preference, meal-break spacing,
and one capped (500 char) free-text "anything else to keep in mind" field —
appended to the model prompt as a hint only, never given any power to
bypass validation (the backend's `.strict()` schemas make that structurally
impossible regardless of its contents). "Preserve fixed items" is shown as
informational text, not a real toggle — fixed items are always preserved,
both by the backend validator and by the apply use case; making it a real
toggle would imply turning it off is meaningful, which it never is.

## 9. Tests

Backend: `functions/test/itineraryOptimization/` — `optimizeTripHandler.test.ts`
(auth is the `onCall` wrapper's own guard, not separately unit-tested here,
matching this repo's existing precedent of not unit-testing that guard
outside integration; ownership, quota enforcement + Free/Pro limits, missing
provider, malformed/invalid response, unknown item ID, fixed-item-moved,
stale trip, alternatives always stamped unverified, no secret-shaped
output), `validation.test.ts` (validator semantic checks; `.strict()` schema
rejection of attempted date/time/address/price/changeType tampering),
`conflictCheck.test.ts`, `providers.test.ts` (Basic adapter algorithm
invariants, Fake provider, Disabled provider, Gemini provider's safe
fallback on missing key/timeout/network error/non-2xx/malformed JSON/schema
mismatch, and a well-formed success case). 127 tests, all passing; `npm run
lint`/`npm run build` both clean.

Android: `ApplyGeminiOptimizationProposalUseCaseTest.kt` (apply/undo/stale
detection/fixed-item guard/day-move vs same-day paths, using Trips Core's
own `FakeTripRepository`) and `GeminiTripOptimizationModelsTest.kt` (pure
model logic). See `FEATURE_STATUS.md` for what's written vs. actually
executed in this environment, and for the known ViewModel/Compose test gap.
