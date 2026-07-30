# Admin Operations & Analytics/Config — Feature Status

_Last updated: 2026-07-25 — Chunk K, Agent K._

Most of this chunk's code (Android `feature/admin/`, `core/analytics/`,
`core/config/`, `core/crashreporting/`, `data/repository/AdminRepositoryImpl.kt`,
`domain/usecase/admin/`, and the Functions `admin`/`analytics`/`config`
modules) already existed in this working directory when this pass began, but
the four docs this chunk's brief requires (`ADMIN_OPERATIONS.md`,
`ANALYTICS_AND_CONFIG.md`, this file, and `INTEGRATION_REQUIREMENTS.md`) did
not — despite dozens of source files citing them by name as the source of
truth. This pass wrote those four docs, audited the existing implementation
against the brief in full, fixed the real gaps that fell inside this
chunk's file ownership, and left everything else honestly documented as a
known limitation rather than silently claimed as done.

## Implemented screens

All 13 routes exist, wired into `adminGraph()`
(`feature/admin/navigation/AdminNavigation.kt`), each independently wrapped
in `AdminAccessGate` (own `requireAdmin` per screen, not one gate around the
whole graph):

| Screen | Route | Access | Package |
|---|---|---|---|
| Admin dashboard | `Dashboard` | moderator+ | `feature/admin/dashboard/` |
| Verification queue | `Verifications` | admin | `feature/admin/verification/` |
| Verification detail | `VerificationDetail(requestId)` | admin | `feature/admin/verification/` |
| Reports queue | `Reports` | moderator+ | `feature/admin/reports/` |
| Report detail | `ReportDetail(reportId)` | moderator+ (admin escalation for suspend/reactivate actions, enforced server-side) | `feature/admin/reports/` |
| Moderation queue | `Moderation` | moderator+ | `feature/admin/moderation/` |
| Moderation detail | `ModerationDetail(itemId)` | moderator+ | `feature/admin/moderation/` |
| Users | `Users` | admin | `feature/admin/users/` |
| User detail | `UserDetail(uid)` | admin | `feature/admin/users/` |
| Content | `Content` | admin | `feature/admin/content/` |
| Audit log | `AuditLog` | admin | `feature/admin/audit/` |
| Operational metrics | `Metrics` | admin | `feature/admin/metrics/` |
| Configuration | `Config` | admin | `feature/admin/config/` |

Plus `feature/admin/maintenance/MaintenanceScreen.kt` and
`RequiredUpdateScreen.kt` (not on the `adminGraph()` route table — they're
meant to gate the *entire* app's composition root, not live inside the
admin section itself; see `INTEGRATION_REQUIREMENTS.md` §7).

`adminGraph()`'s signature matches this chunk's brief exactly:

```kotlin
fun NavGraphBuilder.adminGraph(
    navController: NavHostController,
    onOpenEvent: (String) -> Unit,
    onOpenSpecial: (String) -> Unit,
    onOpenBusiness: (String) -> Unit,
    onOpenBuzzMessage: (channelId: String, messageId: String) -> Unit,
)
```

`onOpenEvent`/`onOpenSpecial`/`onOpenBusiness`/`onOpenBuzzMessage` are
accepted (per the brief) but not called from any route body — no existing
`feature/details/` screen currently accepts an "opened from admin" entry
context, and wiring that is out of this chunk's "minimum secure
administration" scope.

## Fixed this pass

All within this chunk's owned file paths (`functions/src/functions/admin/`,
`functions/src/services/admin/`, `functions/src/contracts/admin/`,
`functions/src/services/config/`, `functions/test/admin/`,
`functions/test/analytics/`, `feature/admin/` (Android), `core/analytics/`,
`core/config/`, `core/crashreporting/`):

