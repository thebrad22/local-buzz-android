# Notifications & FCM — Integration Requirements

Everything in this file is a change **outside** this chunk's file ownership
(`feature/notifications/`, `core/notifications/`, `domain/usecase/notifications/`,
`data/repository/FcmTokenRepository*`, `data/repository/NotificationRepository*`,
`data/datasource/notifications/`, `functions/src/{functions,services,contracts}/notifications/`,
`functions/test/notifications/`, `app/src/main/res/values/strings_notifications.xml`,
`NOTIFICATIONS.md`) — none of it has been applied by this chunk. This app is
Android-only today (no iOS target exists in this repo), so every item below
is Android/Firebase, not APNs. See `NOTIFICATIONS.md` for the full design
writeup and `feature/notifications/FEATURE_STATUS.md` for this chunk's own
status and known limitations.

Every exact file/line reference below was read directly this session, not
assumed from the design doc.

## 1. Navigation registration

**Nothing calls `notificationsGraph()` anywhere in this codebase yet** —
confirmed by grepping the whole `app/src/main` tree. Two changes needed,
both in files outside this chunk's ownership:

### 1a. Register the graph on the root NavHost

`app/src/main/java/com/localbuzz/app/core/navigation/MainScreen.kt`
(forbidden — "root NavHost or root navigation graph"), inside the existing
`NavHost { ... }` block (currently ends at `reportScreen(navController)`,
line 81):

```kotlin
import com.localbuzz.app.core.navigation.BuzzRoutes
import com.localbuzz.app.feature.notifications.notificationsGraph
import com.localbuzz.app.feature.trips.TripDetailRoute

// inside NavHost { ... }, alongside the other feature registrations:
notificationsGraph(
    navController = navController,
    onOpenEvent = { id -> navController.navigate(EventDetailRoute(id)) { launchSingleTop = true } },
    onOpenSpecial = { id -> navController.navigate(SpecialDetailRoute(id)) { launchSingleTop = true } },
    onOpenBusiness = { id -> navController.navigate(BusinessDetailRoute(id)) { launchSingleTop = true } },
    onOpenBuzzThread = { channelId, messageId ->
        navController.navigate(BuzzRoutes.Thread(channelId, messageId)) { launchSingleTop = true }
    },
    onOpenTrip = { id -> navController.navigate(TripDetailRoute(id)) { launchSingleTop = true } },
)
```

`EventDetailRoute`/`SpecialDetailRoute`/`BusinessDetailRoute` are already
imported in `MainScreen.kt` transitively via `eventDetailScreen`/etc.;
`BuzzRoutes`/`TripDetailRoute` need their own imports (`core/navigation/AppRoutes.kt`
and `feature/trips/TripsRoutes.kt` respectively — both already registered on
this same `NavHost` via `buzzScreen(navController)`/`tripsScreens(navController)`,
so no new screen registration is needed, only the navigate-target reference).

### 1b. Swap the Home bell icon's placeholder route

`app/src/main/java/com/localbuzz/app/feature/home/HomeNavigation.kt`
(forbidden — `feature/home/`), lines 41-47, currently:

```kotlin
composable<HomeRoutes.Notifications> {
    PlaceholderScreen(
        title = "Notifications",
        message = "Your notification feed is coming in a future update.",
        onNavigateBack = navController::popBackStack,
    )
}
```

Two options, in order of preference:
1. Delete this `composable<HomeRoutes.Notifications>` block and its
   `HomeRoutes.Notifications` route entirely (also remove the now-dead
   `HomeRoutes.Notifications` data object from `AppRoutes.kt`), and change
   line 35's `onOpenNotifications = { navController.navigate(HomeRoutes.Notifications) }`
   to `onOpenNotifications = { navController.navigate(NotificationsRoute) }`
   (from `com.localbuzz.app.feature.notifications.NotificationsRoute`, once
   §1a's `notificationsGraph()` registration is in place on the same
   `NavHost`).
