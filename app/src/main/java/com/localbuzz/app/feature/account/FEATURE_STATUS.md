# Chunk J — Account, Settings, and Privacy — Feature Status

See `ACCOUNT_PRIVACY.md` (repo root) for the full design writeup and
`INTEGRATION_REQUIREMENTS.md` (this directory) for exact post-merge steps.

## Starting state of this pass

This pass discovered the entire feature already implemented — screens,
ViewModels, repositories, Cloud Functions, contracts, and most tests — but
**not wired in and not documented**. `PROJECT_STATE.md` has no chunk entry
for it. The work this pass actually did was: verification (reading every
file against the chunk brief), fixing the gaps found, and writing the
required documentation — not ground-up construction. This log reflects that.

## Environment limitation (read this before trusting any "verified" claim below)

**This session has neither Node.js/npm nor a JDK/Gradle toolchain
installed** — `node`, `npm`, and `java` all resolve to "command not found";
`functions/node_modules/` doesn't exist. Unlike every prior chunk's
`PROJECT_STATE.md` entry (which ran `npm run lint/build/test`,
`npm run test:rules` against real emulators, and
`./gradlew test lint assembleDebug`), **none of that could be executed
here**. Everything below marked "verified" means verified by reading the
actual source against the actual call sites/type signatures/enum
definitions — not by a passing build or test run. Do not read this status
file as equivalent to a prior chunk's executed-and-passing verification
log. The exact commands that need to be run before this can be
considered actually done are listed in `INTEGRATION_REQUIREMENTS.md`.

## Screens

All 13 screens from the chunk brief exist and were read in full against the
brief's per-screen requirements list: Account home, Edit profile, Location
settings, Interests, Notification settings (hands off to
`feature/notifications/`, see `ACCOUNT_PRIVACY.md` §2 — not a gap, a
documented scope decision), Subscription status, Saved-item/Trips/Business
navigation (hand off to existing routes, not re-implemented), Blocked users,
Help and feedback, Terms and privacy, Data export, Account deletion,
Sign-out. Per-screen behavior verified against the brief line-by-line — see
`ACCOUNT_PRIVACY.md` §3–12 for the detailed writeup of each.

## Critical bug found: the app does not currently compile

`core/navigation/MainScreen.kt` (line 68) calls:

```kotlin
accountScreen(navController = navController, onNavigateToMyTrips = { ... }, onSignedOut = onSignedOut)
```

**`accountScreen` does not exist anywhere in this codebase** — grepped for
it, zero matches. Only `AccountNavigation.kt`'s `accountGraph(...)` exists,
with a materially different parameter list (5 navigation callbacks plus
`onSignedOut`, not 2). `MainScreen.kt` is out of this chunk's ownership
(root NavHost), so this cannot be fixed here — see
`INTEGRATION_REQUIREMENTS.md` for the exact one-line fix required before
this repo will build.

## Cloud Functions: written and tested, but not exported or deployed

All 8 account Cloud Functions exist
(`functions/src/functions/account/{requestAccountDeletion,
cancelAccountDeletion, processAccountDeletion, requestDataExport,
processDataExport, createDataExportDownload, deleteDataExport,
expireDataExports}.ts`) with matching test files in `functions/test/account/`.
**None are exported from `functions/src/index.ts`** — grepped, zero matches
for "account". `functions/src/index.ts` is out of this chunk's ownership;
exact required export lines are in `INTEGRATION_REQUIREMENTS.md`. Every
function's own doc comment already correctly notes "not deployed in this
environment" (Spark plan, same constraint as every other Function in this
repo) — that part was already accurate and unchanged.

Read in full and checked against the chunk brief's numbered deletion/export
requirements (§Data export, §Account deletion, §Deletion backend in the
brief): the 5-step client flow, the 20-step-equivalent backend cleanup
order (Auth account deleted last, entitlement mirror removed before that,
minimized PII-free audit record, Buzz anonymization via `publicProfiles`
only since messages have no denormalized author fields), the 72-hour grace
period with a working cancel path, server-side recent-auth enforcement via
`auth_time` (never a client boolean), the export's inclusion/exclusion list,
signed-URL-on-demand (never persisted), and the 7-day retention/expiry job
all match the brief closely. See `ACCOUNT_PRIVACY.md` §10–11 for the
detailed trace.

## Real gap found: `firestore.rules` / contracts status-enum mismatch

`firestore.rules` requires client-created `dataExportRequests`/
`accountDeletionRequests` documents to have `status == 'pending'`; the real
initial statuses used everywhere else in the codebase are `"requested"`
and `"scheduled"`. Both collections are only ever written by their trusted
callable (Admin SDK, bypasses rules), so this doesn't break anything today
— but it means the rules' client-create path is dead code that, if ever
exercised, would bypass `requestDataExport`'s rate limit and
`requestAccountDeletion`'s recent-auth/business-coverage checks entirely.
Recommended fix (`allow create: if false` on both, matching `entitlements`)
is in `INTEGRATION_REQUIREMENTS.md` — `firestore.rules` is out of this
chunk's ownership.

