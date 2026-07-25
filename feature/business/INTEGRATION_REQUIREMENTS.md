# Business Management — Integration Requirements

_What a merge of this chunk needs from files this chunk does not own. See
`BUSINESS_MANAGEMENT.md` for the design reasoning behind each item below._

## 1. `businessGraph()` root registration

`feature/business/BusinessManagementGraph.kt` exposes:

```kotlin
fun NavGraphBuilder.businessGraph(
    navController: NavHostController,
    onOpenPublishedEvent: (String) -> Unit,
    onOpenPublishedSpecial: (String) -> Unit,
    onOpenPublicBusiness: (String) -> Unit,
)
```

It is **not** called anywhere yet. In `core/navigation/MainScreen.kt`'s
`NavHost` (not owned by this chunk), replace:

```kotlin
businessScreens(navController)
```

with:

```kotlin
businessGraph(
    navController = navController,
    onOpenPublishedEvent = { eventId -> navController.navigate(EventDetailRoute(eventId)) },
    onOpenPublishedSpecial = { specialId -> navController.navigate(SpecialDetailRoute(specialId)) },
    onOpenPublicBusiness = { businessId -> navController.navigate(BusinessDetailRoute(businessId)) },
)
```

(`EventDetailRoute`/`SpecialDetailRoute`/`BusinessDetailRoute` already exist
in `core/navigation/AppRoutes.kt` per Chunk 6 — this just reuses them.)

Entry point: `BusinessManagementRoutes.BusinessList`.

## 2. Account → My Businesses hookup

`feature/account/AccountNavigation.kt`/`AccountScreen.kt` (not owned) today
navigate to `core.navigation.AppRoutes.BusinessRoutes.MyBusinesses` (the old
placeholder route). Retarget that callback to
`BusinessManagementRoutes.BusinessList` once `businessGraph()` is registered
(see §7 for why the old route object still exists and needs reconciling,
not just retargeting one call site).

Also wire (currently nowhere): a "Manage this business" action on
`feature/details/business/BusinessDetailScreen.kt` (Chunk 6, not owned),
visible only to the business's owner/manager, navigating to
`BusinessManagementRoutes.BusinessDashboard(businessId)`.

## 3. Required dependencies

None. This chunk adds no new Gradle dependencies — every library used
(DataStore, Navigation Compose, Coil3, Compose Material3) is already in
`gradle/libs.versions.toml` from prior chunks.

## 4. Required Firestore rules changes

All three are additive (new allowed fields/paths), not restrictive
changes — none of them weaken an existing check.

**(a) `businesses/{businessId}` update — add `status` to the owner/manager
allowlist**, currently missing entirely (an owner cannot publish/deactivate
their own business today):

```
allow update: if isAdmin() ||
  ((resource.data.ownerUid == request.auth.uid || request.auth.uid in resource.data.managerUids) &&
    affectedKeysOnly([
      'name', 'normalizedName', 'slug', 'category', 'description', 'email', 'phone',
      'websiteUrl', 'socialLinks', 'address', 'geo', 'geohash', 'city', 'state', 'country',
      'timezone', 'hours', 'logoUrl', 'coverImageUrl', 'profileCompleteness', 'status',
      'publishedAt', 'updatedAt',
    ]) &&
    // Owner/manager may only move between draft/active/inactive — never suspended/deleted.
    (!('status' in request.resource.data.diff(resource.data).affectedKeys()) ||
      request.resource.data.status in ['draft', 'active', 'inactive']));
```

**(b) `analyticsDaily/{docId}` read — add a business-owner/manager-scoped
read**, alongside the existing admin-only read (needed for
`BusinessAnalyticsDataSource`'s direct-read path; not needed if the project
instead deploys `getBusinessAnalyticsSummary`, see `BUSINESS_MANAGEMENT.md`
§6):

```
allow read: if isAdmin() ||
  (isSignedIn() && resource.data.get('businessId', null) != null && controlsBusiness(resource.data.businessId));
```

**(c) `businessVerificationRequests/{requestId}` — no change required.**
The existing `allow update: if isAdmin();` (no requester path at all) is
intentional and this chunk's `reviewVerificationRequest` callable already
assumes it.

## 5. Required Storage rules changes

The four business-asset write paths are currently **admin-only** (a
documented Chunk 3 fallback — see `BUSINESS_MANAGEMENT.md` §5). Two options,
pick one:

**Option A — resource-scoped rule via a custom claim** (needs a trusted
Function to set a per-business claim/allowlist — more infrastructure, but
survives future Firestore/Storage emulator changes):

```
match /businesses/{businessId}/{assetType}/{fileName} {
  allow write: if isSignedIn() && request.auth.token.get('managedBusinessIds', []).hasAny([businessId])
    && isPermittedImageType() && isUnderMaxSize(10 * 1024 * 1024);
}
```

**Option B — re-attempt the cross-service Firestore ownership check**
(simpler if it now works — Chunk 3's failure may have been an
emulator-version bug, not a real Storage-rules limitation; worth a fresh
`firebase emulators:start` test against the current `firebase-tools`
version before committing to Option A):

```
match /businesses/{businessId}/logo/{fileName} {
  allow write: if isSignedIn() &&
    (firestore.get(/databases/(default)/documents/businesses/$(businessId)).data.ownerUid == request.auth.uid ||
     request.auth.uid in firestore.get(/databases/(default)/documents/businesses/$(businessId)).data.managerUids)
    && isPermittedImageType() && isUnderMaxSize(10 * 1024 * 1024);
}
// ... same pattern for cover/, events/{eventId}/, specials/{specialId}/
```

