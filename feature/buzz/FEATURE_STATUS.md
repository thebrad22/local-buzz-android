# Buzz — Feature Status

See `BUZZ.md` for the full architecture writeup and
`feature/buzz/INTEGRATION_REQUIREMENTS.md` for exact post-merge steps.
This doc is the chunk brief's requested end-of-chunk report.

## Implemented chat functionality

- **Pro entitlement gate** — `BuzzUiState.SubscriptionRequired`, backed by
  the existing `core.billing.EntitlementRepository` (Chunk 1's no-op
  interface — always non-Pro today, no release-accessible bypass anywhere
  in this chunk's code). Pro branding, benefits copy, "View Pro Plans"
  (navigates to the existing `SubscriptionRoute`), "Restore access"
  (calls `EntitlementRepository.refresh()`, shows a real error state if
  still not entitled afterward), loading/error states. No fake prices, no
  billing implementation.
- **Local area channels** — `ResolveNearestBuzzChannelUseCase` resolves
  the nearest admin-created `buzzChannels` doc to the user's onboarding
  home location (city-level, never an exact address). Honest
  `NoChannelNearby` empty state when none exists within 50 mi — never a
  fabricated channel.
- **Real-time messages** — unchanged, pre-existing `BuzzRepository.observeMessages`
  (Firestore listener, newest-50, oldest-first display), now also
  surfacing `QuerySnapshot.metadata.isFromCache` for the offline banner.
- **Older-message pagination** — new one-shot `getOlderMessages`
  (`startAfter` cursor), prepended into the loaded list, `hasMoreOlderMessages`
  flips false on an empty page. Triggered by scroll-position proximity to
  the top of the loaded list.
- **Replies** — `replyToMessageId` (pre-existing field/rules support),
  reply preview above the composer, a dedicated `BuzzRoutes.Thread` screen
  (root message + its replies, one-shot load, its own small composer).
- **Reactions** — full UI/repository/domain implementation
  (`BuzzReaction`, `BuzzReactionEmoji`, a 6-emoji approved set, live
  per-message subcollection observation, counts always derived from real
  documents, never a trusted client-written aggregate). **Not yet
  functional** — the write path needs a `firestore.rules` addition outside
  this chunk's ownership; see "Known limitations" below and
  `INTEGRATION_REQUIREMENTS.md` §4a.
- **Optional images** — Android Photo Picker only, no broad storage
  permission, two-pass sampled decode + iterative JPEG-quality reduction
  (matching `FirebaseProfileImageRepositoryImpl`'s pattern), uploaded to
  the pre-existing `buzz/{channelId}/{uid}/{messageId}/{fileName}` Storage
  path using the same client-generated Firestore doc ID for both, upload
  progress surfaced in the composer.
- **Edit own messages** — configurable window via `BuzzMessage.EDIT_WINDOW_MINUTES`
  (15 min, matching the existing `firestore.rules` bound), enforced
  server-side by rules (unchanged, pre-existing) and mirrored client-side
  to decide whether to show the Edit action at all.
- **Soft-delete own messages** — unchanged, pre-existing repository
  method, wired into the new message-action menu.
- **Reporting** — `BuzzReportRoute`/`BuzzReportScreen`/`BuzzReportViewModel`
  (new, Buzz-owned), reusing the existing `ReportContentSheet` composable
  and `ReportRepository` directly (not the shared `feature.details.report.*`
  screen — see `BUZZ.md` §6 for why). Buzz's own reason set (Spam/
  Harassment/Scam/Explicit content/Personal information/Violence/Other),
  optional-details length limit (existing `Report.MAX_DETAILS_LENGTH`),
  authenticated-only, no moderator-field client writes (unchanged rules),
  a 1-minute in-memory submission cooldown matching the existing
  `EventDetailViewModel`/`SpecialDetailViewModel`/`BusinessDetailViewModel`
  `isReportOnCooldown()` pattern, a success state.
- **Blocking** — calls the existing `BlockRepository` directly; the
  visible message list filters out any blocked author's messages
  client-side, live, via `ObserveVisibleBuzzMessagesUseCase`.
- **Offline/reconnect states** — `ConnectionState` derived from
  `QuerySnapshot.metadata.isFromCache`, matching Home's established
  offline-banner mechanism (no separate connectivity model invented).
  `ConnectionState.RECONNECTING` exists in the type but nothing currently
  distinguishes "actively reconnecting" from "offline" (Firestore's
  snapshot metadata doesn't expose that distinction directly) — a known,
  minor gap, see below.
- **Moderator actions** — Hide/Remove/Restore work today for any account
  an admin manually grants the `moderator` custom claim to (verified
  against the real rules emulator — `firestore.rules`'s existing
  `isModerator()` gate already permits it). Escalate/Recommend-suspension
  are additive `moderationLabels` tags, not `Report` mutations (`BUZZ.md`
  §5) — genuinely functional, not just prepared, but intentionally
  low-power (no suspension/ban is ever triggered).
- **Gemini-ready moderation backend** — see the dedicated section below.

## Moderation provider status

`moderateBuzzMessage` (`functions/src/functions/moderation/`) runs
post-creation (async, not a pre-post gate — `BUZZ.md` §4 explains why the
existing rules make a pre-post gate impossible without a rule change).
Auth + author/moderator authorization, App Check (`enforceAppCheck`
matching every other callable in this repo), per-uid rate limiting (20/min,
transactional counter), Zod schema validation, a `ModerationProvider`
interface with two implementations:

- **`FakeModerationProvider`** — deterministic keyword rules, used under
  the emulator and by every test. The project builds and this function is
  fully exercisable with **zero Gemini key configured**, as required.
- **`GeminiModerationProvider`** — real `fetch` call to the Gemini REST API
  (no new npm dependency added), `defineSecret("GEMINI_API_KEY")`-backed.
  **Never throws** — every failure mode (missing key, network error,
  non-2xx, malformed/schema-invalid JSON) degrades to `{ label: "uncertain",
  confidence: 0 }`, the mandated safe fallback. Not exercised against a
  real Gemini API in this environment (no key available) — its safe-fallback
  paths are, though (`functions/test/moderationProviders.test.ts` mocks
  `fetch` directly to exercise every failure branch).

Not exported from `functions/src/index.ts` (explicit brief instruction)
and not deployed (Spark plan, same as every other Function in this repo) —
see `INTEGRATION_REQUIREMENTS.md` §7/§8.

## Test results (this environment, actually executed)

```text
cd functions
npm run lint                                -> 0 problems
npm run build                                -> success
npm test                                     -> 25/25 passed (2 suites:
                                                 healthCheck.test.ts,
                                                 moderationProviders.test.ts)
npm run test:rules (real Firestore+Storage
   emulators, maxWorkers: 1)                -> 177/177 passed, 17/17 suites
                                                (includes moderateBuzzMessage.test.ts's
                                                 11 handler tests and buzz.rules.test.ts's
                                                 2 new pending-integration denial tests)

./gradlew testDebugUnitTest                  -> Final numbers, from a genuinely from-scratch
   (--no-daemon --no-build-cache            build (app/build deleted entirely, then rebuilt
   --no-configuration-cache)                 with every cache disabled — see the environment
                                              note below for why that mattered): 546/549
                                              passed. The 3 failures are all
                                              `ExploreFiltersTest` — feature/explore/,
                                              explicitly outside this chunk's ownership,
                                              pre-existing in the uncommitted working tree
                                              before this chunk started (confirmed via
                                              `git status` at session start), untouched by
                                              any file this chunk modified. Every
                                              Buzz-related test passed on every run:
                                              `BuzzMapperTest` (10), `BuzzReactionTest` (6),
                                              `ObserveVisibleBuzzMessagesUseCaseTest` (5),
                                              `ResolveNearestBuzzChannelUseCaseTest` (3),
                                              `BuzzViewModelTest` (17),
                                              `BuzzReportViewModelTest` (4),
                                              `BuzzThreadViewModelTest` (4) — 49 total.

./gradlew lint                               -> 2 errors, 159 warnings. Both errors are in
                                                 feature/explore/ (`ExploreNavigation.kt`'s
                                                 `UnrememberedGetBackStackEntry`,
                                                 `ExploreMapScreen.kt`'s
                                                 `UnrememberedMutableState`) — pre-existing,
                                                 outside this chunk's ownership, untouched.
                                                 Zero lint errors in any Buzz file. One
                                                 Buzz-attributable warning
                                                 (`BuzzViewModel.kt`, `UseKtx` —
                                                 `Uri.parse()`) was found and fixed in place
                                                 (`.toUri()`, matching Chunk 5's own
                                                 precedent of fixing its newly-introduced
                                                 `UseKtx` instances rather than leaving
                                                 them). The 8 `strings_buzz.xml`
                                                 `UnusedResources` warnings are expected:
                                                 this codebase doesn't route UI copy through
                                                 string resources anywhere else either (see
                                                 `BUZZ.md`'s strings_buzz.xml note) — these
                                                 exist for the chunk brief's explicit "use
                                                 strings_buzz.xml" instruction, ready for a
                                                 future chunk to wire up. The warning count
                                                 rose from the pre-chunk baseline of 148
                                                 mostly from new-test-file coroutines
                                                 opt-in notices (`@OptIn(ExperimentalCoroutinesApi::class)`
                                                 not added, matching this codebase's existing
                                                 unsuppressed convention for every other
                                                 `Dispatchers.setMain`/`resetMain` test) —
                                                 every other warning is a pre-existing
                                                 `feature/explore/`/`libs.versions.toml`
                                                 dependency-freshness warning, unrelated to
                                                 this chunk.

./gradlew assembleDebug                      -> BUILD SUCCESSFUL. `app-debug.apk` produced
                                                 (36 MB) — confirms the module assembles even
                                                 though `lintDebug` (a separate Gradle task)
                                                 reports the 2 pre-existing explore/ errors
                                                 above; `assembleDebug` doesn't depend on
                                                 `lintDebug` in this project's task graph.
```

**Environment note on getting these final numbers**: several verification runs mid-session hit a
Windows-specific Gradle/KSP/Hilt incremental-build corruption — `hiltJavaCompileDebug` failing
with `cannot find symbol ... MyBusinessesViewModel_HiltModules_KeyModule_Provide_LazyMapKey`
(`feature/business/`, a file this chunk never touched) and separate `java.io.IOException:
Unable to delete directory` file-lock errors from `./gradlew clean` — caused by running many
overlapping background Gradle invocations in this one long session, not by anything in this
chunk's actual source changes. Confirmed by deleting `app/build` directly (bypassing the
locked `clean` task) and rebuilding fully from scratch with `--no-build-cache
--no-configuration-cache`, which reproduced none of those errors — only the pre-existing
`ExploreFiltersTest`/lint findings above. Recorded here per this project's own "document what
was actually observed" convention rather than silently omitted.

Compose instrumented tests (`BuzzScreenTest.kt`): written, **not executed**
— same pre-existing `compileDebugAndroidTestKotlin` AAPT resource-linking
failure documented in `PROJECT_STATE.md`'s "Known issues" and every prior
chunk's instrumented test file (`HomeScreenTest.kt` etc.), unrelated to
this chunk.

## Entitlement limitations

None beyond what's inherent to depending on the still-no-op
`core.billing.EntitlementRepository` — this chunk cannot make Buzz
actually Pro-gated in a live sense until a future billing chunk backs
that interface for real. The seam is already correct (`BuzzViewModel`
depends only on the interface), so no Buzz code will need to change when
that happens.

## Integration requirements

Full detail in `feature/buzz/INTEGRATION_REQUIREMENTS.md`. Summary of
what's blocked pending a change outside this chunk:

1. **Reactions don't work yet** — needs a new `firestore.rules` block for
   `buzzChannels/{channelId}/messages/{messageId}/reactions/{uid}`.
   Confirmed today: the write is correctly denied under current rules
   (two tests in `buzz.rules.test.ts` document this).
2. **Slow mode is client-side-only** — server enforcement needs a new
   `slowMode` tracker subcollection + rule + a small `BuzzRepositoryImpl`
   change to batch it into `sendMessage`, deliberately not done this
   chunk (doing it without the rule would break message sending outright
   — `BUZZ.md` §3).
3. **Moderation checks silently no-op** — `moderateBuzzMessage` isn't
   exported from `functions/src/index.ts` yet (explicit brief instruction)
   and isn't deployed (Spark plan). Every call fails with
   `BackendUnavailable`, handled as a non-fatal no-op matching every other
   unconfigured-backend call site in this codebase.
4. No Storage rule, Remote Config, or notification-dependency changes are
   required for what this chunk *does* ship.

## Known limitations

- **Reactions and server-enforced slow mode are genuinely non-functional
  in production today** — fully implemented in code, blocked purely on
  the rules change described above. This is the single biggest thing this
  chunk could not close the loop on itself, by design (file ownership).
- **`ConnectionState.RECONNECTING` is never actually emitted** — Firestore's
  `metadata.isFromCache` only distinguishes cache-vs-server, not
  "actively retrying a connection." A real reconnecting indicator would
  need a separate `Firestore.enableNetwork()`/network-state signal this
  chunk didn't build (not explicitly required data was available for it,
  and inventing a fake signal felt worse than an honest gap). `OFFLINE`
  correctly covers the case that matters (stale, but usable, cached data).