2. If removing `HomeRoutes.Notifications` is judged too invasive for
   whichever session applies this, leave the route declared but redirect
   its single call site the same way — either way, the real
   `NotificationCenterScreen` must be what opens, not `PlaceholderScreen`.

## 2. Account "Notifications" row hookup

**Already correct, no action needed.** `feature/account/AccountNavigation.kt`
(Chunk J, also not yet registered on `MainScreen.kt` — a different chunk's
own integration gap) already threads `onOpenNotificationSettings` through to
`AccountRow("Notifications", ...)`, with a doc comment (lines 32-39)
explicitly noting it hands off to "the already-built
`feature/notifications/NotificationsSettingsRoute` screen" and deliberately
registers no competing `account/notifications` route of its own. Once §1a
and Chunk J's own integration are both applied, whatever wires
`accountGraph()`'s `onOpenNotificationSettings` parameter just needs
`{ navController.navigate(NotificationsSettingsRoute) }` — no
Notifications-owned file needs to change for this.

## 3. FCM device token retrieval and registration call sites

Three separate, currently-inert seams in `core/firebase/` (forbidden —
`core/notifications/` is owned, `core/firebase/` is not) need real
implementations. `implementation(libs.firebase.messaging)` is **already** a
declared dependency (`app/build.gradle.kts` line 205) — no Gradle change
needed.

### 3a. `FcmDeviceTokenProvider` — currently always returns `null`

`core/firebase/FcmDeviceTokenProvider.kt`'s `PlaceholderFcmDeviceTokenProvider`:

```kotlin
class FirebaseMessagingDeviceTokenProvider @Inject constructor() : FcmDeviceTokenProvider {
    override suspend fun getCurrentToken(): String? =
        runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull()
}
```
...and rebind it in place of `PlaceholderFcmDeviceTokenProvider` wherever
that binding lives (likely `di/RepositoryModule.kt` or a `core/firebase/`
Hilt module — both out of this chunk's ownership).

### 3b. `LocalBuzzMessagingService.onNewToken` — currently a no-op comment

`core/firebase/LocalBuzzMessagingService.kt`, lines 21-24. Needs to call
`domain/usecase/notifications/RegisterFcmTokenUseCase` (already fully
built and unit-tested by this chunk) for the *currently signed-in* uid —
this service has no natural coroutine scope of its own, so it needs
`@Inject lateinit var registerFcmTokenUseCase: RegisterFcmTokenUseCase` +
`@Inject lateinit var authRepository: AuthRepository` (or an equivalent
current-uid source) plus a `CoroutineScope`/`goAsync()` pattern, since
`onNewToken` is not itself a suspend function.

### 3c. Initial registration call site (first sign-in / app start while signed in)

`RegisterFcmTokenUseCase` also needs to run once at a point that isn't a
token *rotation* — typically right after sign-in succeeds and on every
app start while already signed in (mirroring how `provisionUserProfile`
is called right after registration/Google sign-in per
`PROJECT_STATE.md` Chunk 4). No single obvious existing call site — this
chunk deliberately didn't guess at one to avoid making assumptions about
`core/auth/`'s app-start flow (out of ownership).

### 3d. `TouchFcmTokenLastSeenUseCase` foreground call site

Was previously described as needing external throttling; **as of this
session it throttles itself** (`FEATURE_STATUS.md`'s "FCM registration
status" section — 4-hour internal window, fails open on a read error), so
whatever calls it can now do so on every app foreground/resume without
needing its own rate limiting. A `ProcessLifecycleOwner` observer or
`MainActivity.onResume` are the two natural candidates — again, no call
site exists yet, and choosing between them is an app-start/lifecycle
architecture decision outside this chunk's ownership.

## 4. Pending notification deep link save/consume call sites

New this session: `data/datasource/notifications/PendingNotificationDeepLinkStore.kt`
(`save`/`consume`, DataStore-backed, see `FEATURE_STATUS.md`). Two call
sites needed, both outside this chunk's ownership:

- **Save**: when a notification is tapped while the user is signed out or
  mid-onboarding — `MainActivity`'s launch `Intent`/`onNewIntent` (for a
  cold-start tap) and/or `core.firebase.NotificationRouter.route()` (for a
  foreground/background tap, once §5 below wires it to actually build and
  show a notification with a `PendingIntent` carrying the FCM `data` map).
  Call `pendingNotificationDeepLinkStore.save(type, data)` using the exact
  same `type`/`data` keys every backend Function already sends (see
  `NOTIFICATIONS.md` §2's cross-platform type contract) — never reshape
  them, since `resolveNotificationDestination` is the single allowlist both
  an immediate tap and a deferred one must go through.
- **Consume**: from whatever decides auth/onboarding are both complete —
  `AuthAppStartStateRepository`/Splash's routing logic (`core/auth/`,
  `PROJECT_STATE.md` Chunk 4), the same place that already routes to
  `MAIN` vs. `ONBOARDING` vs. `AUTHENTICATION`. Call
  `pendingNotificationDeepLinkStore.consume()`, and if non-null, run its
  `type`/`data` through `resolveNotificationDestination` and navigate — do
  **not** navigate directly from the stored value without re-resolving it.

## 5. `NotificationRouter` — currently only logs receipt

`core/firebase/NotificationRouter.kt`'s `DefaultNotificationRouter.route()`
(line 17-19) only does `Log.d(...)`. To actually display a notification and
support tapping it, it needs to:
1. Call `core.notifications.resolveNotificationDestination(type, data)` (or
   defer resolution to tap-time via §4's pending-link mechanism) to decide
   the channel (`core.notifications.NotificationChannels`' type→channel
   mapping, already built) and content.
2. Build an `androidx.core.app.NotificationCompat.Builder` targeting the
   resolved `NotificationChannelIds` value, with a `PendingIntent` that
   either deep-links directly (if signed in) or calls §4's `save()` first
   (if not).
3. Call `NotificationManagerCompat.notify(...)` — gated on
   `NotificationPermissionChecker.isGranted()` first (already built), since
   posting without the runtime permission on API 33+ throws
   `SecurityException`.

This is squarely `core/firebase/` work (out of ownership), but depends
directly on three things this chunk *did* build and already unit-test:
`NotificationChannels`, `NotificationDeepLinkResolver`, and
`NotificationPermissionChecker`.

## 6. `NotificationPreferences.buzzReactions` field

`domain/model/PrivateProfile.kt`'s `NotificationPreferences` (out of
ownership — `domain/model/`, not `domain/usecase/notifications/`) has 9
boolean fields, missing `buzzReactions` (only `buzzReplies` exists).
`functions/src/contracts/notifications/notificationContracts.ts`'s
`isCategoryEnabled` already handles this forward-compatibly — it falls back
to `buzzReplies` when `buzzReactions` is absent from a profile document (see
`preferenceGate.ts` lines 21-28) — so **no backend change is needed** once
the Android field is added; just add `val buzzReactions: Boolean = true` (or
equivalent) to the model, its Firestore mapper, and the settings screen's
toggle list (`feature/notifications/NotificationSettingsScreen.kt`, in
ownership, would need a one-line addition to its category list once the
domain field exists).

## 7. Required `AndroidManifest.xml` changes

`AndroidManifest.xml` (forbidden) already has `POST_NOTIFICATIONS` (line 21)
and the `LocalBuzzMessagingService` `<service>` declaration (lines 51-57) —
**both already done, no action needed for those two**. Still missing: FCM's
default-notification-channel `<meta-data>` tags, relevant only for messages
that arrive with a `notification` payload block (FCM auto-displays those
without going through `NotificationRouter` at all) rather than this
backend's data-only messages (every `pushDeliveryService.ts` call sends
`notification: {...}` *and* `data: {...}` together — see
`pushDeliveryService.ts` lines 71-80 — so FCM **will** auto-display using
whatever this meta-data specifies, or a default system channel, if it's
missing):