1. **Self-suspension confirmation gap on the Reports path** — `ReportDetailScreen`/
   `ReportDetailViewModel` had the `confirmSelfSuspension` plumbing but
   never detected a self-targeting `suspend_user` action or showed the
   confirmation dialog `UserDetailScreen` already had. Now mirrors that
   screen exactly: `isSelf` computed on load, `requestResolve()` routes
   through an `AlertDialog` confirmation before submitting when the
   reported user is the signed-in admin. See `ADMIN_OPERATIONS.md` §3.
2. **`recordAdminAuditLog`'s `requestId` is now idempotent** —
   `writeAuditLog` queries for an existing doc with the same `requestId`
   before creating a new one; a retried call returns the original doc ID
   instead of duplicating the entry. See `ADMIN_OPERATIONS.md` §6.
3. **`searchRadiusOptions` added to server-side config validation** —
   previously present on the Android read side but entirely absent from
   `remoteConfigValidation.ts`'s `CONFIG_KEY_SPECS`, so `updateAppConfig`
   silently dropped it. Added a `numberArray` config-value type (clamped
   per-element, deduplicated, sorted, capped at 10 entries) and widened
   `AppConfigUpdateSchema` to accept it. See `ANALYTICS_AND_CONFIG.md` §3.1.
4. **Temporary account suspension now actually expires** —
   `suspensionExpiresAt` was accepted by `SuspendAccountRequestSchema` and
   `ResolveReportRequestSchema` but never persisted or acted on; a "suspend
   for 7 days" call produced a permanent suspension. Fixed: the field is
   now persisted on `users/{uid}`, cleared on reactivation, forwarded
   through `resolveReport`'s `suspend_user` action too, and a new scheduled
   function (`functions/src/functions/admin/reactivateExpiredSuspensions.ts`,
   hourly) auto-reactivates expired suspensions. **Needs a new composite
   Firestore index not yet added** — see `INTEGRATION_REQUIREMENTS.md` §6.
   **No Android UI yet sets an expiry** — see `ADMIN_OPERATIONS.md` §5.
5. **Refresh-token revocation failures on suspend are now logged** —
   previously `.catch(() => undefined)` discarded the error with no trail;
   now logged as a structured warning.
6. **`getAdminDashboard` now logs on success**, matching every sibling
   callable (previously logged only on error).
7. **New/updated tests** within this chunk's owned test paths:
   - `functions/test/admin/remoteConfigValidation.test.ts` — 6 new cases for
     `searchRadiusOptions` (accept/clamp/reject-non-array/reject-empty/
     reject-non-numeric-element/reject-over-maxItems).
   - `functions/test/admin/reportResolution.test.ts` — 4 new cases for
     `suspensionExpiresAt` forwarding through `planReportResolution`.
   - `app/src/test/java/com/localbuzz/app/feature/admin/reports/ReportDetailViewModelTest.kt` —
     5 new cases covering `isSelf` detection and `requestResolve`'s
     confirmation routing.
   - `app/src/test/java/com/localbuzz/app/feature/admin/component/AdminAccessViewModelTest.kt` —
     new file, 5 cases covering the required "no claims denied / moderator
     limited access / admin access" test list plus the forced-token-refresh
     behavior.
   - `FakeAdminRepository.kt`/`testReport()` widened (`entityId` now
     parameterizable, class made `open`) to support the above without
     breaking any existing test.

## Not fixed this pass (found, documented, out of this chunk's ownership or scope)