## Tests

**Already existed, verified by reading (not by running)**: `AccountViewModelTest`,
`EditProfileViewModelTest`, `InterestsViewModelTest`,
`AccountNavigationTest` (Compose, navigation-only), plus full Functions
coverage for every account Cloud Function
(`functions/test/account/*.test.ts`).

**Added this pass** (all five verified against real ViewModel/UiState/enum
source before being written — every fake repository they use already
existed in `AccountTestFixtures.kt`):

- `BlockedUsersViewModelTest.kt` — load/resolve, unresolvable (removed)
  user handled safely, unblock confirm/dismiss, unblock failure.
- `FeedbackViewModelTest.kt` — validation gating, trimming, diagnostic
  consent default, submit success/failure.
- `DataExportViewModelTest.kt` — load history, request/rate-limit-failure,
  on-demand download URL resolution, delete confirm/dismiss.
- `AccountDeletionViewModelTest.kt` — step sequencing with/without owned
  businesses (**business ownership blocker**), back-step logic, email
  **reauthentication** success/failure, exact-phrase final-confirmation
  gating, submit success/failure.
- `LocationSettingsViewModelTest.kt` — load, use-current-location,
  permission-denied handling, **clear default location** (confirmation-
  gated) and **clear location history** (confirmation-gated, verified it
  never touches the saved default/profile), radius clamping.

**Not written this pass — real, flagged gaps**:

- `AccountSubscriptionViewModelTest` — `AccountSubscriptionViewModel`
  depends on a real `RevenueCatEntitlementRepository`, which (per the
  existing `SubscriptionViewModelTest` pattern) needs a full
  `RobolectricTestRunner` + `RevenueCatIdentityCoordinator` + Android
  `Context` harness, not the plain-JUnit fake-repository pattern every
  other test in this feature uses. Skipped rather than writing something
  unverifiable without a compiler in this environment; worth adding in a
  follow-up with real build tooling available.
- **No new Compose UI tests** beyond the existing `AccountNavigationTest.kt`
  (navigation only). The chunk brief's full Compose test list (deletion
  explanation/subscription-warning/business-disposition/confirmation/
  processing/failure-recovery states, export, blocked users, settings,
  account home, edit profile) is not covered by any instrumented test in
  this feature. `PROJECT_STATE.md`'s Known Issues section documents a
  pre-existing, repo-wide `compileDebugAndroidTestKotlin` AAPT
  resource-linking failure blocking *every* instrumented test since
  Chunk 4 — combined with this environment having no Gradle/JDK to
  attempt it anyway, this was not attempted this pass.
- `functions/test/account/*.test.ts` (all 8, already existing) were read
  but not independently line-audited against every edge case in the chunk
  brief's required backend test list, and were **not executed** (no Node
  in this environment).

## `strings_account.xml`

Created (`app/src/main/res/values/strings_account.xml`) with an
`account_`-prefixed key set for the account home screen, the deletion
flow's safety-critical copy (confirmation phrase, step titles), and the
export flow — checked against every other `strings_*.xml` in the repo for
key collisions.

**Real, flagged gap**: none of the 12 existing screens were rewired to use
it. Every screen currently uses hardcoded string literals — confirmed via a
repo-wide grep for `stringResource`/`R.string.account` in `feature/account/`
(zero matches) before writing anything, so this isn't a regression, it's a
pre-existing gap this pass didn't fully close. Rewiring ~30 files' string
literals without a compiler available in this environment to catch a typo'd
reference was judged too risky to attempt wholesale; the resource file
itself is real and ready for that follow-up.

## Legal or product decisions still required

1. Whether `firestore.rules`' `dataExportRequests`/`accountDeletionRequests`
   client-create path should be tightened to `if false` (see above) — a
   security-posture call for whoever owns `firestore.rules`.
2. Whether "Report technical problem" (chunk brief) needs its own
   `FeedbackCategory` value distinct from `BUG_REPORT`, or the current
   5-value enum is close enough — a product-taxonomy call, not a technical
   blocker.
3. The chunk brief's account-deletion step 20 says "preserve moderation
   evidence only under a documented retention policy" — no such policy
   document exists anywhere in this repo yet. `runAccountDeletionCleanup`
   does not currently special-case moderation-flagged Buzz messages
   differently from any other authored message (both get the same
   image-strip-only anonymization); this needs a real legal/policy decision
   before it can be said to correctly implement "documented retention
   policy," since no policy is documented.
4. Whether the 24-hour data-export rate limit and 15-minute signed-URL TTL
   are the right values for production, or placeholder-reasonable ones
   (`DATA_EXPORT_MIN_INTERVAL_HOURS`, `DATA_EXPORT_DOWNLOAD_URL_TTL_MINUTES`
   in `dataExportContracts.ts`) — not verified against any external
   requirement (GDPR/CCPA response-time rules, etc.).