```xml
<meta-data
    android:name="com.google.firebase.messaging.default_notification_channel_id"
    android:value="@string/notif_channel_default_id" />
```
Recommend backing that string with `NotificationChannelIds.ACCOUNT_SECURITY`'s
raw value (`"account_security"`) or a new dedicated "general" channel — a
judgment call for whoever applies §5's `NotificationRouter` change, since it
depends on whether every push ends up routed through the manual
`NotificationCompat.Builder` path (in which case FCM's own auto-display
never triggers) or not.

## 8. Required `functions/src/index.ts` exports

None of this chunk's 11 Functions are exported — confirmed by reading
`functions/src/index.ts` directly (exports only `healthCheck`,
`provisionUserProfile`, `recordEngagement`). Required 11-line addition:

```typescript
export { sendSavedEventReminders } from "./functions/notifications/sendSavedEventReminders";
export { sendEventChangeNotifications } from "./functions/notifications/sendEventChangeNotifications";
export { sendExpiringSpecialNotifications } from "./functions/notifications/sendExpiringSpecialNotifications";
export { sendWeekendRecommendations } from "./functions/notifications/sendWeekendRecommendations";
export { sendTripReminders } from "./functions/notifications/sendTripReminders";
export { sendBuzzReplyNotification } from "./functions/notifications/sendBuzzReplyNotification";
export { sendBuzzReactionNotification } from "./functions/notifications/sendBuzzReactionNotification";
export { sendBusinessVerificationNotification } from "./functions/notifications/sendBusinessVerificationNotification";
export { sendBusinessPostExpirationNotification } from "./functions/notifications/sendBusinessPostExpirationNotification";
export { removeStaleFcmTokens } from "./functions/notifications/removeStaleFcmTokens";
export { expireOldEventsAndSpecials } from "./functions/notifications/expireOldEventsAndSpecials";
```

Until this ships **and** the project is on the Blaze plan (Spark can't
deploy any Cloud Function — `SECURITY.md`, same constraint as every other
Function in this repo), none of this chunk's server-side behavior runs in
production: no reminders, no event-change notices, no stale-token cleanup,
nothing. Everything is written and tested against the emulator only.

## 9. Required Firestore rule changes

**None.** `firestore.rules` (forbidden, out of ownership) already has full,
correct coverage for both collections this chunk writes/reads — verified by
reading the live rules directly this session:

```
match /notifications/{uid}/items/{notificationId} {
  allow read: if isOwner(uid);
  allow update: if isOwner(uid) && affectedKeysOnly(['readAt']);
  allow create, delete: if false;
}

match /fcmTokens/{uid}/tokens/{tokenId} {
  allow read, create, update, delete: if isOwner(uid);
}
```
Both match this chunk's needs exactly (server-only notification creation,
owner-only `readAt` updates, full owner CRUD on tokens, neither ever
publicly readable). This corrects an ambiguity in `NOTIFICATIONS.md`, which
didn't explicitly confirm this — it does, no rules work is outstanding.

## 10. Required Firestore indexes

`firestore.indexes.json` (forbidden) currently has **18** composite
indexes. This session read the file directly rather than trust
`NOTIFICATIONS.md` §3.3's list, which turns out to be partially stale:

**Already present, contrary to `NOTIFICATIONS.md`'s claim they were
missing** (both pre-date this chunk, likely added for other queries that
happen to also satisfy these):
- `events`: `status` ASC + `startAt` ASC — serves `sendSavedEventReminders`/`expireOldEventsAndSpecials`.
- `specials`: `status` ASC + `expiresAt` ASC — serves `sendExpiringSpecialNotifications`/`sendBusinessPostExpirationNotification`/`expireOldEventsAndSpecials`.

