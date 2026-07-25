# Gemini Event Discovery — integration requirements

Everything a future PR merging this chunk into `main`/the shared branch
needs to do outside this chunk's own file ownership. Nothing below was (or
could be) done by this chunk itself.

## 1. Route/feature overlap with Trips Core — a real decision needed first

Trips Core (Chunk D) already shipped a route at the same conceptual path
this chunk's brief specifies (`trips/{tripId}/find-events`):
`feature/trips/TripsRoutes.kt`'s `TripFindEventsRoute`, wired in
`feature/trips/TripsNavigation.kt` to `AddLocalBuzzEventRoute` — a screen
that lists saved/nearby **LocalBuzz** events plus a permanent
`NOT_CONFIGURED` external-discovery status card (see `TRIPS.md` §3).

This chunk's own routes
(`TripEventDiscoverySetupRoute`/`ResultsRoute`/`FiltersRoute`/`DetailRoute`,
`feature/trips/discovery/TripEventDiscoveryRoutes.kt`) are distinct Kotlin
types in a distinct package — there is **no compile-time or runtime
collision** — but there are now two different "Find Events" experiences
in the codebase, and `TripDetailScreen`'s existing "Find Events" button
(`TripsNavigation.kt`) still points at Trips Core's simpler one. A human
integration decision is needed, e.g.:

- **(Recommended)** Point `TripDetailScreen`'s "Find Events" button at
  `TripEventDiscoverySetupRoute` instead of `TripFindEventsRoute` — this
  chunk's flow is the real, source-backed implementation, while Trips
  Core's discovery card was always a placeholder. Keep
  `AddLocalBuzzEventRoute` reachable separately (e.g. retitled "Add
  LocalBuzz Event") for its still-useful saved/nearby-LocalBuzz-events list.
- Or: merge the two screens, with Trips Core's LocalBuzz-events list as a
  tab/section alongside this chunk's external-search flow.

## 2. `tripEventDiscoveryGraph()` registration (required)

Not registered anywhere. Add to whatever hosts the root `NavHost`
(`core/navigation/MainNavigation.kt`/`MainScreen.kt`, following the exact
pattern `tripsGraph`/`buzzGraph`/etc. already use — flat, no nested
sub-graph, per `PROJECT_STATE.md` decisions #39/#41):

```kotlin
import com.localbuzz.app.feature.trips.discovery.tripEventDiscoveryGraph
...
tripEventDiscoveryGraph(navController, onOpenTrip = { tripId -> navController.navigate(TripDetailRoute(tripId)) })
```

## 3. Hilt bindings (required for the feature to actually run)

This chunk's file ownership doesn't include `di/`, so nothing below could
be added here:

- `data/repository/ExternalEventDiscoveryRepository` needs a `@Binds` in a
  Hilt module: `abstract fun bindExternalEventDiscoveryRepository(impl:
  ExternalEventDiscoveryRepositoryImpl): ExternalEventDiscoveryRepository`.
  **Not required for this chunk's own screens to compile/run** —
  `TripEventDiscoveryViewModel` constructor-injects the concrete
  `ExternalEventDiscoveryRepositoryImpl` directly (matching
  `AddEventViewModel`'s identical precedent for the same reason). Only
  needed if some other, future call site wants to depend on the interface.
- To close the loop Trips Core's own `feature/trips/INTEGRATION_REQUIREMENTS.md`
  §8 asked for: change `AddEventViewModel`'s constructor parameter from
  `NotConfiguredExternalEventDiscoveryService` to
  `domain.usecase.trips.ExternalEventDiscoveryService` (the interface), and
  add `@Binds abstract fun bindExternalEventDiscoveryService(impl:
  GeminiExternalEventDiscoveryService): ExternalEventDiscoveryService` to a
  Hilt module. Two small, mechanical edits, both outside this chunk's
  ownership (`feature/trips/addevent/AddEventViewModel.kt` and `di/`).

## 4. Required Function export + secret (required to deploy)

- Add `export { discoverExternalEvents } from "./functions/gemini/discoverExternalEvents";`
  to `functions/src/index.ts` (outside this chunk's ownership).
- Requires a `GEMINI_API_KEY` Firebase Secret Manager secret (`defineSecret("GEMINI_API_KEY")`,
  already declared in this chunk's own file) — same secret name
  `moderateBuzzMessage.ts` already declares independently; see
  `SECRETS.md` for this project's secret-provisioning convention.
- **Requires the Blaze plan** — this project is currently on Spark, which
  cannot host any Cloud Function at all (same constraint as every other
  Function here). Not deployed in this environment for that reason.

## 5. Remote Config values (optional, not required by anything this chunk ships)

None required — the daily quota limits (5 free / 25 Pro) are trusted
backend constants (`eventDiscoveryQuota.ts`), not client-configurable.
A future chunk could move them to Remote Config / `appConfig` if product
wants to tune them without a redeploy; not needed for this chunk's own
correctness.

## 6. Firestore rules — no changes required

`externalSearchCache/{cacheId}` and `aiUsage/{uid}/days/{yyyyMMdd}` already
existed in `firestore.rules` (server-only / owner-read-only respectively)
from an earlier chunk, confirmed by reading the current rules before
writing any backend code. This chunk is simply their first real
reader/writer. No new collection, no new rule.

## 7. Firestore indexes — no changes required

Every read this chunk performs (`trips/{tripId}` by ID,
`externalSearchCache/{queryHash}` by ID, `aiUsage/{uid}/days/{yyyyMMdd}` by
ID, `entitlements/{uid}` by ID) is a direct document read, not a query —
no composite index is needed.

## 8. Dependency changes — none

No new npm or Gradle dependency was added. The Gemini providers use plain
`fetch` (Node 22 built-in, matching `geminiModerationProvider.ts`'s own
precedent) rather than `@google/generative-ai` — `functions/package.json`
is outside this chunk's file ownership regardless.

## 9. Emulator setup

No special setup beyond what's already documented in `FIREBASE_SETUP.md` —
this chunk's tests run against the same Firestore + Storage emulator every
other backend test in this repo uses. See
`feature/trips/discovery/FEATURE_STATUS.md` for the exact commands
(including the `jest.rules.config.js` `roots` addition needed to actually
execute this chunk's Firestore-touching tests).

## 10. Post-merge test commands

```text
cd functions
npm run lint
npm run build          -> will only succeed once the concurrent Gemini
                           itinerary-optimization chunk's own pre-existing
                           TypeScript errors (functions/src/services/itineraryOptimization/,
                           functions/src/functions/gemini/optimizeTrip.ts)
                           are fixed -- not something this chunk introduced
                           or can fix from within its own file ownership;
                           see FEATURE_STATUS.md's verification notes.
npm test
npm run test:rules     -> requires jest.rules.config.js's `roots` to
                           include test/eventDiscovery (already added by
                           this chunk)

./gradlew test lint assembleDebug   -> confirm 0 new errors/warnings from
                                       this chunk's files, and that
                                       tripEventDiscoveryGraph is wired
                                       into MainScreen.kt per §2 above
./gradlew :app:compileDebugAndroidTestKotlin
                        -> expected to still fail with the pre-existing
                           AAPT Theme.LocalBuzz gap (PROJECT_STATE.md Known
                           Issues, present since Chunk 4) — not introduced
                           by, or fixable from within, this chunk.
```

## 11. Resource conflicts

None found. `strings_event_discovery.xml` uses the `discovery_` prefix
exclusively — no collisions with any other `strings_*.xml` in the repo
(checked before naming).
