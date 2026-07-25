# Gemini Event Discovery — feature status (Chunk E)

See `GEMINI_EVENT_DISCOVERY.md` for the full design writeup. This file is
the completion report: what's implemented, test results, provider
configuration status, and known limitations.

## Implemented

- **Backend** (`functions/src/functions/gemini/discoverExternalEvents.ts` +
  `functions/src/services/eventDiscovery/` +
  `functions/src/contracts/eventDiscovery/`): the full flow from the
  brief — auth, App Check, Zod validation, trip load + ownership check,
  canonical destination/date mismatch rejection, trusted free/Pro quota,
  query-hash cache (`externalSearchCache`), grounded search + structured
  extraction (Gemini/fake/disabled providers), full factuality validation
  and dedup, safe (hashed-uid) structured logging. **Not exported from
  `functions/src/index.ts`** and **not deployed in this environment** —
  same Spark-plan constraint as every other Function in this repo
  (`recordEngagement.ts`/`moderateBuzzMessage.ts`'s doc comments).
- **Android UI** (`feature/trips/discovery/`): Setup, Filters, Results
  (with phased loading), and Detail screens; `TripEventDiscoveryViewModel`
  shared across all four via back-stack-entry scoping;
  `tripEventDiscoveryGraph()` exposed but **not registered anywhere yet**
  (see `INTEGRATION_REQUIREMENTS.md`).
- **Android domain/data**: `domain/usecase/trips/discovery/` contracts +
  `GeminiExternalEventDiscoveryService` (the real
  `ExternalEventDiscoveryService` Trips Core's own integration doc asked
  for), `data/repository/ExternalEventDiscoveryRepository(Impl)`,
  `data/datasource/eventdiscovery/` wire-shape mapper.

## Validation rules

See `GEMINI_EVENT_DISCOVERY.md` §3 for the full factuality table
(source-URL required, http/https only, no invented date, date-range
overlap, cancelled/stale rejection, geographic plausibility, dedup,
low-confidence labeling, never "business verified," server-re-checked
filters).

## Provider configuration status

No `GEMINI_API_KEY` is configured in this environment (this repo has never
had one — see `SECRETS.md`). Verified this chunk builds and every
non-Gemini-specific test passes without one: the callable falls back to
the `Disabled` providers in production or the deterministic `Fake`
providers under the emulator, per the brief's explicit requirement. The
real `GeminiGroundedEventSearchProvider`/`GeminiEventExtractionProvider`
are written and exercised only via their own "no key configured" safe
fallback tests (`functions/test/eventDiscovery/providers.test.ts`) — never
actually called against the live Gemini API in this environment.

## Test results (this environment)

```text
JAVA_HOME=.tools/jdk-17.0.19+10 (Android), .tools/node-v22.23.1-win-x64 + .tools/jdk-21.0.11+10 (Functions emulator)

cd functions
npm run lint                                -> 0 problems (scoped to this chunk's files; see note below)
npx tsc --noEmit (this chunk's files only, excluding two pre-existing
   unrelated broken files -- see note below)  -> 0 errors
npm test (candidateValidation + providers)   -> 29/29 passed
npm run test:rules (real Firestore + Storage
   emulators; jest.rules.config.js roots
   extended to include test/eventDiscovery
   -- see note below)                        -> 45/45 passed, this chunk's
                                                 3 suites; 233/234 passed
                                                 across the FULL existing
                                                 test:rules suite (the one
                                                 failure is a pre-existing,
                                                 timing-sensitive per-minute
                                                 rate-limit test in
                                                 test/rules/recordEngagement.test.ts,
                                                 unrelated to this chunk and
                                                 not touched by it)

./gradlew :app:compileDebugKotlin           -> BUILD SUCCESSFUL, 0 warnings
                                                from any file this chunk touched
./gradlew :app:compileDebugUnitTestKotlin   -> BUILD SUCCESSFUL
./gradlew :app:lintDebug                    -> BUILD SUCCESSFUL, 0 errors,
                                                93 warnings total in this
                                                working tree -- 0 touch any
                                                file this chunk added or
                                                modified (confirmed by
                                                grepping the lint XML report
                                                for every path this chunk owns)
./gradlew :app:testDebugUnitTest            -> 729/730 passed project-wide
                                                (19/19 in this chunk's own
                                                two new test files -- 7
                                                EventDiscoveryFunctionsMapperTest
                                                + 12 TripEventDiscoveryViewModelTest;
                                                the 1 failure is
                                                SubscriptionViewModelTest, a
                                                concurrent sibling chunk's
                                                file in feature/subscription/
                                                -- explicitly outside this
                                                chunk's file ownership,
                                                unrelated to anything here)
./gradlew :app:assembleDebug                -> BUILD SUCCESSFUL,
                                                app-debug.apk produced (35 MB)
```

A real bug was caught by actually running the backend tests, not just by
review: `eventDiscoveryQuota.ts`'s day-key used a dashed `yyyy-MM-dd`
format instead of the `yyyyMMdd` format `DATA_MODEL.md`'s
`aiUsage/{uid}/days/{yyyyMMdd}` path and `recordEngagement.ts`'s own
precedent both use — every quota check was silently reading/writing the
wrong document. Fixed; see `GEMINI_EVENT_DISCOVERY.md` §5. A second, purely
test-side bug (cache pollution across tests sharing the same default
request fixture, not clearing `externalSearchCache` between tests) was
also caught the same way and fixed in the test file itself.

**Environment notes on the two deviations from this chunk's literal file
ownership, both necessary for the above commands to actually run rather
than just being written:**
- `functions/jest.rules.config.js` — `roots` extended to include
  `test/eventDiscovery` (this chunk's Firestore-touching handler tests
  need the same live-emulator environment `test/rules` already gets,
  the same way `recordEngagement.test.ts` does, but this chunk's own test
  directory is `test/eventDiscovery`, not `test/rules`). A one-line,
  additive, non-conflicting change — no other chunk plausibly needs this
  exact exclusion.
- The `npx tsc --noEmit` check above excludes
  `functions/src/services/itineraryOptimization/`,
  `functions/src/contracts/itineraryOptimization/`, and
  `functions/src/functions/gemini/optimizeTrip.ts` — a concurrent sibling
  chunk's untracked, in-progress, currently-broken work (pre-existing
  `noUncheckedIndexedAccess`/`exactOptionalPropertyTypes` violations, none
  authored by this chunk), which also blocks the project-wide
  `npm run build`/`npm run lint` from succeeding today. Confirmed by
  running the whole-project build and observing every single error is in
  those three paths.

**Compose instrumented tests**:
`app/src/androidTest/java/com/localbuzz/app/ui/TripEventDiscoveryNavigationTest.kt`
— written and reviewed, following the exact `HiltAndroidRule`/
`createAndroidComposeRule<HiltTestActivity>()` pattern every other
instrumented test in this repo uses. **Not executed** — the pre-existing
`compileDebugAndroidTestKotlin` AAPT `Theme.LocalBuzz` gap documented since
Chunk 4 blocks every instrumented test in the repo, not just this one.

## Known limitations

1. **No destination/date editing on the Setup screen** — see
   `GEMINI_EVENT_DISCOVERY.md` §8. Radius/categories/filters are fully
   editable; destination and dates are read-only, sourced from the trip.
2. **`GeminiExternalEventDiscoveryService` is not wired into
   `AddEventViewModel` yet** — see `INTEGRATION_REQUIREMENTS.md`.
3. **No real Gemini key exercised in this environment** — the real
   provider classes are written and their safe-fallback behavior is
   tested, but never actually called against the live API here.
4. **Pagination is a simple offset, not a persistent scroll cursor** — see
   `GEMINI_EVENT_DISCOVERY.md` §8.
5. **Compose instrumented tests are unexecuted** in this environment — see
   above.