**Genuinely still missing** (verified against each Function's actual
query, not just the design doc's claim):

1. `tokens` collection group (not `fcmTokens` — the subcollection's own
   name is the collection-group id), `lastSeenAt` ASC — required by
   `removeStaleFcmTokens.ts` line 33:
   `firestore.collectionGroup("tokens").where("lastSeenAt", "<", cutoff)`.
   ```json
   {
     "collectionGroup": "tokens",
     "queryScope": "COLLECTION_GROUP",
     "fields": [{ "fieldPath": "lastSeenAt", "order": "ASCENDING" }]
   }
   ```
2. `events`: `status` ASC + `endAt` ASC — required by
   `sendBusinessPostExpirationNotification.ts`'s events-ending-soon query
   (no existing `events` index includes `endAt`).
3. `events`: `status` ASC + `sponsored` ASC + `city` ASC + `startAt` ASC —
   required by `sendWeekendRecommendations.ts`'s per-city eligible-events
   query. The existing `sponsored` ASC + `status` ASC + `startAt` ASC index
   (no `city` field) does **not** serve this — Firestore needs every
   equality-filtered field present in the index regardless of field order
   within the equality set.

The emulator doesn't enforce composite indexes, so every test in
`functions/test/notifications/` passes today regardless; production
Firestore will reject these three specific queries with
`FAILED_PRECONDITION` until the indexes above are added.

## 11. Required FCM console setup

None beyond what's already done — `google-services.json` is already in
place (`PROJECT_STATE.md`, post-Chunk-4 note) and includes Cloud Messaging
by default for any registered Firebase Android app; no separate "enable
FCM" step exists in the Firebase console. The real blocker to any of this
working end-to-end is unrelated to FCM console setup: the project is on the
Spark plan, which cannot deploy Cloud Functions at all (§8 above).

## 12. Required Remote Config values

None. Every tunable this chunk introduced (reminder windows — 24h/2h;
expiring-special window — 3h; stale-token threshold — 60 days; schedule
times) is a compile-time constant in its owning Function file, matching
this codebase's established preference (seen in `feature/buzz/`'s own
integration doc) for not introducing a second place values that must stay
in sync with code could drift.

## 13. Exact post-merge tests

**This session could not run these** (no Node.js/JDK/Android SDK in this
environment — see `FEATURE_STATUS.md`'s "Test results"). Run in an
environment with the toolchain installed, in this order, after applying
§§1, 3, 5, 6, 7, 8, 10 above:

```bash
cd functions
npm run lint                                 # expect: 0 problems
npm run build                                # expect: success
npm test                                     # expect: unaffected — no plain-unit-test
                                              #   Functions logic in this chunk
                                              #   (everything is Firestore-backed)
npm run test:rules                           # expect: all passing (was 311/311, 41/41
                                              #   suites per NOTIFICATIONS.md's last
                                              #   real run — re-verify, don't assume)

cd ..
./gradlew testDebugUnitTest lint assembleDebug
                                              # expect: BUILD SUCCESSFUL. Pay particular
                                              #   attention to this chunk's new/changed
                                              #   files this session (none of which have
                                              #   been compiled yet):
                                              #   FcmTokenRepository.kt, FcmTokenRepositoryImpl.kt,
                                              #   TouchFcmTokenLastSeenUseCase.kt,
                                              #   NotificationUseCaseTestFixtures.kt,
                                              #   TouchFcmTokenLastSeenUseCaseTest.kt,
                                              #   NotificationPermissionCheckerTest.kt,
                                              #   PendingNotificationDeepLinkStore.kt,
                                              #   NotificationsDataModule.kt
```

Then, once §5's `NotificationRouter` change lands: manually verify an
actual push notification displays and tapping it opens the right screen
(unit tests can verify the resolver logic but not the real system tray/
`PendingIntent` behavior end-to-end).
