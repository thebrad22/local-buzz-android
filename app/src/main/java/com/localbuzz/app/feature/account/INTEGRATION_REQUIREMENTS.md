# Chunk J — Account, Settings, and Privacy — Integration Requirements

Exact, minimal steps required to merge this chunk. Every file named below is
**out of this chunk's ownership** — none of these edits were made by this
chunk; they're specified here for whoever owns each file.

## 1. `MainScreen.kt` root registration (CRITICAL — repo does not build without this)

`core/navigation/MainScreen.kt` currently imports and calls a function that
does not exist:

```kotlin
import com.localbuzz.app.feature.account.accountScreen
...
accountScreen(
    navController = navController,
    onNavigateToMyTrips = { navController.navigateToTopLevel(TopLevelDestination.TRIPS) },
    onSignedOut = onSignedOut,
)
```

Replace with:

```kotlin
import com.localbuzz.app.feature.account.accountGraph
...
accountGraph(
    navController = navController,
    onOpenSaved = { navController.navigate(com.localbuzz.app.core.navigation.MainRoutes.SavedItems) }, // match whatever the existing saved-items route/entry point is actually called in this file
    onOpenTrips = { navController.navigateToTopLevel(TopLevelDestination.TRIPS) },
    onOpenBusinesses = { /* existing business-management entry point used elsewhere in this file */ },
    onOpenSubscription = { /* existing subscriptionScreen() route registered a few lines below in this same NavHost */ },
    onOpenNotificationSettings = { navController.navigate(/* feature/notifications' NotificationsSettingsRoute — see that feature's own route object */) },
    onSignedOut = onSignedOut,
)
```

The exact route names for saved items / businesses / subscription /
notifications should be copied from how this same `MainScreen.kt` already
references `savedItemsScreen(navController)`, `businessScreens(navController)`,
and `subscriptionScreen(navController)` a few lines below in the same
`NavHost` block — those routes already exist and are already registered;
`accountGraph`'s callbacks just need to navigate to them the same way any
other screen in this file already does. `feature/notifications/` is a
different chunk's ownership; its exact route object name should be copied
from its own `NotificationsRoutes.kt`.

## 2. `functions/src/index.ts` exports (CRITICAL — none of these 8 Functions currently deploy)

Add:

```typescript
export { requestAccountDeletion } from "./functions/account/requestAccountDeletion";
export { cancelAccountDeletion } from "./functions/account/cancelAccountDeletion";
export { processAccountDeletion } from "./functions/account/processAccountDeletion";
export { requestDataExport } from "./functions/account/requestDataExport";
export { processDataExport } from "./functions/account/processDataExport";
export { createDataExportDownload } from "./functions/account/createDataExportDownload";
export { deleteDataExport } from "./functions/account/deleteDataExport";
export { expireDataExports } from "./functions/account/expireDataExports";
```

Note `processAccountDeletion` and `expireDataExports` are `onSchedule`
functions (Cloud Scheduler + Blaze plan required); `processDataExport` is
an `onDocumentCreated` Firestore trigger (Blaze plan required, no Cloud
Scheduler needed). The other 5 are `onCall` callables. None will actually
run until this project upgrades off the Spark plan — same constraint
documented for every other Function in this repo since Chunk 2.

## 3. `firestore.rules` — recommended tightening (not a build blocker, a real security gap)

Current (lines ~429–443):

```
match /dataExportRequests/{requestId} {
  allow create: if isSignedIn() &&
    request.resource.data.uid == request.auth.uid &&
    request.resource.data.status == 'pending';
  ...
}
match /accountDeletionRequests/{requestId} {
  allow create: if isSignedIn() &&
    request.resource.data.uid == request.auth.uid &&
    request.resource.data.status == 'pending';
  ...
}
```

Neither collection's real status enum
(`functions/src/contracts/account/{dataExportContracts,accountDeletionContracts}.ts`)
has a `"pending"` value, and both are exclusively created by their trusted
callable via the Admin SDK (which bypasses rules) — so this `create` branch
is dead code today, but it's also a live security gap: if a client ever did
write directly to either collection, it would completely bypass
`requestDataExport`'s 24-hour rate limit and `requestAccountDeletion`'s
recent-authentication + business-coverage checks. Recommended:

```
match /dataExportRequests/{requestId} {
  allow create: if false;
  allow read: if isSignedIn() && (resource.data.uid == request.auth.uid || isAdmin());
  allow update, delete: if false;
}
match /accountDeletionRequests/{requestId} {
  allow create: if false;
  allow read: if isSignedIn() && (resource.data.uid == request.auth.uid || isAdmin());
  allow update, delete: if false;
}
```

matching the `entitlements` collection's existing "Admin SDK only, no
client path" pattern. Requires updating
`functions/test/rules/backendCollections.rules.test.ts`'s existing
"client can create with status pending" assertions to the opposite
(`assertFails`) — that test file is also out of this chunk's ownership.

## 4. `firestore.indexes.json` — one collection-group index needed

`functions/src/services/account/dataExportService.ts`'s
`buildDataExportPayload` runs:

```typescript
firestore.collectionGroup("messages").where("authorUid", "==", uid).get()
```

This needs a collection-group index on `messages.authorUid`. Not added here
— `firestore.indexes.json` is out of this chunk's ownership.

## 5. RevenueCat / billing

No integration action needed — `AccountSubscriptionViewModel` and
`AccountViewModel` (plan badge) already consume the existing
`RevenueCatEntitlementRepository`/`core.billing.revenuecat.RevenueCatEntitlementState`
directly; nothing to wire.

## 6. Legal-document URLs

`PrivacyScreen.kt`/`HelpScreen.kt`/`AboutScreen.kt` were read but their
exact Privacy Policy / Terms of Service / Community Guidelines link targets
were not independently re-verified against a canonical URL list in this
pass (no such list exists elsewhere in this repo to check against). Confirm
these point at real, final URLs before shipping — currently placeholder-
reasonable per the existing screen implementation.

## 7. Exact post-merge test commands

None of the following were run in this session (no Node.js/npm, no
JDK/Gradle available — see `FEATURE_STATUS.md`'s environment-limitation
note). Run all of these before considering this chunk done:

```bash
cd functions
npm run lint
npm run build
npm test
npm run test:rules   # real Firestore + Storage emulators, includes functions/test/account/*
```

```bash
./gradlew test lint assembleDebug
```

Specifically confirm:

- `./gradlew :app:compileDebugKotlin` succeeds after the `MainScreen.kt`
  fix in §1 (this is the actual compile gate for this chunk's work — it
  could not be verified in this session at all).
- The 5 new test files under `app/src/test/java/com/localbuzz/app/feature/account/`
  (`blockedusers/BlockedUsersViewModelTest.kt`,
  `feedback/FeedbackViewModelTest.kt`, `export/DataExportViewModelTest.kt`,
  `delete/AccountDeletionViewModelTest.kt`,
  `location/LocationSettingsViewModelTest.kt`) compile and pass.
- `functions/test/account/*.test.ts` (all 8 files, pre-existing) still pass
  after adding the `index.ts` exports from §2.
- If §3's `firestore.rules` change is applied, re-run
  `functions/test/rules/backendCollections.rules.test.ts` and update its
  now-inverted assertions.
