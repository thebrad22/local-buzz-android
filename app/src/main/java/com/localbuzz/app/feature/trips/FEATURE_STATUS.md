# Trips — feature status (Chunk D, Trips Core)

## Implemented

- **Trip list** (`feature/trips/TripsScreen.kt`/`TripsViewModel.kt`): Upcoming/Past/Archived tabs, trip cards (destination, dates, planned-day progress, item count, next activity, conflict indicator, offline label), empty/loading/error/offline/signed-out states, retry, FAB to create.
- **Create trip** (`feature/trips/create/`): 7-step stepper exactly matching `APP_SPEC.md` §4.4 — Destination (name + geocoded search via the existing `GeocodingRepository`) → Dates (native `DatePickerDialog`) → Interests (reuses onboarding's `InterestCategory` taxonomy for stable IDs) → Traveler type/Budget → Pace → Transportation → Review. Per-step and full-form validation (`domain.usecase.trips.TripValidation`), best-effort timezone resolution at destination selection.
- **Edit trip** (`feature/trips/edit/`): single-screen form (name, dates, interests, archive toggle, delete-with-confirmation) — deliberately not a stepper, since editing is direct-manipulation, not progressive disclosure.
- **Trip detail** (`feature/trips/detail/`): header (destination/dates/Share/Map/Edit/Find Events/Optimize), day-by-day sections (including an explicit "Unscheduled" bucket), itinerary item cards with conflict badges and "X.X mi from previous stop", Add Item FAB, empty-day and empty-trip states, offline banner.
- **Itinerary item types**: local event, external event (contract-ready, no discovery backend yet), custom, meal, travel, lodging — all `TripItemType` values from Chunk 3's model are usable.
- **Custom itinerary items** (`feature/trips/itemeditor/`): one screen backs both create and edit; title/date/time/venue/address/coordinates/cost/notes/fixed-flexible, with full validation. Editing a LOCAL_EVENT/EXTERNAL_EVENT item locks its "fact" fields (title/venue/address/cost) to read-only, leaving schedule/fixed/notes editable.
- **Add LocalBuzz event / Find Events** (`feature/trips/addevent/`, one screen serving both features — see `TRIPS.md` §3): saved events, events published near the destination, destination/dates/interest summary, external-discovery status card (always `NOT_CONFIGURED`, never fabricated).
- **Reordering**: accessible Move Up/Move Down controls (see "Known limitations" for why not drag-and-drop), persisted as one batched Firestore write per move, never one write per drag frame.
- **Conflict detection** (`core/itinerary/ConflictDetector.kt`): time overlaps, end-before-start, outside-trip-dates, duplicate events, impossible-same-time (two fixed items), missing-time (informational) — see `TRIPS.md` §4 for the full table.
- **Distance** (`core/itinerary/ItineraryDistanceCalculator.kt`): Haversine between consecutive same-day items, unit from `GeoDistance` (miles), `null` (never guessed) when coordinates are missing. Never presented as drive/transit time.
- **Trip map** (`feature/trips/map/`): markers, day filter, selected-item card, fit-bounds, list fallback, and an honest "Setup required" state (`MapsAvailability`) since no Maps API key is configured yet — see `TRIPS.md` §10.
- **Share**: trip and per-item plain-text formatting (`core/itinerary/TripShareTextBuilder.kt`) via the existing `ExternalIntents.launchShare`, never a Firestore path.
- **Calendar**: per-item `ACTION_INSERT` insertion (`core/itinerary/ItineraryCalendarIntent.kt`), never writes directly, never requests `WRITE_CALENDAR`.
- **Offline**: every read is a real-time Firestore listener surfacing `CachedValue.isFromCache` as a non-blocking banner; Firestore's own persistence cache (already enabled) makes previously loaded trips viewable offline and queues edits for reconnect — see `TRIPS.md` §9 for why no WorkManager code was added.
- **Basic Optimization** (`domain/usecase/trips/BasicItineraryOptimizer.kt` + `feature/trips/optimize/`): deterministic per-day reorder — preserves fixed items exactly, groups geographically close flexible items when every one has coordinates (falls back to time-sort + a warning otherwise), never touches date/startTime/endTime, flags existing conflicts as warnings. Diff-style preview, explicit Accept, and Undo (re-applies the same changes with previous/proposed swapped). Always labeled "Basic Optimization," never "Gemini optimization."
- **Future Gemini contracts** (`domain/usecase/trips/TripGeminiContracts.kt`): `ExternalEventDiscoveryRequest/Result/Candidate`, `TripOptimizationRequest/Proposal/Change/Warning` — Basic Optimization already produces output in this exact shape, tagged `generatedBy = BASIC`, so a future Gemini implementation is a drop-in second producer.

## Basic Optimization behavior (explicit, per the brief)

- Preserves fixed items: **always** — fixed items never appear in a proposal's `changes` at all.
- Sorts by date and time: within a day, flexible items without coordinates fall back to a start-time sort.
- Groups geographically close flexible items: greedy nearest-neighbor from the day's first fixed item, **only** when every flexible item that day has coordinates.
- Never alters factual event times: true by construction — the optimizer only ever proposes a `sortOrder` change, never touches `date`/`startTime`/`endTime`.
- Flags conflicts: existing `ConflictDetector` output is attached as `TripOptimizationWarning`s, never silently resolved.
- Requires user approval: nothing is written to Firestore until `OptimizeUiAction.Accept`.
- Supports undo: `ApplyOptimizationProposalUseCase.undo` reverses a just-applied proposal exactly, using the same proposal's `previousSortOrder` values.

## Test results (this environment)

```text
JAVA_HOME=.tools/jdk-17.0.19+10

./gradlew :app:compileDebugKotlin           -> BUILD SUCCESSFUL, 0 warnings from any Trips file
./gradlew :app:compileDebugUnitTestKotlin   -> BUILD SUCCESSFUL
./gradlew :app:testDebugUnitTest            -> BUILD SUCCESSFUL, 666/666 passed, 0 failures, 0 errors
                                                (~127 of these are new this chunk: core/itinerary,
                                                domain/usecase/trips, feature/trips ViewModels,
                                                and the TripMapper/TripItemMapper update-map
                                                additions — the rest are carried-over suites from
                                                concurrent work already in this working tree)
./gradlew :app:lintDebug                    -> BUILD SUCCESSFUL, 0 errors. Found and fixed 1 real
                                                error on the first pass (UnrememberedMutableState —
                                                MarkerState built inline in TripMapScreen's Marker
                                                loop without remember()). 8 new warnings, all
                                                UnusedResources on strings_trips.xml — identical
                                                pattern to the existing strings_business.xml (19)
                                                and strings_buzz.xml (8), which centralize a few
                                                strings for localization-readiness without wiring
                                                every one through stringResource() (matches that
                                                file's own documented convention). No other new
                                                warnings anywhere in feature/trips, core/itinerary,
                                                or domain/usecase/trips.
./gradlew :app:assembleDebug                -> BUILD SUCCESSFUL, app-debug.apk produced (36.9 MB)
./gradlew :app:compileDebugAndroidTestKotlin -> fails with the exact same pre-existing
                                                "AAPT: error: resource style/Theme.LocalBuzz not
                                                found" documented in PROJECT_STATE.md's Known
                                                Issues since Chunk 4 — confirmed by running it,
                                                not assumed. Not something this chunk introduced or
                                                can fix from within Trips Core's file ownership.
```

A real bug was caught by actually running the tests, not just by review: `TripDetailViewModel`/`EditTripViewModel`/`TripMapViewModel`/`OptimizeViewModel` initially used `savedStateHandle.toRoute<Route>()` to read their route argument (matching `EventDetailViewModel`'s existing pattern) — this compiles fine and works in real navigation, but a plain `SavedStateHandle(mapOf("tripId" to tripId))` in a unit test does **not** correctly populate what `toRoute()` needs; it silently produced the literal string `"null"` instead of throwing, so the ViewModel would fetch a nonexistent trip and load NotFound. Fixed by switching to direct `savedStateHandle.get<String>("tripId")` reads (matching `ItemEditorViewModel`/`AddEventViewModel`, which already used that form and whose tests passed immediately) — correct in both real navigation and unit tests, since Navigation Compose populates the same per-field keys either way.

## Compose UI tests

`app/src/androidTest/java/com/localbuzz/app/ui/TripsNavigationTest.kt` — written and reviewed, following the exact `HiltAndroidRule`/`createAndroidComposeRule<HiltTestActivity>()` pattern every other instrumented test in this repo uses, exercising `tripsGraph` directly. **Not executed** — `:app:compileDebugAndroidTestKotlin` fails with the pre-existing AAPT gap above, which blocks every instrumented test in the repo, not just this one (confirmed by actually running the command).

## Known limitations

1. **Reordering is Move Up/Move Down, not drag-and-drop.** The brief explicitly lists this as an accepted alternative ("Drag and drop, or Accessible Move Up/Move Down controls"). Chosen for correctness/testability within this chunk's scope — a real drag gesture with live reordering feedback is a reasonable follow-up.
2. **No live event-status resolution on trip items.** A `TripItem` referencing a LocalBuzz event shows the display snapshot taken at add-time (title/date/time/venue/cost) — if the source event is later cancelled or rescheduled, the trip item doesn't automatically reflect that. This matches the "don't duplicate the public event as a client-authoritative record" instruction (the `eventId` reference itself never goes stale, only the display snapshot), but resolving live status against `EventRepository.observeEvent` on the detail screen would be a good follow-up.
3. **No real cover-image upload for trip cards.** `APP_SPEC.md` calls for a "cover image" on trip list cards; no Storage upload flow was in this chunk's scope (would need `storage.rules` changes outside Trips Core's ownership), so `TripCard` renders a deterministic color tile keyed off the destination text instead.
4. **Time entry is a plain text field (`HH:mm`), not a native time picker.** `TripItemValidation` rejects unparseable input, but a `TimePickerDialog` (mirroring the existing `DatePickerDialog` usage) would be a nicer follow-up.
5. **Trip map only renders with a configured Google Maps API key**, which doesn't exist in this checkout yet (`AndroidManifest.xml` edits are outside this chunk's ownership) — `MapsAvailability` detects this honestly and falls back to a working list view. See `INTEGRATION_REQUIREMENTS.md` §3 for the exact meta-data entry needed.
6. **No WorkManager-based background sync/retry.** `androidx-work-runtime-ktx` is in the version catalog but not applied as a dependency in `app/build.gradle.kts` (outside this chunk's ownership to add). Firestore's own offline persistence (already enabled app-wide) covers "previously loaded trips stay viewable offline, edits queue on reconnect" without it — a dedicated retry/sync worker would only add value for background-triggered sync, which nothing in this chunk's UI needs yet.
7. **`observeUserTrips` has no server-side sort/pagination** — it filters by `ownerUid` only and sorts client-side (a user's trip count is expected to be small). `DATA_MODEL.md` §8 already lists the composite indexes (`ownerUid+startDate`, `ownerUid+status+startDate`) this could use if it grows a server-side `orderBy` later.
8. **Compose instrumented tests are unexecuted** in this environment — see above.

## Gemini-ready contracts

`domain/usecase/trips/TripGeminiContracts.kt` — see `TRIPS.md` §6 for the full writeup. No Gemini network call exists anywhere in this chunk, matching the brief's explicit exclusion.

## Integration requirements

See `feature/trips/INTEGRATION_REQUIREMENTS.md` for the complete list (all items outside this chunk's file ownership): `tripsGraph()` registration in `MainScreen.kt` (a working `tripsScreens()` shim exists in the meantime), the dead `CreateTripRoute` in `AppRoutes.kt`, the Google Maps API key, and what a future Gemini chunk needs.
