# Admin Operations & Analytics/Config — Integration Requirements

_What a merge of this chunk needs from files this chunk does not own. See
`ADMIN_OPERATIONS.md` and `ANALYTICS_AND_CONFIG.md` for the design reasoning
behind each item below._

## 1. `adminGraph()` root registration

`feature/admin/navigation/AdminNavigation.kt` exposes:

```kotlin
fun NavGraphBuilder.adminGraph(
    navController: NavHostController,
    onOpenEvent: (String) -> Unit,
    onOpenSpecial: (String) -> Unit,
    onOpenBusiness: (String) -> Unit,
    onOpenBuzzMessage: (channelId: String, messageId: String) -> Unit,
)
```

It is **not** called anywhere yet. In `core/navigation/MainScreen.kt`'s
`NavHost` (not owned by this chunk), add it alongside the other feature
graphs:

```kotlin
adminGraph(
    navController = navController,
    onOpenEvent = { eventId -> navController.navigate(EventDetailRoute(eventId)) },
    onOpenSpecial = { specialId -> navController.navigate(SpecialDetailRoute(specialId)) },
    onOpenBusiness = { businessId -> navController.navigate(BusinessDetailRoute(businessId)) },
    onOpenBuzzMessage = { channelId, messageId -> /* no existing route accepts (channelId, messageId) yet — see §10 */ },
)
```

Entry point: `AdminRoutes.Dashboard`.

