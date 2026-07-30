# LocalBuzz — Account, Settings, and Privacy (Chunk J)

Companion to `APP_SPEC.md` §4.6, `DATA_MODEL.md`, and `SECURITY.md`. Covers
the account home, settings screens, data export, and account deletion —
what's implemented, the design decisions behind it, and what's still
required to merge. See `feature/account/FEATURE_STATUS.md` for the
verification log and `feature/account/INTEGRATION_REQUIREMENTS.md` for the
exact post-merge steps.

**Important context for anyone extending this document**: this chunk found
the feature already almost entirely implemented under the same ownership
boundaries, undocumented and unwired. This document describes the
as-implemented feature; it is not a record of ground-up construction.

---

## 1. Screens and navigation

`feature/account/AccountNavigation.kt` exposes:

```kotlin
fun NavGraphBuilder.accountGraph(
    navController: NavHostController,
    onOpenSaved: () -> Unit,
    onOpenTrips: () -> Unit,
    onOpenBusinesses: () -> Unit,
    onOpenSubscription: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onSignedOut: () -> Unit,
)
```

This has one deliberate parameter beyond the chunk brief's literal
signature: `onSignedOut`. It must come from the *root* `NavHostController`
(see `MainScreen.kt`), not `navController` — `MainScreen`'s nested Main-graph
controller has no route back to `SplashRoute` (a Chunk 4 constraint, unchanged
since `AccountViewModel`'s sign-out and `AccountDeletionRoute`'s
"deletion requested" both need to leave the Main graph entirely). Dropping
this parameter to match the brief's literal signature would have broken
sign-out and deletion-initiated navigation; keeping it is the correct call
given `MainScreen`'s existing architecture.