- **Author avatars/display names require an extra Firestore read per
  unique author** (`publicProfiles/{uid}`, one-shot, cached per session) —
  `BuzzMessage` intentionally carries no denormalized author snapshot
  (adding one would need a `firestore.rules` field-set change this chunk
  can't make safely without verifying it wouldn't tighten/break the
  existing, already-tested create rule — see `BUZZ.md`). Fine at today's
  message volumes; worth denormalizing in a future chunk that also owns
  the rules file.
- **`SavedStateHandle.toRoute<T>()` needs Robolectric to decode correctly
  in a plain unit test** — discovered while writing `BuzzThreadViewModelTest`:
  a plain `StandardTestDispatcher`-only JUnit test (no `@RunWith(RobolectricTestRunner::class)`)
  decodes `BuzzRoutes.Thread`'s fields to `null` despite their non-nullable
  `String` type, because the default Android stub jar
  (`unitTests.returnDefaultValues = true`) doesn't replicate real
  `Bundle`/`SavedStateHandle` behavior. `org.robolectric:robolectric` was
  already a test dependency in `gradle/libs.versions.toml` (used by the
  pre-existing `FirebaseAvailabilityTest`) — no build-file change was
  needed. `BuzzThreadViewModelTest` and `BuzzReportViewModelTest` are both
  `@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])` (matching
  `FirebaseAvailabilityTest`'s exact SDK pin, for the same
  Robolectric-`android-all`-jar-lag reason documented there), and their
  route-derived assertions (`repository.lastReplyToMessageId`,
  `reportRepository.lastEntityId`) now verify the real decoded values, not
  a worked-around approximation. Worth noting for future chunks: the
  pre-existing `EventDetailViewModelTest`'s identical
  `SavedStateHandle(mapOf("eventId" to "event-1"))`-for-`toRoute<EventDetailRoute>()`
  pattern is a plain (non-Robolectric) test and likely has this same
  latent gap — its assertions just never happen to depend on the decoded
  ID's exact value, so it's never surfaced there. Not fixed here since
  `EventDetailViewModelTest.kt` is outside this chunk's ownership.