`AdminRoutes` is currently its own `object` in
`feature/admin/navigation/AdminRoutes.kt` rather than a case in
`core/navigation/AppRoutes.kt`'s route hierarchy — deliberate, since that
file isn't in this chunk's owned set (`AppRoute` subtypes must live in its
own file per that sealed interface's own constraint). Works identically
with `navController.navigate<T>()`/`composable<T>()` either way; folding
`AdminRoutes` into `AppRoutes.kt` for consistency with the rest of the app
is an optional later cleanup a future pass can make, not a blocker.

## 2. Account entry point

`feature/account/` is not owned by this chunk. Today, **no screen anywhere
in the Account section links to the admin section at all** — this is an
open integration item, not a bug. Add a conditional "Admin" row to
`AccountScreen.kt`'s sections list, visible only when
`AdminRepository.isCurrentUserAdmin()` / `isCurrentUserModerator()` returns
true (inject `AdminRepository` — or add a small dedicated
`AdminEntryPointViewModel` if `AccountViewModel` shouldn't take on an
unrelated dependency), navigating to `AdminRoutes.Dashboard` once §1's
registration lands.

**Do not** source this visibility check from
`AccountViewModel.kt`'s existing `isAdmin`/`isModerator` computation
(`UserRole.ADMIN in summaryResult.value.roles`) — that reads a Firestore
document role array, not a custom claim, and is exactly the anti-pattern
`SECURITY.md` §2 and `ADMIN_OPERATIONS.md` §1 warn against. It happens to be
unused dead code today; wiring an Admin entry point off it instead of
`AdminRepository`'s real claims-backed check would silently reintroduce a
client-side authorization bypass risk (a user could not actually escalate
privilege this way since every backend call re-checks claims regardless,
but a non-admin could see the Admin entry point rendered if their `users`
doc's `roles` array ever diverged from their actual claims).

## 3. Required Gradle dependencies

**None — already present.** `firebase-analytics`, `firebase-crashlytics`,
and `firebase-config` (Remote Config) are all already declared in
`gradle/libs.versions.toml` and applied in `app/build.gradle.kts`
(`implementation(libs.firebase.analytics)`,
`implementation(libs.firebase.crashlytics)`,
`implementation(libs.firebase.config)`, plus the Crashlytics Gradle plugin
applied at line 20) — verified directly, not assumed. This chunk adds no
new dependency.

## 4. Required Firestore rules changes

None of this chunk's core functionality needs a `firestore.rules` change —
every collection this chunk reads/writes (`adminAuditLogs`, `moderationQueue`,
`analyticsDaily`, `appConfig`, `reports`, `businessVerificationRequests`) is
already correctly gated (verified directly against the current rules file,
quoted in `ADMIN_OPERATIONS.md`/`ANALYTICS_AND_CONFIG.md`). One rule
**should be added** as a direct consequence of this pass's fix, not a
pre-existing gap:

**`users/{uid}` — no rule change is strictly required** for
`suspensionExpiresAt` (it's an Admin-SDK-only field, written by
`suspendAccountHandler`/`reactivateAccountHandler`/
`reactivateExpiredSuspensionsHandler`, all of which bypass rules). Confirm
`users/{uid}`'s existing update rule doesn't include `suspensionExpiresAt`
in any client-writable allowlist (it shouldn't, and a quick grep of
`firestore.rules`'s `users` match block before deploying is worth doing as
a sanity check, not because this pass found evidence of a gap).

## 5. Required Function exports

**None required to build/lint/test this chunk.** To actually deploy, once
the project is on the Blaze plan (Firebase Spark cannot host Cloud
Functions at all — the blocker for every Function in this repo, not
specific to this chunk), `functions/src/index.ts` (not owned) needs:

```ts
export { resolveReport } from "./functions/admin/resolveReport";
export { moderateContent } from "./functions/admin/moderateContent";
export { suspendAccount } from "./functions/admin/suspendAccount";
export { reactivateAccount } from "./functions/admin/reactivateAccount";
export { featureContent } from "./functions/admin/featureContent";
export { unfeatureContent } from "./functions/admin/unfeatureContent";
export { getAdminDashboard } from "./functions/admin/getAdminDashboard";
export { getOperationalMetrics } from "./functions/analytics/getOperationalMetrics";
export { recordAdminAuditLog } from "./functions/admin/recordAdminAuditLog";
export { updateAppConfig } from "./functions/admin/updateAppConfig";
export { reactivateExpiredSuspensions } from "./functions/admin/reactivateExpiredSuspensions";
```

Plus, from the business-management chunk (not this one, but required for
`AdminRepository.reviewBusinessVerification` to function at all):

```ts
export { reviewVerificationRequest } from "./functions/business/reviewVerificationRequest";
```

## 6. Required indexes

**One new composite index is required**, for
`reactivateExpiredSuspensions.ts`'s query (`accountStatus == 'suspended'`
AND `suspensionExpiresAt <= now`) — `firestore.indexes.json` is outside this
chunk's file ownership, so it is not added here:

```json
{
  "collectionGroup": "users",
  "queryScope": "COLLECTION",
  "fields": [
    { "fieldPath": "accountStatus", "order": "ASCENDING" },
    { "fieldPath": "suspensionExpiresAt", "order": "ASCENDING" }
  ]
}
```

Until this index exists, `reactivateExpiredSuspensionsHandler`'s query
throws `FAILED_PRECONDITION` (Firestore's own safe failure mode — it does
not silently return an empty or wrong result set) with a console link to
create the index automatically; deploying the scheduled function without
this index means every run fails until the index is added.

No other new index is needed — every other query this chunk added
(`writeAuditLog`'s `requestId ==` equality query, all of the dashboard/
metrics `.count()` aggregate queries) is either a single-field query
(Firestore's automatic indexing covers it) or an aggregate count query
(doesn't need a composite index the way a compound `where` + `orderBy`
does).

## 7. Maintenance mode / minimum-version startup integration

`core/config/MaintenanceGate.shouldBlock`/`VersionGate.evaluate` have no
call site anywhere in the app's actual startup path — `LocalBuzzApp.kt`
(the root NavHost, not owned by this chunk) needs to check both before
rendering its `NavHost`, roughly:

```kotlin
@Composable
fun LocalBuzzApp() {
    val appConfigRepository: AppConfigRepository = /* hiltViewModel or injected */
    val isAdmin: Boolean = /* AdminRepository.isCurrentUserAdmin(), cached/observed */
    val snapshot = appConfigRepository.currentValues()

    when {
        MaintenanceGate.shouldBlock(snapshot, isAdmin) -> MaintenanceScreen(message = MaintenanceGate.message(snapshot), onRetry = { /* re-fetch + re-check */ })
        VersionGate.evaluate(BuildConfig.VERSION_NAME, snapshot) == VersionStatus.REQUIRED_UPDATE -> RequiredUpdateScreen(onOpenPlayStore = { /* ... */ })
        else -> {
            val navController = rememberNavController()
            NavHost(navController = navController, startDestination = SplashRoute) { /* existing content, unchanged */ }
        }
    }
}
```

Two things worth deciding explicitly when this is wired in (this chunk
provides the pure logic and the screens; the decision itself belongs to
whoever owns the root composition root):

- Whether a `RECOMMENDED_UPDATE` result should show a dismissible banner
  (not blocking) rather than a full-screen takeover — `RequiredUpdateScreen`
  as built is for the `REQUIRED_UPDATE` case only.
- Whether "critical account actions" (the brief's "Retry, Help/support
  action, Critical account actions where appropriate" for maintenance mode)
  should stay reachable during maintenance — e.g. sign-out, or an
  in-progress account-deletion flow. Nothing in this chunk special-cases
  those; if needed, they'd need a small allowlist of routes exempt from the
  maintenance block.

**Before wiring this in, resolve `ANALYTICS_AND_CONFIG.md` §3's Firestore/
Remote-Config data-store mismatch first** — as things stand today, wiring
`MaintenanceGate` in without fixing that would make maintenance mode
readable from Remote Config (correctly), but any admin trying to toggle it
from this chunk's own Config screen would still have no effect, which is a
confusing half-fixed state worth avoiding.

## 8. Business-verification review dependencies (cross-chunk, not this
   chunk's files to fix)

Two gaps found by direct code review of
`functions/src/services/business/verificationReview.ts` (owned by the
business-management chunk):

1. **No self-approval check** — `reviewVerificationRequestHandler` never
   compares the caller's uid against the business's `ownerUid`/`managerUids`.
   Recommended fix for whoever owns that file: add
   `assertControlsBusiness`-style check that *rejects* (rather than
   requires) a match — i.e. throw if `reviewerUid === business.ownerUid ||
   reviewerUid in business.managerUids`, mirroring the existing
   `assertNotSelfSuspensionWithoutConfirmation` pattern this chunk uses for
   the analogous self-suspension case, except here there is no legitimate
   "confirm and proceed anyway" path — self-approval should be a hard
   rejection, not a confirmable one.
2. **No atomic audit log** — the transaction that updates the verification
   request and the business's `verificationStatus` never calls
   `writeAuditLogInTransaction` (this chunk's own function, already
   available to import). Recommended fix: import it from
   `services/admin/auditLog.ts` and call it inside the same transaction,
   with `actionType: "verification_reviewed"` (already reserved in the
   shared `AdminAuditActionTypeSchema` enum for exactly this).

This chunk's own `AdminRepository.reviewBusinessVerification` calls
`recordAdminAuditLog` as a second, non-atomic step to partially cover gap 2
today — closing gap 2 directly in `verificationReview.ts` would let that
second call be removed as redundant once done.

## 9. Remote Config console setup

No new Gradle dependency (§3), but the **25 keys** `ANALYTICS_AND_CONFIG.md`
§3.1 lists need to actually exist in the Firebase Console's Remote Config
UI (or be set via the REST API) with sensible production defaults —
`AppConfigContract.SPECS`'s Kotlin-side defaults are applied locally via
`setDefaultsAsync` but a real deployment should still explicitly configure
these server-side rather than relying on client-shipped defaults
indefinitely, particularly `minimumSupportedVersion`/`recommendedVersion`
(which otherwise silently track whatever version each installed client
happens to be, defeating the point of a remotely-controlled version gate).

## 10. Resource conflicts / follow-ups

- **`feature/admin/navigation/AdminRoutes.kt`'s route objects live outside
  `core/navigation/AppRoutes.kt`'s sealed hierarchy** — see §1's note; not a
  build-breaking conflict (Navigation Compose's typed routes don't require
  a shared sealed type), just a consistency deviation from this repo's
  otherwise-centralized route file.
- **`onOpenBuzzMessage: (channelId: String, messageId: String) -> Unit`
  has no existing call target** — no route in `core/navigation/AppRoutes.kt`
  or `feature/buzz/` currently accepts a direct `(channelId, messageId)` deep
  link into a specific message (Buzz's own routes are channel-scoped, not
  message-scoped). Whoever wires §1's registration will need either a new
  Buzz-owned route accepting a message ID (scroll-to-message on open) or an
  explicit decision to leave this callback a no-op for now.
- **Two Firestore-backed `AppConfig` concepts with confusingly similar
  names**: `domain.repository.AppConfigRepository`/`domain.model.AppConfig`
  (pre-existing, generic `appConfig/{documentId}` bag reader, e.g. category
  taxonomy) vs. `core.config.AppConfigRepository`/`AppConfigSnapshot` (this
  chunk, Remote-Config-backed). They are compatible in principle (see
  `ANALYTICS_AND_CONFIG.md` §3's recommended fix — merging Firestore
  `appConfig/default` into the second one's read path uses the same
  document the first one already knows how to read), but nothing currently
  enforces that the `values` map's keys don't collide between "structured
  config the first repository might read" and "the 25 keys this chunk's
  `updateAppConfig` writes." Worth a naming/namespacing pass
  (`updateAppConfig` could write under a `values.adminConfig.*` sub-map, for
  instance) if both systems end up actively used against the same document
  long-term.

## 11. Exact post-merge tests

Once §6's index is added and §7's startup wiring lands:

- **`functions/test/rules/` (new file, e.g. `reactivateExpiredSuspensions.rules.test.ts`,
  not owned by this chunk's test paths)**: seed a suspended user with a
  past `suspensionExpiresAt`, run the handler against the emulator, assert
  `accountStatus` flips to `active` and an audit entry is written with
  `actorUid: "system:scheduled-reactivation"`; seed one with a future
  `suspensionExpiresAt` and assert it is *not* touched.
- **`functions/test/rules/business/verificationReview.test.ts`** (existing
  file, not owned by this chunk): once §8's self-approval check lands, add
  a case seeding `reviewerUid === business.ownerUid` and asserting
  rejection; once §8's audit-log fix lands, add a case asserting an
  `adminAuditLogs` entry is written by the same transaction.
- **Compose instrumented tests** (new, not added this pass — blocked by the
  repo-wide AAPT issue documented in `feature/admin/FEATURE_STATUS.md`):
  admin-access-denied rendering, dashboard counters rendering, verification
  queue/detail approve-reject flow, report review resolve flow, moderation
  hide/remove/restore flow, user suspension (including the self-suspension
  `AlertDialog`), audit log list rendering, metrics rendering, configuration
  screen's maintenance toggle, `MaintenanceScreen`, `RequiredUpdateScreen`.
- Once §5's Function exports land and the project is on Blaze: a
  Functions-emulator integration test invoking each of this chunk's 11
  callables end-to-end with a real App Check/Auth token, matching
  `healthCheck`'s existing emulator-exercise pattern from Chunk 2.
- **`scripts/admin/assign-admin.test.ts`** (new, not added this pass): argument
  parsing (missing `--uid`/`--role`/`--confirm` each abort), claim
  preservation (existing unrelated claims survive an assign/revoke round
  trip), `demo-*` project rejection, and the audit-record write, following
  `ADMIN_OPERATIONS.md` §8's recommended refactor (extract testable pure
  logic out of the script's `main()`).
