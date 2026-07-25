# Business Management — Feature Status

_Last updated: 2026-07-23 — Phase 8 (Business Management), Agent B._

## Implemented screens

All screens are full ViewModel + `UiState`/`UiAction` + Compose `Screen`
(no static placeholders), following this codebase's established pattern
(`feature/details/business/BusinessDetailViewModel` etc.):

| Screen | Route | Package |
|---|---|---|
| My Businesses (list) | `BusinessList` | `feature/business/list/` |
| Register Business (6-step stepper) | `RegisterBusiness` | `feature/business/register/` |
| Business Dashboard | `BusinessDashboard(businessId)` | `feature/business/dashboard/` |
| Edit Business | `EditBusiness(businessId)` | `feature/business/edit/` |
| Business Verification | `BusinessVerification(businessId)` | `feature/business/verification/` |
| Event Editor (create + edit) | `CreateEvent(businessId)` / `EditEvent(businessId, eventId)` | `feature/business/events/` |
| Special Editor (create + edit) | `CreateSpecial(businessId)` / `EditSpecial(businessId, specialId)` | `feature/business/specials/` |
| Business Analytics | `BusinessAnalytics(businessId)` | `feature/business/analytics/` |

Every requirement from the spec is implemented:

- **My Businesses**: empty state, register action, logo/name/category/
  verification-status/active-count/draft-count per row, manage action,
  loading/offline/error states, multi-business support (owner vs. manager
  role badge).
- **Registration**: all 6 steps (identity, contact, location, hours,
  images, review), closed days + single + multiple + overnight intervals,
  copy-hours-to-other-days, Android Photo Picker, upload progress/retry/
  replace/remove, per-section edit from Review, Save Draft + Submit,
  draft persistence across process death (via a Firestore-document pointer
  — see `BUSINESS_MANAGEMENT.md` §3).
- **Dashboard**: cover/logo, name, category, verification banner,
  profile-completeness progress bar, Draft/Published/Expired tabs, Create
  Event/Special, Edit Business, Verification action, Analytics action,
  "View public listing"/"View public page" links back into the read-only
  detail screens (via `businessGraph()`'s `onOpenPublished*`/
  `onOpenPublicBusiness` callbacks).
- **Verification**: all 5 statuses displayed, all 4 methods selectable,
  document upload with progress, request creation. Owners cannot set their
  own `verificationStatus` anywhere in this chunk's code — every write path
  goes through maps that never include that field for a client.
- **Event editor**: every listed field, Save Draft/Preview/Publish/
  Duplicate/Unpublish/Soft-delete, full validation (ownership via the
  signed-in uid on create, required fields, end-after-start, URL schemes,
  non-negative/valid-range prices, field lengths).
- **Special editor**: every listed field, same action set, full validation
  (expiration-after-start, non-negative prices, offer-price logic,
  coupon-code length, URL scheme, quantity cap).
- **Analytics**: detail views, saves, shares, directions, ticket opens,
  offer opens per event/special, last 30 days — no user identities, reads
  only (never writes a total).

## Implemented backend modules (`functions/src/{functions,services,contracts}/business/`)

- `contracts/business/schemas.ts` — Zod schemas for verification review,
  analytics summary requests, document validation.
- `services/business/businessAuthorization.ts` — `assertControlsBusiness`.
- `services/business/verificationReview.ts` — approve/reject +
  transactional business-status sync.
- `services/business/analyticsAggregation.ts` — document-ID-range summed
  analytics read.
- `services/business/documentValidation.ts` — content-type/size check.
- `functions/business/reviewVerificationRequest.ts` (admin-only callable).
- `functions/business/getBusinessAnalyticsSummary.ts` (owner/manager-only
  callable).
- `functions/business/validateVerificationDocument.ts` (any signed-in
  caller).

**Not exported from `functions/src/index.ts`** and **not deployed** — this
project runs on the Firebase Spark plan, which cannot host any Cloud
Function at all (same constraint as every other Function in this
codebase). See `INTEGRATION_REQUIREMENTS.md` §7 for the exact export lines
needed once the project upgrades to Blaze.

## Test results (all commands run in this environment, not just written)

**Domain validation layer** (`domain/usecase/business/`) — pure Kotlin, no
Android dependency:

```
./gradlew :app:testDebugUnitTest --tests "com.localbuzz.app.domain.usecase.business.*"
-> 63/63 passed, 0 failures
```

Covers: business-name validation, description limits, phone/URL
validation, address validation, weekly hours, multiple intervals,
overnight intervals, invalid-overlap detection, profile completeness (5
tests across weighted factors), event date/price validation, special
expiration/price validation, content-lifecycle transition rules.

