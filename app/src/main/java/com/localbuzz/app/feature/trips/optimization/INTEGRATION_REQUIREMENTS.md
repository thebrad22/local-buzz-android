# Gemini Itinerary Optimization — Integration Requirements

Everything an integrator needs to wire this chunk into the rest of the app,
none of which this chunk could do itself (all outside its file-ownership).

## 1. Graph registration

`core/navigation/MainScreen.kt` (or wherever `tripsGraph(navController, ...)`
is currently called — see `feature/trips/INTEGRATION_REQUIREMENTS.md` for
that chunk's own still-pending integration) needs one more line on the same
`NavHost`:

```kotlin
tripOptimizationGraph(
    navController = navController,
    onReturnToTrip = { tripId -> navController.navigate(TripDetailRoute(tripId)) { popUpTo(MainRoutes.Trips) } },
)
```

`TripDetailRoute` is `feature.trips.TripDetailRoute` (Trips Core). Must be
registered on the **same** `NavHost` instance that already hosts
`tripsGraph(...)` — this graph navigates to Trips Core's own
`TripOptimizeRoute` directly (see `GEMINI_ITINERARY_OPTIMIZATION.md` §2),
which only resolves if both graphs share one `NavHost`, matching this
repo's established "no nested sub-graphs" convention.

## 2. Optimize-button hookup

Trip Detail (`feature.trips.detail.TripDetailScreen`) currently has one
"Optimize" entry point wired straight to Basic Optimization
(`onOptimize = { tripId -> navController.navigate(TripOptimizeRoute(tripId)) }`,
see `feature/trips/TripsNavigation.kt`). This chunk's brief calls for a
Gemini-optimization entry point too. Recommended: add a second action (e.g.
"Optimize with Gemini") that navigates to
`GeminiOptimizePreferencesRoute(tripId)`, presented alongside (not
replacing) the existing Basic Optimization entry point — Basic Optimization
remains a fully standalone, no-Gemini-required path. This edit is inside
`feature/trips/detail/`, Trips Core's ownership, not this chunk's.

## 3. Required Function export

Add to `functions/src/index.ts`:

```typescript
export { optimizeTrip } from "./functions/gemini/optimizeTrip";
```

Not exported by this chunk (outside its ownership, matching every other
not-yet-exported Function in this repo — `recordEngagement`,
`moderateBuzzMessage`, `reviewVerificationRequest`).

## 4. Required secrets

`GEMINI_API_KEY` (Firebase Secret Manager) — already declared by
`moderateBuzzMessage.ts`; `optimizeTrip.ts` declares the same secret name
again (Secret Manager allows a secret to be referenced by more than one
Function). No new secret name needed. The project compiles and every
backend test passes with this secret **unset** — `optimizeTrip` falls back
to `DisabledItineraryOptimizationProvider` → `BasicOptimizationAdapter`
automatically in that case, never failing the callable outright.

## 5. Remote Config

None required by this chunk. If a future chunk wants to make the daily
quota values (`FREE_DAILY_OPTIMIZATION_QUOTA` = 1,
`PRO_DAILY_OPTIMIZATION_QUOTA` = 10, `functions/src/contracts/itineraryOptimization/itineraryOptimizationContracts.ts`)
Remote-Config-tunable instead of compile-time constants, that's a
follow-up, not a blocker — this chunk deliberately kept them as constants
per the brief's own "Example defaults" framing.

## 6. Firestore rule requirements

**None.** `optimizeTrip.ts` reads `trips/{tripId}`, `trips/{tripId}/items`,
and `entitlements/{uid}` (all via the Admin SDK, which bypasses rules), and
writes only `aiUsage/{uid}/days/{yyyyMMdd}` (already server-write/owner-read
in the existing `firestore.rules`, reserved for exactly this per
`DATA_MODEL.md`). `firestore.rules` is unmodified by this chunk.

## 7. Required indexes

None. This chunk never runs a Firestore query beyond simple document/
subcollection reads (`trips/{tripId}`, `trips/{tripId}/items`,
`entitlements/{uid}`, `aiUsage/{uid}/days/{yyyyMMdd}`) — no `where`/`orderBy`
composite query is introduced. `firestore.indexes.json` is unmodified.

## 8. Shared contract changes

None. `domain/usecase/trips/TripGeminiContracts.kt` (Trips Core) is
untouched — this chunk's `GeminiTripOptimizationModels.kt` is a deliberate
separate mirror of the backend's actual response shape (see
`FEATURE_STATUS.md`'s "Naming decisions" section). No shared/core file
changed its public shape because of this chunk.

## 9. Exact post-merge tests

Once §1–§3 above land and the module compiles end-to-end (see
`FEATURE_STATUS.md`'s "Test results" for why it doesn't yet — pre-existing
errors in other in-flight chunks, not this one):

```text
cd functions
npm run lint && npm run build && npm test
# expect: 127+ passed including every functions/test/itineraryOptimization/ suite

./gradlew test lint assembleDebug
# expect: ApplyGeminiOptimizationProposalUseCaseTest (8) and
# GeminiTripOptimizationModelsTest (6) passing; add
# GeminiOptimizePreferencesViewModelTest / GeminiOptimizeProposalViewModelTest
# per the known-gap note in FEATURE_STATUS.md
```

Manual smoke test once deployed to a Blaze-plan project with
`GEMINI_API_KEY` set: open a trip with at least one non-fixed item →
Optimize with Gemini → Preferences → Generate Proposal → confirm the
diff/warnings/alternatives render, Apply Selected writes only the checked
items, Undo reverses them, and a second request past the daily quota shows
the quota-exceeded message.
