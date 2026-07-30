# Notifications & FCM — Feature Status

See `NOTIFICATIONS.md` for the full architecture writeup and
`feature/notifications/INTEGRATION_REQUIREMENTS.md` for exact post-merge
steps. This doc is the chunk brief's requested end-of-chunk report.

**Provenance note**: the bulk of this feature (Firebase Functions backend,
Android permission/channel/token/notification-center/deep-link code, ~28
Kotlin test files, 14 Functions test files) was already implemented and
committed to this repo when this session started — `NOTIFICATIONS.md`
documents it in full. What was missing were this file and
`INTEGRATION_REQUIREMENTS.md` themselves (referenced 5+ times by
`NOTIFICATIONS.md` but never actually written), so this session's job was to
independently verify the existing implementation against the original chunk
brief file-by-file (not just take the design doc's claims on faith), fix
genuine gaps found within this chunk's ownership, and produce these two
required hand-off docs. See "What this session changed" below for exactly
what's new.

## Android permission implementation

`core/notifications/NotificationPermissionChecker.kt` +
`NotificationPermissionState.kt` (`NOT_APPLICABLE`/`GRANTED`/`NOT_REQUESTED`/
`DENIED`/`PERMANENTLY_DENIED`), surfaced through
`feature/notifications/component/NotificationPermissionCard.kt`. Verified
directly against every brief requirement:

1. **Explains value before requesting** — the card shows explanatory copy
   ("Get alerts for saved events, expiring specials, and Buzz replies...")
   in the `NOT_REQUESTED` state; the permission launcher is only invoked
   from that state's button `onClick`, never on first composition.
2. **Requests only after user action** — same mechanism; there is no
   onboarding-consent auto-trigger path in this chunk's own code (the
   pre-existing onboarding Notifications step, outside this chunk, already
   does its own one-time request — this chunk's card is the *settings*
   surface, a separate request opportunity for someone who skipped/denied
   during onboarding).
3. **Continues functioning when denied** — every screen in this feature
   renders regardless of permission state; nothing gates navigation or
   content on it.
4. **Does not repeatedly prompt** — `NotificationPermissionChecker` persists
   a `hasRequestedBefore` flag (SharedPreferences) specifically because
   Android's own APIs can't distinguish "never asked" from "permanently
   denied" otherwise; `resolveState()` uses it plus the
   Activity-supplied `shouldShowRequestPermissionRationale` result to reach
   `PERMANENTLY_DENIED`, whose UI shows no request button at all.
5. **Open Settings after permanent denial** — `NotificationPermissionCard.kt`,
   `Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, ...)`.
6. **Reflects current OS state** — `isGranted()` calls
   `ContextCompat.checkSelfPermission` fresh every read, never a cached
   value.
7. **Preserves category preferences independent of permission state** —
   `NotificationPreferencesDataSource.updatePreferences` merge-writes only
   the `notificationPreferences` map on the private profile document, with
   no read of or dependency on OS permission state anywhere in that path.
8. **No unrelated permissions requested** — only `POST_NOTIFICATIONS`
   appears anywhere in this feature's code.

