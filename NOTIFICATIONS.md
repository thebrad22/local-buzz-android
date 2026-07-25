# LocalBuzz — Notifications & FCM

Design writeup for the Notifications and FCM chunk (Chunk I), matching the
style of `DETAIL_SCREENS.md`/`HOME_FEED.md`/`ENGAGEMENT_ANALYTICS.md`. Covers
both halves of the feature — the Firebase Functions backend (built and
verified in this session) and the Android app (`feature/notifications/`,
`core/notifications/`, `domain/usecase/notifications/`,
`data/datasource/notifications/`, plus targeted edits to
`FcmTokenRepositoryImpl.kt`/`NotificationRepositoryImpl.kt`) — see
`feature/notifications/FEATURE_STATUS.md` for the Android side's own
detailed status and `feature/notifications/INTEGRATION_REQUIREMENTS.md` for
every out-of-ownership change another session needs to apply before this
feature is reachable in the running app.

## 1. Scope and starting point

Earlier chunks already scaffolded the data layer this chunk builds on:
`domain/model/FcmTokenInfo.kt`/`AppNotification.kt`, their DTOs/mappers,
`domain/repository/FcmTokenRepository.kt`/`NotificationRepository.kt`
(interfaces, unimplemented-by-caller), `FcmTokenRepositoryImpl.kt`/
`NotificationRepositoryImpl.kt` (already functionally complete against
those interfaces), `firestore.rules` rules for both `fcmTokens/{uid}/tokens/{tokenId}`
(full owner CRUD) and `notifications/{uid}/items/{notificationId}` (owner
read + `readAt`-only update, server-only create), one Firestore index
(`items`: `readAt` asc + `createdAt` desc), `NotificationPreferences` (9
boolean categories) nested on `PrivateProfile`, onboarding's Notifications
step (permission request + preference toggles, one-time), a
`FirebaseMessagingService` stub (`LocalBuzzMessagingService.kt`), a
`NotificationRouter` stub, and a `FcmDeviceTokenProvider` placeholder
returning `null`. `functions/src/functions/notifications/` and its
`services`/`contracts` siblings were empty placeholders. Nothing else
notification-related existed. See `feature/notifications/FEATURE_STATUS.md`
§1 for the exact code snapshots this chunk started from.

## 2. Cross-platform type contract

Kotlin and TypeScript share no type system, so the following string values
are a contract by convention — both sides must use them verbatim:

**Notification types** (`AppNotification.type` / FCM data payload `type` key)
— `functions/src/contracts/notifications/notificationContracts.ts`'s
`NOTIFICATION_TYPES`, mirrored by the Android side's own type constants
(`core/notifications/NotificationTypes.kt`, see `FEATURE_STATUS.md`):
```
event_reminder, event_updated, event_cancelled, special_expiring,
weekend_recommendation, buzz_reply, buzz_reaction, business_verification,
business_post_expiring, trip_reminder, data_export_ready, account_deletion_update
```
The last two (`data_export_ready`, `account_deletion_update`) are reserved
for a future Account-management chunk — part of the allowlist on both sides
from day one, but no Function in this chunk emits them.

**Notification preference categories** (`NotificationPreferences` field
names / `notificationPreferences.{category}` in Firestore) —
`NOTIFICATION_CATEGORIES` in the same contracts file:
```
savedEventReminders, eventChanges, expiringSpecials, weekendRecommendations,
buzzReplies, buzzReactions, businessVerification, businessPostExpiration,
tripReminders, marketing
```
**Known asymmetry, tracked as a required follow-up in
`feature/notifications/INTEGRATION_REQUIREMENTS.md`**: `buzzReactions` does
not exist as its own field on the Android `NotificationPreferences` model
yet (only `buzzReplies`). The backend's `preferenceGate.isCategoryEnabled`
already handles this forward-compatibly — it falls back to `buzzReplies`
when `buzzReactions` is absent from a profile document, so no backend
change will be needed once the Android field is added.