Routes registered (`core/navigation/AppRoutes.kt`'s `AccountRoutes`):
`EditProfile`, `Location`, `Interests`, `SubscriptionStatus`, `BlockedUsers`,
`Privacy`, `Help`, `Feedback`, `About`, `DataExport`, `DeleteAccount` — 11 of
the 13 routes named in the chunk brief. The 12th (`account`, the home screen)
is `MainRoutes.Account`, already a root top-level destination. The 13th
(`account/notifications`) is **deliberately not registered here** — see §2.

Every sub-screen follows the existing `XxxRoute` Composable-plus-ViewModel
pattern used throughout this codebase (`SavedStateHandle`-free, Hilt-injected
ViewModel, `StateFlow<UiState>` + sealed `UiAction`).

## 2. Notification settings hand-off (a real, documented scope boundary)

The chunk brief asked for a `account/notifications` route with the 9
category toggles. Mid-build, a fully-built `feature/notifications/` screen
was discovered already implementing exactly this (a different chunk's
ownership — `feature/notifications/` is explicitly excluded from this
chunk's file list). Rather than build a duplicate screen against the same
9 `NotificationPreferences` fields (`domain/model/PrivateProfile.kt`:
`savedEventReminders, eventChanges, expiringSpecials,
weekendRecommendations, buzzReplies, businessVerification,
businessPostExpiration, tripReminders, marketing` — matches the chunk
brief's field list exactly), Account's home screen hands off to it via
`onOpenNotificationSettings`, and `AccountRoutes` carries no
`Notifications` entry. `marketing` defaults `false`; every other field
defaults `true`, matching the brief.

## 3. Account home

`AccountScreen.kt` / `AccountViewModel.kt`. Shows: profile photo, display
name (falls back to "LocalBuzz member" rather than a blank state), Pro/Free/
billing-issue plan badge (`RevenueCatEntitlementRepository.state`),
supporter badge, approximate area label, and the full row list (Edit
Profile, Saved Items, My Trips, My Businesses, Subscription, Settings, Help,
Sign Out) plus a debug-menu row gated behind `BuildConfig.IS_DEBUG_MENU_ENABLED`
(release-safe). **Does not read or display** `dateOfBirth`, `gender`, email,
or any other private-profile field — only fields already present on
`AccountSummary` (a public-profile-shaped projection), matching the chunk
brief's "do not show sensitive private-profile details on the main account
screen."

Sign-out routes through `SessionCoordinator.signOut()` (never
`AuthRepository.signOut()` directly) via a confirmation dialog
(`SignOutRequested` → `SignOutConfirmed`/`SignOutDismissed`), matching the
existing codebase-wide sign-out convention established in Chunk 4.

## 4. Edit profile

`feature/account/editprofile/`. Reuses the existing
`FirebaseProfileImageRepositoryImpl` unchanged. `EditProfileViewModel`
tracks `previousPhotoUrl` and only calls
`profileImageRepository.deleteProfileImage(uid, previousPhotoUrl)` **after**
the new upload succeeds — the old image is never deleted first, so a failed
upload never leaves the user without a profile photo. DOB/gender are read
and written through `UserRepository.updatePrivateProfile` (private-profile
scoped) and are never copied onto `PublicProfile`. Supporter badge is
read-only in the UI — never part of the update payload (server-written
only, per `SECURITY.md` §5).

## 5. Location settings

`feature/account/location/`. No background location — `useCurrentLocation()`
is only ever invoked from a direct user tap, a single one-shot
`LocationRepository.getCurrentDeviceLocation()` call. `LocationPermissionState`
denial paths (`DENIED` vs `DENIED_PERMANENTLY`) are distinguished so the UI
can offer "Open Settings" only when permanently denied. Never shows a raw
`GeoLocation`/coordinate — only the resolved `label` string. Clearing the
default location and clearing recent-location history are two independent
confirmation-gated actions (`showClearDefaultConfirmation`/
`showClearHistoryConfirmation`) — clearing history calls
`AccountRepository.updateRecentLocationLabels(uid, emptyList())` only, never
touching `homeLocationLabel`/interests/notification-preferences, so it can't
accidentally wipe unrelated profile data. The active Explore/Home temporary
discovery location (`HomeLocationStore`, Chunk 5) is a distinct store this
screen never reads or writes — matching the chunk brief's "should remain
separate unless explicitly reset."

## 6. Interests

`feature/account/interests/`. Multi-select over the 12 stable
`InterestCategory` IDs. A failed save restores the pre-edit selection from
the last successfully loaded profile (`InterestsViewModelTest`: "failed save
restores the previous selection"). Never reads `dateOfBirth`/`gender` for
any inference — selection is purely the user's own explicit toggles.

## 7. Subscription status

`feature/account/subscription/AccountSubscriptionScreen.kt`. Read-only
display over the already-built `RevenueCatEntitlementRepository.state` —
**never calls into `RevenueCatClient`/`Purchases` directly** (chunk brief:
"do not duplicate RevenueCat SDK logic"). `manageSubscriptionUrl` routes
Play Store purchases to the Play Store subscriptions deep link
(`https://play.google.com/store/account/subscriptions?sku=...&package=...`)
without needing a RevenueCat-provided URL at all; every other store falls
back to `EntitlementDetail.managementUrl` (opened via
`ExternalIntents.launchWebsite`, a plain browser Intent — no in-app
RevenueCat Customer Center widget exists in this codebase). "Restore
Purchases" calls `entitlementRepository.restore()` and surfaces one of three
outcomes (`Success`/`NoPurchasesFound`/`Failed`) as a plain message. Upgrade
taps hand off to the real paywall (`feature/subscription`, a different
chunk's ownership) via `onOpenSubscription` — this screen never renders
package/pricing UI itself. Never displays a Stripe customer ID, RevenueCat
secret data, purchase tokens, or a raw webhook payload — only the fields
already on `EntitlementDetail`.

## 8. Blocked users

`feature/account/blockedusers/`. `observeBlockedUsers` fan-out resolves each
`Block.blockedUid` to a `PublicProfile` concurrently
(`coroutineScope { blocks.map { async { ... } } }`). A blocked account whose
public profile no longer resolves (removed/deleted user) becomes
`BlockedUserUi(isUnresolvable = true, displayName = "Unavailable user")` —
still shown, still unblockable, never dropped or crashed on. Unblock always
routes through a confirmation dialog
(`UnblockRequested` → `UnblockConfirmed`/`UnblockDismissed`); nothing in this
screen or `BlockRepository` notifies the other user that they were unblocked
(no "the other user knows" disclosure exists anywhere in this codebase).

## 9. Help, feedback, privacy/terms, about

`feature/account/help/`, `feedback/`, `privacy/`, `about/`. Feedback
(`FeedbackViewModel`) enforces non-blank subject/details before `canSubmit`
goes true, trims both fields before submission, and never attaches
diagnostics unless `includeDiagnosticConsent` is explicitly true — even then
only `appVersion`/`BuildConfig.VERSION_CODE`, never a device identifier,
location, or account data (`PrivacyRepository.kt`'s own doc comment, read
literally as "never attaching identifiers at all, consent only broadens to
coarse version/build info" — stricter than a literal reading of the chunk
brief, which only bars attaching those things *without* consent). One
divergence worth flagging: `FeedbackCategory` has 5 values
(`BUG_REPORT, FEATURE_REQUEST, ACCOUNT_ISSUE, CONTENT_CONCERN, OTHER`) — the
chunk brief's "Report technical problem" maps onto `BUG_REPORT` rather than
getting its own dedicated enum value. Not fixed this pass (would touch
`firestore.rules`' `feedback` collection contract and every existing caller);
flagged as a product decision in `FEATURE_STATUS.md`.

## 10. Data export

Client: `feature/account/export/DataExportScreen.kt` /
`DataExportViewModel.kt`, `domain/repository/DataExportRepository.kt`,
`data/repository/DataExportRepositoryImpl.kt`. Backend:
`functions/src/functions/account/{requestDataExport, processDataExport,
createDataExportDownload, deleteDataExport, expireDataExports}.ts`,
`functions/src/services/account/dataExportService.ts`,
`functions/src/contracts/account/dataExportContracts.ts`.

Flow: `requestDataExport` (callable) enforces a 24-hour minimum interval
between requests and returns the existing in-flight request instead of
creating a duplicate → `processDataExport` (Firestore `onDocumentCreated`
trigger, idempotent via a claim transaction) builds the payload
(`buildDataExportPayload`) and writes one JSON file to
`exports/{uid}/{requestId}/data-export.json` → `createDataExportDownload`
(callable, owner-verified) mints a fresh 15-minute signed URL on each call
rather than persisting one → `expireDataExports` (scheduled, every 24h)
deletes the Storage object and flips `status` to `expired` after the 7-day
retention window. `deleteDataExport` (callable) lets the owner delete a
generated export early.

`buildDataExportPayload` fans out across every collection named in the
chunk brief's include-list (account metadata, private/public profile, saved
items, trips+items, owned/managed businesses, authored events/specials —
both business-owned and personally-owned, Buzz messages authored via a
`collectionGroup("messages")` query, blocks, reports submitted with
moderator-only fields stripped, and a minimized entitlement summary with no
raw RevenueCat/webhook payload) and explicitly excludes everything the brief
bars (other users' data, moderation notes, admin audit logs, FCM tokens,
payment tokens, verification evidence, secret config) — verified by reading
the handler, not just its doc comment. Every Firestore `in`-filter query is
chunked at 30 values to stay under Firestore's cap rather than assuming a
single user's business/event count is always small. No unbounded
single-memory-blob risk beyond what one user's own data naturally bounds to
(no cross-user pagination is needed, since every query is uid-scoped).

## 11. Account deletion

Client: `feature/account/delete/AccountDeletionScreen.kt` /
`AccountDeletionViewModel.kt`, `domain/usecase/account/
InitiateAccountDeletionUseCase.kt`. Backend:
`functions/src/functions/account/{requestAccountDeletion,
cancelAccountDeletion, processAccountDeletion}.ts`,
`functions/src/services/account/accountDeletionService.ts`,
`functions/src/contracts/account/accountDeletionContracts.ts`.

**Five-step client flow** (`DeletionStep`): `EXPLANATION` →
`SUBSCRIPTION` (blocks continuing until `acknowledgedSubscriptionWarning`
is explicitly set) → `BUSINESS_DISPOSITION` (skipped entirely when the user
owns no businesses; `InitiateAccountDeletionUseCase` re-validates every
owned business has a disposition server-side-equivalent logic, so the UI
gate isn't the only enforcement point) → `REAUTHENTICATION` (email/password
via `AuthRepository.reauthenticateWithEmail`, or Google via
`reauthenticateWithGoogle`; an unsupported method surfaces a plain error,
never a crash) → `FINAL_CONFIRMATION` (requires typing the literal string
`"DELETE"`, case-sensitive, checked via
`AccountDeletionUiState.canConfirmFinalDeletion` — not a single accidental
tap).

**Recent-authentication enforcement is server-side, not client-trusted**:
`requestAccountDeletionHandler` checks the verified callable's own
`request.auth.token.auth_time` claim against a 5-minute window
(`isRecentlyAuthenticated`) — never a client-supplied boolean. The client's
own `reauthCompleted` flag only gates the *UI* from letting the user proceed
past that step; the actual security boundary is the backend's
`auth_time` check, which a modified client cannot forge (it's part of the
Firebase-issued, cryptographically verified ID token).

**72-hour grace period**: `requestAccountDeletion` writes `status:
"scheduled"` with `scheduledProcessingAt` 72 hours out
(`ACCOUNT_DELETION_GRACE_PERIOD_HOURS`) — `cancelAccountDeletion` remains
available for the full window (`CANCELLABLE_STATUSES = ["requested",
"scheduled"]`). `processAccountDeletion` (scheduled, hourly) only claims
requests whose `scheduledProcessingAt` has passed, via a transaction
(`tx.update(ref, { status: "processing" })`) so two concurrent scheduler
invocations can't double-process the same request.

**Cleanup order** (`runAccountDeletionCleanup`,
`services/account/accountDeletionService.ts`): FCM tokens → private profile
→ public profile anonymized (`displayName: "Deleted User"`, photo/bio/area
nulled, `supporterBadge: false` — never deleted outright, since
`BuzzMessage` resolves author display data by reading
`publicProfiles/{authorUid}` at read time with no denormalized copy;
deleting the public profile document would break every past message's
author resolution instead of gracefully anonymizing it) → saved items →
notifications → private Storage files (profile photo) → authored Buzz
messages anonymized (image stripped, text preserved, author already
anonymized via the public-profile step) → block relationships (this user's
own outbound blocks only — an inbound block *by* another user is that
user's own data, left for their own future deletion/unblock) → trips +
itinerary items → owned-business dispositions applied (transfer/deactivate/
flag-for-support-review, per the user's own choices from step 3) →
entitlement mirror removed → sessions revoked
(`auth.revokeRefreshTokens`) → **Firebase Auth account deleted last**
(`auth.deleteUser`) → `users/{uid}` document removed. Every step after the
Auth-account deletion in the brief's 20-step ordering (audit record) happens
in `processAccountDeletion.ts` immediately after `runAccountDeletionCleanup`
returns, writing a minimized `AccountDeletionAuditRecord` (`uid`, `requestId`,
`completedAt`, transfer/deactivate counts only — no email, display name, or
other PII) to `adminAuditLogs`.

**Idempotent retry**: every step is safe to re-run — deleting an
already-deleted Firestore document or Auth user is a caught no-op
(`.catch(() => undefined)` on the two genuinely non-idempotent Admin SDK
calls), and `processAccountDeletion` explicitly re-claims `processing`-status
requests (a crash mid-run) on its next scheduled tick.

## 12. Sign-out

Every sign-out call site in this feature (`AccountViewModel`) goes through
`SessionCoordinator.signOut()`, not `AuthRepository.signOut()` directly —
matching the codebase-wide convention from Chunk 4. `SessionCoordinator`'s
own responsibilities (Firebase sign-out, clearing the onboarding draft) are
outside this chunk's ownership (`core/auth/`) and were not modified.

## 13. Known data-model inconsistency (flagged, not silently worked around)

`firestore.rules` (lines ~429–443) requires client-created
`dataExportRequests`/`accountDeletionRequests` documents to have
`status == 'pending'`. Neither status enum
(`DATA_EXPORT_STATUSES`/`ACCOUNT_DELETION_STATUSES` in
`functions/src/contracts/account/`) has a `"pending"` value — the actual
initial statuses are `"requested"` and `"scheduled"` respectively, written
exclusively by `requestDataExport`/`requestAccountDeletion` through the
Admin SDK (which bypasses `firestore.rules` entirely). This doesn't break
either callable, but it means the client-create rule path is effectively
dead code that nothing in the app or backend ever exercises — and if it
*were* exercised (a client writing directly to either collection instead of
going through the trusted callable), it would bypass every real safeguard
those callables provide: `requestDataExport`'s 24-hour rate limit,
`requestAccountDeletion`'s recent-auth check and business-coverage
validation. Recommended fix — tighten both `create` rules to `allow create:
if false`, matching the `entitlements` collection's own "server/Admin-SDK
only, no client path at all" pattern — is out of this chunk's ownership
(`firestore.rules`); see `feature/account/INTEGRATION_REQUIREMENTS.md`.