**This session added** `NotificationPermissionCheckerTest.kt` (10 cases,
Robolectric — real `checkSelfPermission`/`Build.VERSION.SDK_INT` behavior,
matching this codebase's `FirebaseAvailabilityTest` precedent): grant/deny
reflection, below-API-33 short-circuit (`@Config(sdk = [32])`),
`hasRequestedBefore` default/flip/persistence, and all five `resolveState()`
branches. Previously the state-machine logic itself (`resolveState`,
`hasRequestedBefore`) had zero direct test coverage — only indirect coverage
via `NotificationSettingsViewModelTest` asserting the ViewModel stores a
passed-in state.

## FCM registration status

`domain/usecase/notifications/{RegisterFcmTokenUseCase,
TouchFcmTokenLastSeenUseCase, RemoveFcmTokenUseCase, FcmTokenId}.kt` +
`data/repository/FcmTokenRepositoryImpl.kt` against
`fcmTokens/{uid}/tokens/{tokenId}`:

- **Token document ID**: deterministic — SHA-256 of a per-install random
  UUID (`data/datasource/notifications/DeviceIdentifierStore.kt`, DataStore-
  persisted), truncated to 32 hex chars (`FcmTokenId.deriveFcmTokenId`).
  Reinstalling the app generates a new device UUID (and thus a new
  tokenId); the old document becomes stale and is reaped by the backend's
  `removeStaleFcmTokens` — a documented, deliberate tradeoff.
- **Multi-device support**: each device derives its own tokenId under the
  same `uid`, so N devices naturally produce N sibling documents. No shared
  state between devices, no risk of one device's registration clobbering
  another's.
- **One user can't retain another's token**: `registerToken`/`touchLastSeen`/
  `deleteToken` all write under the caller's own `uid` path; `firestore.rules`
  (pre-existing, unchanged) restricts `fcmTokens/{uid}/tokens/**` to
  `isOwner(uid)`.
- **`lastSeenAt` throttling — fixed this session (was a real, confirmed
  gap).** Previously `TouchFcmTokenLastSeenUseCase` called
  `FcmTokenRepository.touchLastSeen` unconditionally on every invocation,
  deferring all throttling to an out-of-ownership call site that doesn't
  exist yet — meaning "throttled" was documented intent, not actual
  behavior. Now: `FcmTokenRepository.getToken(uid, tokenId)` (new method,
  see "File ownership" below) reads the current `lastSeenAt` first; the
  write is skipped when it's within a 4-hour window
  (`TouchFcmTokenLastSeenUseCase.THROTTLE_WINDOW`), using an injected
  `java.time.Clock` (already a project-wide Hilt binding,
  `di/AppModule.kt`, unmodified) for testability. A read failure or a
  token with no `lastSeenAt` yet both **fail open** (the touch proceeds) —
  throttling is a write-volume optimization, never a reason to let a token
  look more stale than it actually is. This makes the use case correctly
  throttled on its own regardless of how often its (still out-of-ownership)
  caller invokes it. 6 new test cases in `TouchFcmTokenLastSeenUseCaseTest.kt`
  cover: no-existing-doc, existing-doc-with-null-`lastSeenAt`,
  within-window (skips), past-window (touches again), read-failure
  (fails open), and repository-failure propagation.
- **No full-token logging**: confirmed by direct grep of
  `FcmTokenRepositoryImpl.kt` and the whole `app/src/main` tree for
  `Log\.|println` touching a `.token` value — zero hits.
- **Handles token-unavailable**: `RegisterFcmTokenUseCase` resolves a
  `null` device token to `DomainError.Unknown` rather than crashing or
  silently no-op'ing.
- **Sign-out cleanup / account switching**: `RemoveFcmTokenUseCase` exists
  and is unit-tested in isolation, but **is not called from any sign-out
  flow** — `SessionCoordinator` (the single place sign-out logic lives,
  per `PROJECT_STATE.md` Chunk 4) is outside this chunk's ownership. See
  `INTEGRATION_REQUIREMENTS.md` §3.
- **Token refresh / real device-token retrieval**: still fully blocked on
  `core/firebase/FcmDeviceTokenProvider.kt`'s `PlaceholderFcmDeviceTokenProvider`
  (always returns `null`) and `LocalBuzzMessagingService.onNewToken` (does
  nothing but a comment) — both outside this chunk's ownership
  (`core/firebase/`, not `core/notifications/`). See
  `INTEGRATION_REQUIREMENTS.md` §1.

## Notification center status

`feature/notifications/{NotificationCenterScreen,NotificationCenterViewModel,
NotificationCenterUiState,NotificationDetailScreen,NotificationDetailViewModel,
NotificationDetailUiState}.kt` against `notifications/{uid}/items/{notificationId}`:

| Requirement | Status |
|---|---|
| Icon/title/body/time/read state | Present (`NotificationRow.kt`) |
| Entity preview | Present where the notification's own fields carry it |
| Deep-link destination | Via `NotificationDeepLinkResolver` (see below) |
| Expired/unavailable state | `expiresAt`-aware rendering |
| Open / Mark read / Mark all read / Refresh / Retry | All implemented, repository-backed |
| Mark unread | Client-side-only override (no `markNotificationUnread` repository method exists — `firestore.rules` only allows setting `readAt`, and "unread" isn't a state the backend needs to know) |
| Delete/dismiss | Client-side-only (session-scoped) — real deletion is impossible by design (`firestore.rules`: `allow create, delete: if false` on this collection, matching `AppNotification.kt`'s "server-created only" doc comment) |
| Loading / Empty / Partial failure | All modeled in `NotificationCenterUiState` |
| Pagination | `limit`-based re-subscription (`LOAD_MORE_STEP = 20`), not a cursor — same documented tradeoff `HomeViewModel` already uses for its own feed |
| Offline cached state | **Not modeled as a distinct UI state** — relies implicitly on the Firestore SDK's default local cache with no dedicated indicator, unlike Home's/Buzz's explicit `isFromCache`-derived offline banners. A real known limitation, not fixed this session (see "Known limitations") |

## Deep link handling

`core/notifications/NotificationDeepLinkResolver.kt`:
`resolveNotificationDestination(type, data)` is an explicit exhaustive
`when` over the 12 `NotificationTypes` constants — never a generic
string/URI parse, never trusts an arbitrary destination from FCM `data`.
Every entity ID is validated non-blank before use; a missing/blank field
resolves to `Unresolvable`, never a destination carrying an empty ID.
`data_export_ready`/`account_deletion_update` route to a generic
`AccountArea` fallback (no dedicated screen exists yet for either). 11
test cases in `NotificationDeepLinkResolverTest.kt` cover every type plus
missing/blank-field and unknown-type cases.

**Deferred-until-authenticated deep link — added this session (was a
complete gap, not a partial one).** The original chunk brief requires: "If
authentication or onboarding is incomplete, preserve the pending deep link
and route after completion." Nothing in the codebase did this — verified by
grepping the entire `app/src/main` tree for any pending-deep-link concept
and finding zero matches. New:
`data/datasource/notifications/PendingNotificationDeepLinkStore.kt` — a
DataStore-backed, JSON-encoded (`kotlinx.serialization`, matching
`OnboardingDraftStore`'s established pattern) store holding at most one
pending `{type, data}` pair, `save`/`consume` (read-and-clear). It
deliberately stores the *raw* type/data, not an already-resolved
`NotificationDestination` — a consumer must still run it through
`resolveNotificationDestination`'s allowlist at consume time, exactly like
an immediate tap, so a stale/tampered persisted value can never skip that
validation. **This is a seam, not a wired feature**: nothing yet calls
`save()` (needs `MainActivity.onNewIntent`/`core.firebase.NotificationRouter`,
both out of ownership) or `consume()` (needs the app-start routing that
decides when auth/onboarding are complete, also out of ownership). See
`INTEGRATION_REQUIREMENTS.md` §4. Not unit-tested directly this session —
following this codebase's own established convention of testing
DataStore-backed classes only indirectly, through a fake, at the point
something actually consumes them (see `DeviceIdentifierStore`/
`OnboardingDraftStore`, neither of which has a dedicated test of its
concrete Android implementation either) — there is no real consumer yet to
write that test against.

## Backend Functions

All 11 required Functions exist under `functions/src/functions/notifications/`,
independently verified (not just trusting `NOTIFICATIONS.md`'s own claims)
by reading the source of every one and the full body of 6 of them in
detail this session:

| Function | Trigger | Verified |
|---|---|---|
| `sendSavedEventReminders` | `onSchedule`, every 15 min | 24h/2h windows, `status == 'published'` only (cancelled never matches) |
| `sendEventChangeNotifications` | `onDocumentUpdated events/{eventId}` | Diffs `startAt`/`endAt`/`venueName`/`status`/`ticketUrl`; drafts and cosmetic-only edits never notify |
| `sendExpiringSpecialNotifications` | `onSchedule`, every 15 min | Single 3h-before-`expiresAt` window |
| `sendWeekendRecommendations` | `onSchedule`, Fridays 10:00 UTC | Documented simplifications (exact-city match, UTC window, events-only, sponsored excluded) — see `NOTIFICATIONS.md` §3.3 |
| `sendTripReminders` | `onSchedule`, daily 08:00 UTC | Trip-starts-tomorrow + today's itinerary items, timezone-aware via the trip's own `timezone` field |
| `sendBuzzReplyNotification` | `onDocumentCreated buzzChannels/{channelId}/messages/{messageId}` | Self-reply and blocked-sender both suppressed (verified: `recipientUid === senderUid` and `isBlocked()` checks) |
| `sendBuzzReactionNotification` | `onDocumentUpdated` (same path) | Known limitation — can't verify the specific reactor's identity/block status, only aggregate count increases (`reactionCounts` has no per-user data) |
| `sendBusinessVerificationNotification` | `onDocumentUpdated businessVerificationRequests/{requestId}` | Notifies owner + every manager on `approved`/`rejected` only |
| `sendBusinessPostExpirationNotification` | `onSchedule`, daily 09:00 UTC | Owner's events/specials ending within 24h |
| `removeStaleFcmTokens` | `onSchedule`, daily 03:00 UTC | 60-day `lastSeenAt` threshold; tokens with no `lastSeenAt` at all are conservatively left alone, not guessed at |
| `expireOldEventsAndSpecials` | `onSchedule`, daily 04:00 UTC | Data-lifecycle prerequisite the two "never fires after expiration" guarantees above depend on |

All 11 go through `notificationDispatcher.dispatchNotification` (single
orchestration point: preference check → dedup'd write → push send →
structured log) — independently read and confirmed correct. Dedup uses the
notification document's own ID as the key (`{uid}_{type}_{entityId}_{scheduledWindow}`,
`notificationWriter.ts`'s `ref.create()`, catching `ALREADY_EXISTS` as
"already sent" rather than an error) — no separate dedup-record collection.
**Not exported from `functions/src/index.ts`** (verified — that file
exports only `healthCheck`/`provisionUserProfile`/`recordEngagement`) and
**not deployed** (Firebase Spark plan, same constraint as every other
Function in this repo).

## Scheduler requirements

Once exported and deployed on a Blaze-plan project, these `onSchedule`
triggers deploy automatically via `firebase deploy --only functions` — no
separate Cloud Scheduler console configuration is needed (Cloud Functions
v2's `onSchedule` provisions its own Scheduler job). Schedules, verified
from source:

| Function | Schedule |
|---|---|
| `sendSavedEventReminders` | every 15 minutes |
| `sendExpiringSpecialNotifications` | every 15 minutes |
| `sendWeekendRecommendations` | Fridays, 10:00 UTC |
| `sendTripReminders` | daily, 08:00 UTC |
| `sendBusinessPostExpirationNotification` | daily, 09:00 UTC |
| `removeStaleFcmTokens` | daily, 03:00 UTC |
| `expireOldEventsAndSpecials` | daily, 04:00 UTC |

(The other 4 Functions are event-triggered — `onDocumentCreated`/
`onDocumentUpdated` — not scheduled.)

## Test results

**This environment has no Node.js, JDK, or Android SDK installed** —
confirmed directly (`Get-Command node`/`java` both fail, no install found
in any common location). Neither `npm run lint/build/test/test:rules` nor
`./gradlew test/lint/assembleDebug` could actually be executed this
session. `NOTIFICATIONS.md` §3.4 records a prior session's real run of the
Functions suite (`npm run test:rules` → 311/311 passed, 41/41 suites,
`npm run lint`/`npm run build` clean) — those numbers are **not
re-verified here** and should not be read as re-confirmed by this session.
This session's verification was static: reading every one of the 11
Function files, the 4 shared services, the contracts file, and (for 4 of
the 14 test files, in full) the actual test bodies, confirming they are
real Firestore-emulator-backed assertions and not placeholders — see the
independent audit summarized above and in git history for this session.

**Recommendation**: before merging, run in an environment with the
toolchain installed:
```bash
cd functions
npm run lint && npm run build && npm test && npm run test:rules

cd ..
./gradlew testDebugUnitTest lint
```
New/changed files this session that specifically need re-verification:
`FcmTokenRepository.kt`, `FcmTokenRepositoryImpl.kt`,
`TouchFcmTokenLastSeenUseCase.kt`, `NotificationUseCaseTestFixtures.kt`,
`TouchFcmTokenLastSeenUseCaseTest.kt`, `NotificationPermissionCheckerTest.kt`,
`PendingNotificationDeepLinkStore.kt`, `NotificationsDataModule.kt` — none
of these were compiled or run this session either; they were written
carefully against this codebase's existing patterns (matched constructor
shapes, existing `DomainResult`/`Clock`/DataStore/`kotlinx.serialization`
conventions already used elsewhere in this exact package) but that is not
a substitute for an actual compile.

## File ownership note

Two edits this session went outside the chunk brief's literal ownership
list, both additive-only (no existing method signature changed, no
existing caller broken), following the exact precedent `feature/buzz/`'s
own `INTEGRATION_REQUIREMENTS.md` set for unavoidable additive interface
changes:

- **`domain/repository/FcmTokenRepository.kt`** gained one new method,
  `getToken(uid, tokenId): DomainResult<FcmTokenInfo?>` — needed so
  `TouchFcmTokenLastSeenUseCase` could implement real throttling itself
  (see "FCM registration status" above) rather than only documenting it as
  someone else's future work. This file is `domain/repository/`, not
  `data/repository/FcmTokenRepository*` (the literal ownership grant).
- **`domain/model/FcmTokenInfo.kt`** was read but not modified (already had
  every field needed — `lastSeenAt: Instant?` — so no change was required
  there).

## Known limitations

- **Offline cached state is not a distinct notification-center UI state** —
  unlike Home's/Buzz's explicit `QuerySnapshot.metadata.isFromCache`-derived
  offline banner, `NotificationCenterUiState` has no equivalent. Adding one
  would mean widening `NotificationRepository.observeNotifications`'s
  return type (a real interface change, not purely additive, since it
  would change every caller's expected shape) — judged not worth doing in
  this session relative to the throttling/permission-test/pending-deep-link
  fixes above, which were either explicit hard requirements (pending deep
  link) or confirmed-broken claims (throttling). Flagged here rather than
  silently left uncovered.
- **Compose/instrumentation coverage is thin and unexecuted.**
  `NotificationsNavigationTest.kt` has exactly 2 `@Test` methods (top-bar
  title render, settings-navigation), and its own doc comment already
  states it was "written but not executed" — blocked by the same
  pre-existing `compileDebugAndroidTestKotlin` AAPT resource-linking
  failure (`resource style/Theme.LocalBuzz not found`) documented in
  `PROJECT_STATE.md`'s Known Issues since Chunk 4, affecting every
  instrumented test file in this repo, not just this feature's. No Compose
  test exists for empty state, unread indicator, mark-all-read, permission
  explanation, open-settings action, or error/retry — not added this
  session given they'd be equally unexecutable and the ViewModel-level
  logic they'd exercise is already covered by
  `NotificationCenterViewModelTest`/`NotificationSettingsViewModelTest`.
- **`sendBuzzReactionNotification` cannot verify the specific reactor's
  identity** — `BuzzMessage.reactionCounts` (out of this chunk's ownership)
  stores only aggregate per-emoji counts, never a reactor uid, so
  self-reaction and per-reactor block checks are structurally impossible
  without a schema change elsewhere. Only the recipient's own preference is
  enforced. See `NOTIFICATIONS.md` §3.3.
- **`sendWeekendRecommendations` reimplements only a fraction of Home's
  ranking engine** and does an N+1 `users` collection scan — acceptable at
  this project's seed-data scale, not at real user-base scale. See
  `NOTIFICATIONS.md` §3.3.
- **Push delivery is not integration-tested against real FCM** — no FCM
  emulator exists; every Firestore-backed test seeds zero tokens, so
  `dispatchNotification`'s push step always short-circuits at the
  empty-token check. `pushDeliveryService.ts`'s batching/stale-removal/
  error-code logic is verified structurally, not by an actual send.
- **The `PendingNotificationDeepLinkStore` seam added this session has zero
  real callers yet** — see "Deep link handling" above and
  `INTEGRATION_REQUIREMENTS.md` §4.
- **This session's changes were never compiled or run** — see "Test
  results" above. The most likely failure mode, if any, is a Kotlin
  compile error in the new/edited files; everything else in this feature
  was already committed and (per `NOTIFICATIONS.md`) previously verified
  in an environment with the toolchain installed.

## Integration requirements

Full detail in `feature/notifications/INTEGRATION_REQUIREMENTS.md`.
Nothing in this feature is reachable from the running app yet — every
integration point (`notificationsGraph()` registration, the Home bell
icon's route swap, `FcmDeviceTokenProvider`'s real implementation,
`LocalBuzzMessagingService`/`NotificationRouter` wiring, sign-out token
cleanup, the pending-deep-link save/consume call sites, `functions/src/index.ts`
exports, 3 missing Firestore indexes, and the `AndroidManifest.xml`
default-notification-channel `<meta-data>` tags) requires editing a file
outside this chunk's ownership boundary, by design.