**Deep link data keys** — every FCM data payload includes `type` and
`deepLink` (a `localbuzz://…` URI, not yet a real hosted `https://localbuzz.app`
App Link per `DeepLinks.kt`'s existing doc comment), plus type-specific
entity IDs (`eventId`, `specialId`, `businessId`, `channelId`+`messageId`,
`tripId`, `requestId`). See each Function's own file for its exact `data`
map.

## 3. Firebase Functions backend

Built under `functions/src/contracts/notifications/`,
`functions/src/services/notifications/`, `functions/src/functions/notifications/`,
tested under `functions/test/notifications/`. **Not exported from
`functions/src/index.ts`** (that file is out of this chunk's ownership —
see `INTEGRATION_REQUIREMENTS.md` for the exact 11 export lines needed) and
**not deployed in this environment** (Firebase Spark plan — same constraint
as every other Cloud Function in this repo; see `recordEngagement.ts`'s doc
comment / `SECURITY.md`).

### 3.1 Shared services (`services/notifications/`)

- **`pushDeliveryService.ts`** (`PushDeliveryService`/`FcmPushDeliveryService`)
  — loads `fcmTokens/{uid}/tokens`, batches within FCM's 500-token limit,
  sends via `admin.messaging().sendEachForMulticast`, deletes tokens FCM
  reports as permanently invalid (`registration-token-not-registered`,
  `invalid-registration-token`, `invalid-argument`), leaves transient
  failures alone (next send retries naturally, since every send here is
  itself idempotent via dedup), never logs a full token or payload.
- **`notificationWriter.ts`** (`writeNotification`) — the only writer of
  `notifications/{uid}/items/{notificationId}`. The document ID **is** the
  dedup key (`{uid}_{type}_{entityId}_{scheduledWindow}`); a second write
  with the same key uses Admin SDK `.create()`, which throws
  `ALREADY_EXISTS` — caught and treated as "already sent," not an error.
  This is deliberately not a separate dedup-record collection (unlike
  `recordEngagement.ts`'s `analyticsDedup`) — one fewer read per attempt.
- **`preferenceGate.ts`** (`isCategoryEnabled`, `isBlocked`) — the backend's
  own preference/block check, never trusting Android alone to decide
  whether to display something. Every category defaults to `true` except
  `marketing` (`false`) when a profile document is missing/incomplete.
- **`notificationDispatcher.ts`** (`dispatchNotification`) — the single
  orchestration point every Function calls through: preference check →
  dedup'd write → push send → structured log. Takes an injectable
  `PushDeliveryService` (defaults to the real FCM one) specifically so
  tests can substitute a fake — see §3.4.
- **`timezoneUtil.ts`** (`dateKeyInTimezone`) — `Intl`-based, no new
  dependency added to `package.json` (out of ownership).

### 3.2 The 11 Functions

| Function | Trigger | Notes |
|---|---|---|
| `sendSavedEventReminders` | `onSchedule`, every 15 min | 24h and 2h windows before `startAt`; `status == 'published'` only, so cancelled events never match. |
| `sendEventChangeNotifications` | `onDocumentUpdated events/{eventId}` | Diffs `startAt`/`endAt`/`venueName`/`status`/`ticketUrl`; drafts never notify (nobody could have saved one). |
| `sendExpiringSpecialNotifications` | `onSchedule`, every 15 min | Single 3h-before-`expiresAt` window. |
| `sendWeekendRecommendations` | `onSchedule`, Fridays 10:00 UTC | **Deliberately simplified** — see §3.3. |
| `sendTripReminders` | `onSchedule`, daily 08:00 UTC | Trip-starts-tomorrow + today's itinerary items, both timezone-aware via the trip's own `timezone`. |
| `sendBuzzReplyNotification` | `onDocumentCreated buzzChannels/{channelId}/messages/{messageId}` | Self-reply and blocked-sender both suppressed. |
| `sendBuzzReactionNotification` | `onDocumentUpdated` (same path) | **Known limitation** — see §3.3. |
| `sendBusinessVerificationNotification` | `onDocumentUpdated businessVerificationRequests/{requestId}` | Notifies owner + every manager on `approved`/`rejected`. |
| `sendBusinessPostExpirationNotification` | `onSchedule`, daily 09:00 UTC | Owner's events/specials ending within 24h. |
| `removeStaleFcmTokens` | `onSchedule`, daily 03:00 UTC | Deletes tokens with `lastSeenAt` older than 60 days; tokens with no `lastSeenAt` at all are left alone. |
| `expireOldEventsAndSpecials` | `onSchedule`, daily 04:00 UTC | Data-lifecycle prerequisite for the two "never fires after expiration" guarantees above — nothing else in this codebase transitions `status` to `expired`. |

### 3.3 Documented simplifications and known limitations

- **`sendWeekendRecommendations`** reimplements only a fraction of Home's
  full ranking engine (`HomeFeedRanker.kt`, out of this chunk's ownership):
  "coarse location" is exact `homeCity`/`homeState` string equality (not a
  geohash radius query), the weekend window is computed once in UTC (not
  per-user-timezone), only events are recommended (not specials), and
  sponsored content is always excluded regardless of Pro status. Also
  iterates every `users` document to find eligible profiles (N+1 reads) —
  fine at this project's seed-data scale, but would need a maintained
  audience list before a real user base.
- **`sendBuzzReactionNotification`** cannot verify "recipient is not the
  actor" or the specific reactor's block relationship — `BuzzMessage.reactionCounts`
  (out of ownership) stores only aggregate per-emoji counts, never a
  reactor uid. Only the recipient's own preference is enforced. A real fix
  needs a per-user reactions subcollection (see
  `INTEGRATION_REQUIREMENTS.md`).
- **Push delivery itself is not integration-tested.** Firebase provides no
  FCM/Messaging emulator, so a real `sendEachForMulticast` call would hit
  production FCM with no valid credentials in this dev environment. Every
  Firestore-backed test in `functions/test/notifications/` seeds zero FCM
  tokens for its test uids, so `dispatchNotification`'s push step always
  short-circuits at the empty-token check — verified structurally
  (`pushDeliveryService.ts`'s stale-token-removal logic, batching, and
  error-code handling), not by an actual send.
- **Required Firestore composite indexes** (not added — `firestore.indexes.json`
  is out of ownership; the emulator doesn't enforce them, but production
  Firestore will reject these queries without them):
  - `events`: `status` ASC + `startAt` ASC (used by `sendSavedEventReminders`, `expireOldEventsAndSpecials`)
  - `events`: `status` ASC + `endAt` ASC (used by `sendBusinessPostExpirationNotification`)
  - `events`: `status` ASC + `sponsored` ASC + `city` ASC + `startAt` ASC (used by `sendWeekendRecommendations`)
  - `specials`: `status` ASC + `expiresAt` ASC (used by `sendExpiringSpecialNotifications`, `sendBusinessPostExpirationNotification`, `expireOldEventsAndSpecials`)
  - `fcmTokens` collection group (`tokens`): `lastSeenAt` ASC (used by `removeStaleFcmTokens`)

### 3.4 Tests

`functions/test/notifications/` — 14 files, all passing against the real
Firestore emulator (`npm run test:rules`). Added `test/notifications` to
`jest.rules.config.js`'s `roots` array, following the exact precedent
`test/eventDiscovery` already set for the same reason (a chunk needing the
live-emulator config despite that file not being in its own file-ownership
list — see that file's own comment). Covers: preference enabled/disabled,
marketing-defaults-false, mandatory (unmapped) categories always sending,
duplicate-dedup-key suppression, cancelled-event suppression, meaningful
vs. cosmetic event-field-change detection, already-cancelled-not-re-flagged,
already-expired-special suppression, self-reply suppression, blocked-sender
suppression, soft-deleted-parent suppression, reaction-count-increase
detection (increase/unchanged/new-key/decrease), business-verification
notify-owner-and-managers, non-terminal-status no-op, reviewReason
surfaced in rejection body, trip-starts-tomorrow, itinerary-item-today,
archived-trip excluded, stale-token removal (old/fresh/no-`lastSeenAt`),
event/special expiration (with/without `endAt`, not-yet-started excluded),
business-post-expiration (event and special, out-of-window excluded), and
weekend-recommendation window math + eligibility gating (category off,
no coarse location).

**Verification (this session, this environment):**
```
cd functions
npm run lint                                -> 0 problems (project-wide,
                                                including this chunk's files)
npm run build                               -> success (pre-existing
                                                exactOptionalPropertyTypes
                                                errors remain only in
                                                functions/src/functions/admin/
                                                — untracked, out-of-ownership
                                                files from a different
                                                in-flight chunk, confirmed via
                                                `git status`)
npm run test:rules (real Firestore+Storage
   emulators, maxWorkers: 1)                -> 311/311 passed, 41/41 suites
                                                (includes every other
                                                in-flight chunk's rules
                                                tests in this shared working
                                                directory, all still green)
```
`npm test` (the no-emulator config) intentionally fails for every file
under `test/notifications/` — same as the pre-existing
`test/eventDiscovery/discoverExternalEvents.test.ts` — because
`jest.config.js` doesn't exclude either directory the way it excludes
`test/rules/`. That config was never meant to run Firestore-dependent
tests; `npm run test:rules` is the correct command, and passes cleanly.

## 4. Android app

See `feature/notifications/FEATURE_STATUS.md` for the full writeup (screens
built, ViewModel/UiState shapes, test results) and
`feature/notifications/INTEGRATION_REQUIREMENTS.md` for the complete list
of out-of-ownership changes — `notificationsGraph()` registration, the Home
bell icon's route swap, Account's Notifications-row route swap, the real
`FcmDeviceTokenProvider` implementation, `LocalBuzzMessagingService.onNewToken`/
`onMessageReceived` wiring, `SessionCoordinator` sign-out token cleanup,
notification-channel initialization call site, the `NotificationPreferences.buzzReactions`
field addition, and required `AndroidManifest.xml` `<meta-data>` tags —
that another session must apply before this feature is reachable from the
running app.

## 5. Preference enforcement (backend, authoritative)

Every notification-sending Function goes through
`notificationDispatcher.dispatchNotification`, which enforces preferences
server-side (never relying on Android alone to decide whether to display
something — `SECURITY.md`'s general house principle applied here):

1. Look up the notification type's mapped category (`TYPE_TO_CATEGORY`);
   `null` (mandatory/account types) always proceeds.
2. Read `users/{uid}/private/profile.notificationPreferences.{category}`,
   defaulting to the category's documented default if the field/profile is
   missing.
3. If disabled, stop — `{ status: "skipped_preference" }`, no Firestore
   write, no push.
4. Attempt the deterministic-ID `.create()` — `ALREADY_EXISTS` means
   already sent this run/window, stop — `{ status: "skipped_duplicate" }`.
5. Send via `PushDeliveryService`, recording `attempted`/`succeeded`/
   `staleTokensRemoved`.
6. Structured `logger.info` — type, attempted/succeeded/stale counts,
   never a uid-to-token mapping or full payload content.

Mandatory vs. optional categories: every category in
`NOTIFICATION_CATEGORIES` is optional/user-controlled except the two types
mapped to `null` (`data_export_ready`, `account_deletion_update`) — neither
is sent by this chunk's Functions, reserved for a future Account chunk.
There is no currently-implemented "account_security" notification type in
this chunk despite the Android channel list including an `account_security`
channel (per the original brief's channel list) — that channel exists on
the Android side as forward-provisioning for the two reserved types, not
because any Function here targets it yet.