**Verification documents** (`businesses/{businessId}/verification/{requestId}/{fileName}`)
need the equivalent write rule (owner/manager only) **plus** keep the
existing admin-only *read* — never expose verification documents publicly,
per this chunk's own requirement.

## 6. Required indexes

`My Businesses`'s `MyBusinessesDataSource` runs two simple single-field
queries (`ownerUid ==`, `managerUids array-contains`) — both are covered by
Firestore's automatic single-field indexes, **no new composite index
needed** for that.

`BusinessDashboardViewModel`'s `getEventsForBusiness`/`getSpecialsForBusiness`
(`businessId ==` + `status whereIn`) should be covered by the existing
`events`: `businessId+status+startAt` and `specials`:
`businessId+status+expiresAt` composite indexes (Chunk 3) — **confirm
against a real deploy**; if Firestore rejects the query for lack of an
index, add:

```json
{ "collectionGroup": "events", "fields": [
    { "fieldPath": "businessId", "order": "ASCENDING" },
    { "fieldPath": "status", "order": "ASCENDING" } ] },
{ "collectionGroup": "specials", "fields": [
    { "fieldPath": "businessId", "order": "ASCENDING" },
    { "fieldPath": "status", "order": "ASCENDING" } ] }
```

`BusinessAnalyticsDataSource`/`getBusinessAnalyticsSummary`'s document-ID
range query (`orderBy(FieldPath.documentId())`) needs no composite index —
document-ID ordering is always available.

## 7. Required Function exports

None required to build/lint/test this chunk (verified standalone). To
actually deploy, `functions/src/index.ts` (not owned) needs, once the
project is on the Blaze plan:

```ts
export { reviewVerificationRequest } from "./functions/business/reviewVerificationRequest";
export { getBusinessAnalyticsSummary } from "./functions/business/getBusinessAnalyticsSummary";
export { validateVerificationDocumentCallable } from "./functions/business/validateVerificationDocument";
```

## 8. Admin-review dependencies

`reviewVerificationRequest` requires the caller's Firebase Auth custom
claims to include `admin: true` — this project has **no admin-claim-setting
tooling yet** (per `PROJECT_STATE.md`'s Known Issues: "No moderator/admin
tooling... claims must be set manually via the Admin SDK/Console"). Until
an admin console/tool exists, verification requests can only be
approved/rejected by someone with direct Admin SDK/Firebase Console access
manually setting the claim and invoking the callable (or writing directly
to Firestore with the Admin SDK, bypassing the callable entirely, as an
interim workaround).

## 9. Remote Config requirements

None. This chunk reads no Remote Config values and introduces none.

## 10. Resource conflicts

- **`core/navigation/AppRoutes.kt`'s existing `BusinessRoutes` object**
  (`MyBusinesses`, `Register`, `Dashboard(businessId)`, `CreateEvent`,
  `CreateSpecial`) is now **superseded** by
  `feature/business/BusinessManagementRoutes.kt` but was left untouched
  (not owned). Once `businessGraph()` is wired in per §1, the old
  `BusinessRoutes` object and the five Chunk-1 placeholder files it
  supports (`feature/business/BusinessNavigation.kt`,
  `BusinessDashboardScreen.kt`, `CreateEventScreen.kt`,
  `CreateSpecialScreen.kt`, `MyBusinessesScreen.kt`,
  `RegisterBusinessScreen.kt` — all at `feature/business/`'s top level, not
  in the new subpackages this chunk added) become dead code and should be
  deleted by whoever performs the root-nav swap.
- **`feature/business/di/BusinessManagementModule.kt`** duplicates the
  binding-module pattern of `di/RepositoryModule.kt` rather than adding to
  it (`BUSINESS_MANAGEMENT.md` §10) — functionally correct as-is; folding
  it into the shared module is an optional later cleanup, not a blocker.
- **`BusinessCategory` (this chunk) vs. any future admin-defined category
  taxonomy** — if a later chunk introduces a formal, server-validated
  category enum (e.g. enforced in `firestore.rules`), reconcile against
  this chunk's `domain.usecase.business.BusinessCategory` string values
  (identical to `EventCategory`'s vocabulary) rather than introducing a
  third, incompatible vocabulary.

## 11. Exact post-merge tests

Once §4/§5's rules changes are applied, add (mirroring existing patterns in
`functions/test/rules/`):

- **`functions/test/rules/businesses.rules.test.ts`** (existing file, not
  owned by this chunk): add cases for owner/manager `status` transitions
  (`draft`→`active` succeeds; `draft`→`suspended` fails for a non-admin;
  `active`→`inactive` succeeds for the owner; a manager can do the same).
- **`functions/test/rules/backendCollections.rules.test.ts`** or a new
  `analyticsDaily.rules.test.ts`: business owner/manager can read their own
  entity's `analyticsDaily` docs; an unrelated signed-in user cannot; an
  admin still can.
- **`functions/test/rules/storage.rules.test.ts`** (existing file): owner
  can write `businesses/{id}/logo/`, `cover/`, `events/{eventId}/`,
  `specials/{specialId}/`; an unrelated user cannot; verification-document
  reads remain admin-only both ways.
- **Storage emulator integration test** (new): full upload round-trip via
  `BusinessMediaDataSource` against the real Storage emulator once (b) is
  live — this chunk's uploads were unit/logic-verified but never exercised
  against a real Storage emulator end-to-end, since the write path is
  currently denied by rules (see `FEATURE_STATUS.md`'s Known limitations).
- Once `functions/src/index.ts` exports the three callables (§7): a
  Functions-emulator integration test invoking each end-to-end with a real
  App Check/Auth token, matching `healthCheck`'s existing emulator-exercise
  pattern from Chunk 2.