1. **Business verification review has no self-approval check and writes no
   atomic audit log** — `functions/src/functions/business/reviewVerificationRequest.ts`
   and `functions/src/services/business/verificationReview.ts` are outside
   this chunk's file ownership (`functions/src/functions/business/`,
   `functions/src/services/business/` are not in the owned-paths list).
   Flagged via a spawned background task (see this session's task list) and
   documented in `ADMIN_OPERATIONS.md` §2.
2. **The admin Config screen's maintenance-mode toggle writes to Firestore;
   the app's actual maintenance/version gate reads Firebase Remote
   Config** — two unconnected data stores for the same conceptual setting.
   Root-caused and documented with a recommended fix in
   `ANALYTICS_AND_CONFIG.md` §3, not implemented this pass because closing
   it safely needs a build/compile verification this environment could not
   provide (see "Test results" below).
3. **`MaintenanceGate`/`VersionGate` have no call site anywhere in the app's
   actual startup/composition path** — `MaintenanceScreen`/`RequiredUpdateScreen`
   exist and are correct but unreachable. Integration point documented in
   `INTEGRATION_REQUIREMENTS.md` §7; the actual wiring touches
   `LocalBuzzApp.kt`/`MainScreen.kt`, outside this chunk's ownership.
4. **`adminGraph()` is not registered on the root `NavHost`**, and **no
   Admin entry point exists in the Account screen** — both by design for
   this chunk (`core/navigation`'s root NavHost and `feature/account/` are
   explicitly outside this chunk's file ownership). Exact one-line
   registrations documented in `INTEGRATION_REQUIREMENTS.md` §1–2.
5. **No automated test exists for `scripts/admin/assign-admin.ts`** — a
   script with real Firebase-Auth-custom-claim-granting power, zero
   regression coverage. Not added this pass; see `ADMIN_OPERATIONS.md` §8
   for the recommended approach (extract pure logic into a testable
   module).
6. **No emulator-level integration test exists for any of this chunk's
   transactional handlers** (`suspendAccountHandler`, `resolveReportHandler`,
   `moderateContentHandler`, `setContentFeaturedHandler`,
   `getAdminDashboardCounters`, `getOperationalMetricsCounters`,
   `writeAuditLog`/`writeAuditLogInTransaction`, the new
   `reactivateExpiredSuspensionsHandler`) — only their pure planning/
   validation logic is unit-tested. `functions/test/rules/` (where such
   tests would live, following this repo's existing convention) is outside
   this chunk's owned test paths (`functions/test/admin/`,
   `functions/test/analytics/` only).
7. **No Compose/androidTest coverage exists for the admin module** — zero
   files under `app/src/androidTest` reference admin/config/maintenance
   screens. Not added this pass, and would hit the same pre-existing,
   repo-wide instrumented-test blocker other chunks have already documented
   (`PROJECT_STATE.md`'s Known Issues: every instrumented test file in this
   codebase is blocked by a `compileDebugAndroidTestKotlin` AAPT
   resource-linking failure since Chunk 4) — not something this chunk
   introduced or can fix.
8. **No unit tests exist for `PrivacyAnalyticsLogger`, `ConsentStore`/
   `AndroidConsentStore`, `AdminCrashReporter`, `AdminClaimsDataSource`,
   `ContentViewModel`, `ModerationDetailViewModel`, or `AuditLogViewModel`**,
   and `DefaultAppConfigRepository`'s actual fetch/cache/fallback behavior
   is untested (only the pure `AppConfigContract` clamp/spec logic is).
   `SensitiveParamGuardTest.kt` (sensitive-parameter rejection) already
   existed and covers one required test-list item; the rest of the
   "Analytics"/"Configuration" required-test lists beyond what's itemized
   under "Fixed this pass" above remain open.
9. **`assign-admin.ts`'s emulator-ambiguity guard is narrower than "any
   emulator ambiguity"** — it only catches a `demo-*`-prefixed project name,
   not e.g. a `FIRESTORE_EMULATOR_HOST` env var pointing elsewhere while
   `--project` names a real project.
10. **No dedup/idempotency guard exists for `moderateContent`,
    `suspendAccount`, `reactivateAccount`, `featureContent`/
    `unfeatureContent`** (unlike `recordEngagement`'s dedup-key pattern or
    the status-guard `reviewVerificationRequest`/report-resolution use) —
    a retried call re-writes the same final state harmlessly but produces a
    duplicate audit-log entry per retry.
11. **`AccountViewModel.kt` (not owned) computes an `isAdmin`/`isModerator`
    pair from a Firestore roles array** — currently dead code (no Account
    entry point reads it), but a latent anti-pattern risk if a future
    change wires an Admin entry point off that field instead of
    `AdminRepository.isCurrentUserAdmin()`. See `ADMIN_OPERATIONS.md` §1.

## Test results

**This session's environment has no Node.js, npm, or Java/Gradle
installed** — verified directly:

```
$ node --version    -> command not found
$ npm --version     -> command not found
$ java -version     -> command not found
```

(checked in both the Bash and PowerShell tool surfaces available this
session). This means **no test command could actually be executed in this
session** — every claim below about a test file's *content* is from
directly reading it; pass/fail status is not independently confirmed here
and must be verified by running the commands below in an environment with
the required toolchains before treating this chunk as deploy-ready.

Commands that should be run (not run this session):

```
cd functions && npm test
  -> exercises functions/test/admin/*.test.ts, functions/test/analytics/*.test.ts
     (pure logic only — planContentModerationStatus, planReportResolution,
     clampAndValidateConfigValues, actorRolesFromClaims, buildAuditLogDoc,
     Zod schema parsing — no Firestore emulator needed for these)

cd functions && npx tsc --noEmit
  -> should be 0 errors for every file this chunk touched; the new
     `numberArray` ConfigValueType and Timestamp usage in
     accountSuspension.ts/reportResolution.ts/reactivateExpiredSuspensions.ts
     are new type surface introduced this pass and have not been
     independently type-checked in this environment

./gradlew :app:testDebugUnitTest --tests "com.localbuzz.app.feature.admin.*"
./gradlew :app:testDebugUnitTest --tests "com.localbuzz.app.core.analytics.*"
./gradlew :app:testDebugUnitTest --tests "com.localbuzz.app.core.config.*"
  -> exercises every ViewModel/pure-logic test listed under "Fixed this
     pass" above, plus the pre-existing suite (AdminDashboardViewModelTest,
     UserDetailViewModelTest, VerificationDetailViewModelTest,
     AppConfigContractTest, MaintenanceGateTest, VersionGateTest,
     SensitiveParamGuardTest, AnalyticsLoggerTest, CrashReporterTest,
     RemoteConfigRepositoryTest)

./gradlew lint assembleDebug
  -> not run this session; the Kotlin changes in this pass (ReportDetailScreen.kt/
     ReportDetailViewModel.kt, FakeAdminRepository.kt, AdminAccessViewModelTest.kt)
     were reviewed by hand for import correctness and Kotlin syntax but not
     compiled
```

**Whoever picks up this chunk next should run all of the above before
relying on this pass's Kotlin/TypeScript edits being correct** — they were
written carefully and cross-checked against this repo's existing patterns
(matching `UserDetailScreen`'s exact self-suspension dialog structure,
matching `expireOldEventsAndSpecials.ts`'s exact scheduled-function
pattern), but no compiler in this environment confirmed them.

## Integration requirements

See `feature/admin/INTEGRATION_REQUIREMENTS.md` for the full, itemized list
(root-nav registration, Account entry point, required Function exports,
required Firestore index, Crashlytics/Analytics/Remote Config Gradle
dependencies, maintenance/version-gate startup integration, exact
post-merge tests).

## Known limitations

Everything under "Not fixed this pass" above is a known limitation. Two
additional items not already covered:

- **Audit log retention is unbounded** — no archival/deletion policy exists
  for `adminAuditLogs`; intentional starting point (`ADMIN_OPERATIONS.md`
  §6), revisit once real volume warrants it.
- **`add_note` report resolutions are not actually private from the
  reporter** — reuses the `resolution` field, which `firestore.rules` also
  lets the reporter read; a real `internalNotes` field is needed to close
  this (`ADMIN_OPERATIONS.md` §3), not added this pass (would need a
  `Report` schema change outside this chunk's narrow fix scope for this
  pass).