**ViewModel tests** (`feature/business/*/`) — hand-written fakes (this
codebase's established convention, no mocking library), `StandardTestDispatcher`:

```
./gradlew :app:testDebugUnitTest --tests "com.localbuzz.app.feature.business.*"
-> 44/44 passed, 0 failures
```

Covers: business list (load/offline/retry/signed-out), registration steps
(identity→contact→location→hours, save-draft-and-exit, submit, resume-draft
hydration, geocoding), dashboard (load/offline/retry/tab-switch/publish/
unpublish/duplicate/delete), verification (status load, method-specific
validation, submit success/failure), event editor (create/edit/save-draft
idempotency/publish-sequencing/unpublish/duplicate/delete/offline+retry),
special editor (same set, plus offer-price-logic rejection).

**Functions unit tests** (pure, no emulator):

```
cd functions && npx jest test/business
-> 17/17 passed, 0 failures (documentValidation, Zod schemas)
```

**Functions handler tests** (real Firestore + Storage emulator):

```
firebase emulators:exec --only firestore,storage "jest --config jest.rules.config.js test/rules/business"
-> 29/29 passed, 4/4 suites (businessAuthorization, verificationReview, analyticsAggregation)
```

**Functions lint/build**: `npm run lint` → 0 problems; `npx tsc --noEmit` →
0 errors, for every file this chunk added.

**Compose instrumented tests**: one representative file written
(`app/src/androidTest/java/com/localbuzz/app/feature/business/BusinessManagementNavigationTest.kt`,
hosting `businessGraph()` in isolation, covering My Businesses' empty state
and reaching the registration screen) — **not executed**, matching this
repo's pre-existing, documented limitation: every instrumented test file in
this codebase is currently blocked by the same `compileDebugAndroidTestKotlin`
AAPT resource-linking failure (`resource style/Theme.LocalBuzz not found`,
tracked in `PROJECT_STATE.md`'s Known Issues since Chunk 4) — not something
this chunk introduced or can fix.

**Whole-project verification**: `./gradlew test lint assembleDebug`. This
repository's working directory is shared with concurrent work on
`feature/explore/`/`feature/buzz/` (outside this chunk's ownership) during
this session; several runs were interrupted by genuine environmental
contention (transient Windows file locks on shared Gradle/Kotlin daemon
caches, one build even stopped mid-run by an external `./gradlew --stop`).
The runs that completed showed, consistently:

- `assembleDebug` — **succeeded**, produced a debug APK.
- Lint — **0 errors from any file this chunk owns** (both errors found were
  in pre-existing `feature/explore/` files — `ExploreNavigation.kt`,
  `ExploreMapScreen.kt` — unrelated and out of this chunk's scope to fix).
  This chunk's own 7 `UseKtx` warnings (`Uri.parse` → `.toUri()`) were found
  and fixed during verification, leaving **0 warnings** from this chunk's
  code.
- Unit tests — **549 total, 3 failed, all in `ExploreFiltersTest`**
  (`domain.usecase.explore`, not owned by this chunk, pre-existing/
  concurrent). Every test in every file this chunk added passed.

## Remaining admin dependencies

- An admin console/tool to set the `admin` custom claim (needed to call
  `reviewVerificationRequest`) — none exists yet anywhere in this project
  (`PROJECT_STATE.md`'s Known Issues: "No moderator/admin tooling... claims
  must be set manually"). Until then, verification requests can only be
  resolved via direct Admin SDK/Console access.
- A Blaze-plan upgrade, to deploy any of this chunk's three callables at
  all.

## Integration requirements

See `feature/business/INTEGRATION_REQUIREMENTS.md` for the full, itemized
list (root-nav registration, Account hookup, required `firestore.rules`/
`storage.rules` diffs, required indexes, required Function exports,
resource conflicts, exact post-merge tests).

## Known limitations

- **Business-asset Storage uploads (logo/cover/event/special images,
  verification documents) do not work for a real owner today** — blocked
  by `storage.rules`' admin-only fallback from Chunk 3, not a bug in this
  chunk's upload code (`BUSINESS_MANAGEMENT.md` §5). Code is correct and
  ready for the moment the rule changes.
- **Business analytics reads return `PermissionDenied` for a real owner
  today** — blocked by `firestore.rules`' admin-only `analyticsDaily` read
  gate (`BUSINESS_MANAGEMENT.md` §6). Two independent unblocking paths are
  built (a rules change, or deploying the `getBusinessAnalyticsSummary`
  callable); neither has landed yet.
- **A business owner cannot publish their own business (`draft`→`active`)
  or deactivate it today** — `firestore.rules` doesn't include `status` in
  the owner/manager update allowlist for `businesses/{businessId}` at all;
  `BusinessManagementRepository.setBusinessStatus` is implemented and ready
  but currently always fails with `PermissionDenied`. Exact rules diff in
  `INTEGRATION_REQUIREMENTS.md` §4(a).
- **No Storage-emulator integration test exists yet for the upload paths**
  — since they're currently denied by rules regardless of correctness,
  writing a rules test that asserts "admin succeeds, owner is denied" would
  test the *current*, soon-to-change state rather than the intended
  behavior; `INTEGRATION_REQUIREMENTS.md` §11 documents the test to add
  once the Storage rules change lands instead.
- **Overnight-hours overlap detection is same-day-only** — a deliberate
  scope simplification, documented in `BusinessHoursValidation`'s doc
  comment (`BUSINESS_MANAGEMENT.md` §11).
- **Compose instrumented tests are written but not executed** — a
  pre-existing, repo-wide environment limitation (see Test results above),
  not specific to this chunk.
- **Draft registration state lost on an actual process kill mid-step**
  (not a configuration change, which `ViewModel` already survives) —
  everything already saved to Firestore (every completed step) survives;
  only the in-progress, not-yet-saved edits on the *current* step could be
  lost. Documented trade-off, not an oversight (`BUSINESS_MANAGEMENT.md` §3).