- **No moderation-queue review UI** — `moderateBuzzMessage` writes
  uncertain results to the pre-existing, previously-unused `moderationQueue`
  collection; nothing in this app reads it yet. Out of this chunk's scope
  (the brief asks for message-level moderator actions, not a queue
  screen) — flagged as an admin dependency in `INTEGRATION_REQUIREMENTS.md` §11.
- **No Buzz-triggered push notifications** — `PrivateProfile.notificationPreferences.buzzReplies`
  already exists but nothing sends FCM for new Buzz activity yet
  (`INTEGRATION_REQUIREMENTS.md` §10).
- **`domain/model/BuzzReaction.kt`, `domain/model/BuzzModerationCheckResult.kt`,
  `domain/model/BuzzMessagePage.kt`, and edits to `data/mapper/BuzzMapper.kt`
  and `core/navigation/AppRoutes.kt`** are outside this chunk's literal
  file-ownership list (only `domain/usecase/buzz/`, not `domain/model/`,
  is listed for the domain layer; `data/mapper/` isn't listed at all;
  `core/navigation/AppRoutes.kt` isn't a "root NavHost" but also isn't
  explicitly Buzz-scoped). Each is additive-only (no existing file's prior
  content was changed, only new Buzz-prefixed types/objects added) and
  follows this codebase's own established per-chunk precedent (`HomeRoutes`
  living in the same shared `AppRoutes.kt`, `BuzzChannel`/`BuzzMessage`
  already living in `domain/model/` from an earlier chunk). Flagged here,
  in `BUZZ.md`'s file-ownership note, and inline at each edit site rather
  than done silently.
- **A full `./gradlew compileDebugKotlin` transiently failed twice early
  in this session** with errors entirely inside `feature/explore/` and
  `feature/business/register/` (files this chunk never touched, already
  present and broken in the uncommitted working tree before this session
  started). A later full recompile succeeded cleanly (`BUILD SUCCESSFUL`,
  zero errors anywhere, including those files) — noted here for an honest
  record of what was actually observed, not because it indicates an
  unresolved problem in the final state.
