# Trips — integration requirements

Everything a future PR merging Trips Core into `main`/the shared branch
needs to do outside this chunk's own file ownership. Nothing below was (or
could be) done by this chunk itself.

## 1. `tripsGraph()` registration (required)

`core/navigation/MainNavigation.kt` currently imports and calls:

```kotlin
import com.localbuzz.app.feature.trips.tripsScreens
...
tripsScreens(navController)
```

`feature/trips/TripsNavigation.kt` still exposes `tripsScreens` as a
backward-compatible shim (so `MainScreen.kt` compiles **unmodified** today),
but the real, brief-specified entry point is `tripsGraph`. Replace the
import and call site with:

```kotlin
import com.localbuzz.app.feature.trips.tripsGraph
import com.localbuzz.app.core.navigation.EventDetailRoute
...
tripsGraph(navController, onOpenEvent = { eventId -> navController.navigate(EventDetailRoute(eventId)) })
```

Then delete `tripsScreens` from `TripsNavigation.kt` (it becomes dead code
once nothing calls it).

## 2. Dead route in `core/navigation/AppRoutes.kt`

`CreateTripRoute` (a bare `data object`) was defined there before this
chunk and is no longer used — Trips now defines its own
`TripsCreateRoute`/etc. inside `feature/trips/TripsRoutes.kt`, since adding
routes to the shared `AppRoutes.kt` registry is outside this chunk's file
ownership. Safe to delete `CreateTripRoute` from `AppRoutes.kt` once
confirmed unused elsewhere.

## 3. Google Maps API key (required for the map screen to actually render)

`play-services-maps`/`maps-compose` are already dependencies (added in a
prior chunk, "prepared for later"). `AndroidManifest.xml` has **no**
`com.google.android.geo.API_KEY` meta-data yet. Add, inside `<application>`:

```xml
<meta-data
    android:name="com.google.android.geo.API_KEY"
    android:value="@string/google_maps_api_key" />
```

with a real key supplied via a non-committed
`local.properties`/`secrets.properties`-backed string resource (matching
whatever secret-injection convention `SECRETS.md` already uses for other
keys) — never hardcoded directly in the Manifest. Until this exists,
`feature/trips/map/TripMapScreen.kt` correctly renders a "Setup required"
state with a working list-view fallback (`MapsAvailability.isConfigured`
checks for exactly this meta-data at runtime) — the map screen is
functional, just not map-rendering, without this.

## 4. Firestore rules — no changes required

Every CRUD/reorder/optimize operation Trips Core added (`updateTrip`,
`deleteTrip`, `updateTripItem`, `deleteTripItem`,
`batchUpdateSortOrders`) is already covered by the **existing**
`firestore.rules` `trips/{tripId}` and `trips/{tripId}/items/{itemId}`
rules from Chunk 3 (`allow update: if isOwner(...)` with no field
allowlist restriction on update, only on create) — confirmed by reading the
current rules before writing any repository code. No rules or indexes PR is
needed for this chunk's feature set.

## 5. Recommended future Firestore indexes (not required by anything this chunk ships)

`DATA_MODEL.md` §8 already lists `trips: ownerUid+startDate,
ownerUid+status+startDate` as **Planned**. This chunk's own queries
(`observeUserTrips` filters by `ownerUid` only, sorts client-side) don't
need either yet — flagging only because Trips is the query these indexes
were originally planned for, if `observeUserTrips` grows a server-side
`orderBy` in a future chunk.

## 6. Calendar / deep-link requirements

None. `ItineraryCalendarIntent`/`TripShareTextBuilder` use only
already-available Android intents (`ACTION_INSERT`, `ACTION_SEND`) — no new
`AndroidManifest.xml` intent filters, permissions, or deep-link patterns
are needed. Trips does not currently participate in
`core/navigation/DeepLinks.kt` (Chunk 6's `https://localbuzz.app/...`
scheme covers events/specials/businesses only) — adding trip deep links
(`https://localbuzz.app/trips/{tripId}`) is a natural future addition but
was not in this chunk's brief and is not required for anything shipped here.

## 7. Resource conflicts

None found. `strings_trips.xml` uses the `trips_` prefix exclusively (no
collisions with `strings.xml`/`strings_business.xml`/`strings_buzz.xml`/
`strings_explore.xml`). No new Compose component names collide with an
existing shared `core/designsystem` component (verified by grep before
naming each new component in `feature/trips/component/`).

## 8. Future Gemini chunk — what it needs from Trips Core

- `domain.usecase.trips.ExternalEventDiscoveryRequest/Result/Candidate` and
  `TripOptimizationRequest/Proposal/Change/Warning`
  (`domain/usecase/trips/TripGeminiContracts.kt`) — the stable shapes to
  implement against. See that file's doc comments for the "fact fields an
  optimizer may never alter" list.
- Replace `NotConfiguredExternalEventDiscoveryService` with a real
  implementation of `ExternalEventDiscoveryService`, and add a Hilt
  `@Binds` for it (a new `di/` module file — outside Trips Core's
  ownership). `AddEventViewModel` currently constructor-injects the
  concrete `NotConfiguredExternalEventDiscoveryService` directly rather
  than the interface specifically because it couldn't add that binding
  itself; switch it to injecting `ExternalEventDiscoveryService` once a
  real binding exists.
- A real Gemini optimizer only needs to produce a
  `TripOptimizationProposal` tagged `generatedBy = OptimizationSource.GEMINI`
  — `OptimizeScreen`/`ApplyOptimizationProposalUseCase` already handle
  applying/undoing any proposal in that shape, regardless of source.

## 9. Post-merge test commands

```text
./gradlew test        -> Trips adds ~140 new JVM unit tests (core/itinerary,
                          domain/usecase/trips, data/mapper additions,
                          feature/trips ViewModels) — see FEATURE_STATUS.md
                          for the exact count from this chunk's own run.
./gradlew lint         -> confirm 0 new errors, check the warning delta
                          against the pre-Trips baseline in PROJECT_STATE.md
./gradlew assembleDebug -> confirm BUILD SUCCESSFUL with tripsGraph wired
                          into MainScreen.kt per §1 above
./gradlew :app:compileDebugAndroidTestKotlin
                        -> expected to still fail with the pre-existing
                          AAPT Theme.LocalBuzz gap (PROJECT_STATE.md Known
                          Issues, present since Chunk 4) — not something
                          this chunk introduced or can fix from within its
                          file ownership.
```
