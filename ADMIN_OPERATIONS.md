# LocalBuzz — Admin Operations (Chunk K)

Companion to `SECURITY.md` (authorization model), `DATA_MODEL.md` (collection
shapes), `BUSINESS_MANAGEMENT.md` (verification-request creation, owned by a
different chunk), and `BUZZ.md` (moderation triggers, owned by a different
chunk). This document is the source of truth for the admin/moderation surface:
authorization, every admin backend function, the audit log, and the exact
cross-chunk gaps this chunk found but does not own the files to fix.

---

## 1. Authorization model

`admin` and `moderator` are Firebase Auth **custom claims** — never a
Firestore field a client can write, matching `SECURITY.md` §2 exactly. Every
layer re-checks independently, so no single layer is a single point of
failure:

1. **UI visibility** (`feature/admin/component/AdminAccessGate.kt` +
   `AdminAccessViewModel.kt`) — force-refreshes the ID token
   (`isCurrentUserAdmin(forceRefresh = true)`) on every screen entry, not
   just once at app start, so a claim grant/revoke takes effect the next
   time the gate is checked without requiring a full re-login. This is a
   **UI-visibility check only** — it exists so a non-admin never even sees
   admin screens render, not as the security boundary itself.
2. **Repository check** (`data/repository/AdminRepositoryImpl.kt`) — reads
   the decoded ID token's claims the same way the gate does; read-list
   methods (pending verifications, open reports, moderation queue,
   suspended users, audit log) query Firestore directly rather than through
   a callable, since `firestore.rules`' own `isAdmin()`/`isModerator()` read
   rules already gate those collections (§4).
3. **Backend check** (`functions/src/services/admin/roleChecks.ts`) — every
   mutating callable under `functions/src/functions/admin/` calls
   `assertIsAdmin`/`assertIsModerator` against `request.auth.token`'s
   decoded claims before doing anything else. Admin SDK callables bypass
   Firestore rules entirely, so **this check, not the rules engine, is the
   only enforcement point for these callables** — quoted directly:

   ```ts
   export function actorRolesFromClaims(claims: Record<string, unknown> | undefined): ActorRoles {
     const isAdmin = claims?.admin === true;
     const isModerator = isAdmin || claims?.moderator === true;
     return { isAdmin, isModerator };
   }
   ```

4. **Firestore/Storage rule enforcement** (§4) — every read this chunk
   relies on is independently gated by `firestore.rules`, not just by the
   callables.

`UserAccount.roles` (a Firestore array field a client could theoretically
write to) is **never** consulted by any of the four layers above — matching
`SECURITY.md` §2's warning almost exactly. **One violation of this exists
today, outside this chunk's file ownership**: `feature/account/AccountViewModel.kt`
independently computes an `isAdmin`/`isModerator` pair from
`UserRole.ADMIN in summaryResult.value.roles` (a Firestore document role
array). It is currently dead code — no "Admin" entry point exists anywhere in
the Account screen that reads it — but if a future change wires an Account
→ Admin entry off that existing field instead of
`AdminRepository.isCurrentUserAdmin()`, it would silently reintroduce the
exact anti-pattern `SECURITY.md` warns against. Flagged for whoever owns
`feature/account/` (not this chunk) — see
`feature/admin/INTEGRATION_REQUIREMENTS.md` §2.

Moderator permissions are narrower than admin's in exactly two places:
`suspendAccount`/`reactivateAccount` require `admin` (not just `moderator`) —
the most consequential account action this chunk exposes — and
`resolveReport`'s `suspend_user`/`reactivate_user` actions escalate that same
requirement even though every other report action only needs `moderator`.
Every other callable (`resolveReport`'s remaining actions, `moderateContent`,
`featureContent`/`unfeatureContent`, `getAdminDashboard`,
`getOperationalMetrics`) accepts either role.

**Admin defaults to deny.** There is no fallback, default role, or "first
user is admin" bootstrap anywhere in this codebase — the only way an account
ever gets `admin`/`moderator` is `scripts/admin/assign-admin.ts` (§8), run
with real Admin SDK credentials outside the app.

---

## 2. Business verification review

**Owned by the business-management chunk, not this one** —
`functions/src/functions/business/reviewVerificationRequest.ts` and
`functions/src/services/business/verificationReview.ts` are outside this
chunk's file ownership (`functions/src/functions/business/`,
`functions/src/services/business/`). This chunk's Android
`AdminRepositoryImpl.reviewBusinessVerification` calls that existing
callable directly, then makes a **second, non-atomic** call to this chunk's
own `recordAdminAuditLog` (§6) — because `reviewVerificationRequest` does not
write an `adminAuditLogs` entry itself. If the audit-log call fails after the
review already succeeded, the review is **not** rolled back (reverting it
would itself need to be a separate, audited action).

What that callable already does correctly (verified by reading it directly,
not just the business chunk's own docs): runs inside a Firestore transaction,
updates the request's `status`/`reviewerUid`/`reviewReason`/`reviewedAt` and
the business's `verificationStatus`/`verificationMethod` atomically, and a
status guard (`if (requestData.status !== "pending") throw
VerificationRequestAlreadyResolvedError`) makes a second review attempt fail
loudly rather than silently double-process — which also resolves the
concurrent-review case (two simultaneous reviewers race the transaction; the
loser sees the already-updated status and throws). Notification-on-decision
is a separate Firestore trigger
(`functions/src/functions/notifications/sendBusinessVerificationNotification.ts`),
decoupled from the review transaction by design.

**Two real gaps found in that file, flagged (not fixed — out of ownership),
see `feature/admin/INTEGRATION_REQUIREMENTS.md` §8 for the exact hand-off:**

1. **No self-approval check.** `reviewVerificationRequestHandler` never
   compares the caller's uid to the business's `ownerUid`/`managerUids` —
   the only gate is holding the `admin` claim. `APP_SPEC.md` §8 and this
   chunk's own brief both require "business owners cannot verify their own
   businesses"; today, an account that happens to hold both the `admin`
   claim and business ownership could approve its own request.
2. **No audit log written in the atomic path at all.** Combined with the
   fact that `recordAdminAuditLog` isn't exported from `functions/src/index.ts`
   either (by design, §7), a verification decision in the current
   environment produces **zero** audit trail end-to-end. Once both callables
   are actually deployed, the two-call sequence above closes this gap for
   real usage, but the atomicity gap in `verificationReview.ts` itself
   remains a code-level issue in a file this chunk cannot edit.

Evidence-privacy requirements this chunk verified rather than assumed:
`businessVerificationRequests/{requestId}`'s `evidenceStoragePath` field
points at Storage-only, admin-read-gated documents (`storage.rules`) — never
public, never returned inline in the callable's response; the Android detail
screen fetches a short-lived download URL on demand rather than caching a
long-lived public one.

---

## 3. Reports review

`functions/src/services/admin/reportResolution.ts`'s `planReportResolution`
is a pure function covering exactly the 9 required actions:
`dismiss, hide, remove, restore, escalate, suspend_user, reactivate_user,
add_note, mark_duplicate`. `resolveReportHandler` wraps it in a single
Firestore transaction that updates the report, the reported entity (for
hide/remove/restore), and the reported account (for suspend/reactivate) —
plus one atomic `adminAuditLogs` write — together.

Reporter-identity exposure is scoped by `firestore.rules`:

```
match /reports/{reportId} {
  allow read: if isSignedIn() && (resource.data.reporterUid == request.auth.uid || isModerator());
  ...
}
```

— only the reporter themselves or a moderator/admin can read a report
(which is where `reporterUid` lives); the `resolveReport` response returns
only `{reportId, status, action}`, never the reporter's identity.

**Known, self-documented schema gap**: there is no dedicated
`internalNotes` field on `Report` yet, so `add_note` reuses the `resolution`
field — which the rule above also lets the *reporter* read. Treat `add_note`
text as **not private from the reporter** until a real `internalNotes` field
is added (tracked in `feature/admin/FEATURE_STATUS.md`'s known limitations,
not silently worked around).

**Temporary suspension via a report is now fully wired** (fixed this
chunk — previously `suspensionExpiresAt` was accepted by
`ResolveReportRequestSchema` but silently dropped before reaching the
suspension logic): `resolveReportHandler` forwards it through
`planReportResolution` into the same `suspensionExpiresAt` field
`suspendAccount` writes directly (§5).

**Self-suspension protection applies on this path too**, both server- and
client-side: `resolveReportHandler` re-applies
`assertNotSelfSuspensionWithoutConfirmation` before a `suspend_user` action
touches the reported account, and (fixed this chunk)
`ReportDetailViewModel`/`ReportDetailScreen` now detect when the reported
user is the signed-in admin and show the same elevated `AlertDialog`
confirmation `UserDetailScreen` already had, before submitting
`SUSPEND_USER` — previously the state/parameter plumbing existed
(`confirmSelfSuspension`) but nothing in the UI ever set it, so a
self-suspend via the Reports queue had no working confirmation path at all.

---

## 4. Buzz moderation and content moderation

`functions/src/services/admin/contentModeration.ts`'s
`planContentModerationStatus` is a pure status-mapping table covering
hide/remove/restore for `event`/`special`/`business`/`buzz_message`
(`moderateContent` requires `channelId` only for `buzz_message`, since
messages are a subcollection of a channel). Exhaustively unit-tested — all
12 entity/action combinations, plus a "hide≠remove" invariant.

`firestore.rules`:

```
match /moderationQueue/{itemId} {
  allow read: if isModerator();
  allow write: if false;
}
```

— the queue is moderator-read, server-write only; nothing a client submits
(including moderation-model output surfaced by the Buzz-moderation chunk's
own `moderateBuzzMessage` trigger) can alter queue state directly.

This chunk does **not** implement automatic permanent bans from model
output, and does not display raw Gemini chain-of-thought anywhere — the
moderation-queue detail screen shows only a moderation-label summary and
reporter context, matching the brief exactly. Every ban/suspend/remove
action requires an explicit admin/moderator tap; a moderation-model
"warn"/"escalate" recommendation is exactly that — a recommendation shown to
a human, never auto-applied.

### 4.1 `hidden` / `removed` / `featured` / `sponsored` — four distinct fields

| Field | Meaning | Who sets it |
|---|---|---|
| `hidden` (events/specials: `status: 'unpublished'`; businesses: `status: 'inactive'`) | Temporarily removed from public discovery | Owner/manager (unpublish) or admin/moderator (`moderateContent`, `hide`) |
| `removed` (events/specials: `status: 'removed'`; businesses: `status: 'suspended'`) | Moderation removal | Admin/moderator only (`moderateContent`, `remove`) |
| `featured` (boolean) | Editorial placement | Admin only (`featureContent`/`unfeatureContent`) |
| `sponsored` (boolean) | Paid placement | Set once at content creation; never touched by `featureContent`/`unfeatureContent` — verified directly: `contentFeature.ts`'s `setContentFeaturedHandler` only ever writes `{ featured, updatedAt }` |

`featureContent`/`unfeatureContent` cover `event`/`special`/`business` only —
buzz messages are deliberately excluded (no editorial-placement concept for
a chat message).

---

## 5. Account suspension

`functions/src/services/admin/accountSuspension.ts` is the **only** path
that can change `users/{uid}.accountStatus` — `firestore.rules` has no
`isAdmin()` bypass on `users/{uid}` at all (unlike businesses/events/
specials), so this Admin-SDK-only callable is not just the preferred path,
it's the only one that exists.

- **Never deletes the account** — only ever flips `accountStatus` between
  `active`/`suspended`.
- **Self-suspension protection is backend-enforced, not just client-side**:
  `assertNotSelfSuspensionWithoutConfirmation` throws
  `SelfSuspensionConfirmationRequiredError` (→ `failed-precondition`) unless
  the caller explicitly passes `confirmSelfSuspension: true` when
  `targetUid === actorUid`. Reused verbatim by `resolveReport`'s
  `suspend_user` action (§3) — one guard, two call sites.
- **Refresh-token revocation** (`auth.revokeRefreshTokens`) forces every
  active session to re-authenticate immediately rather than waiting up to
  ~1 hour for the current ID token to expire naturally. Best-effort — a
  revocation failure does **not** roll back the Firestore status change
  (that field is the operative gate every check reads), and is now logged
  as a warning (fixed this chunk — previously
  `.catch(() => undefined)` discarded the error with no trail at all).
- **Temporary suspension now actually expires** (fixed this chunk).
  Previously, `SuspendAccountRequestSchema.expiresAt` was accepted and
  type-validated but never persisted anywhere — a "suspend for 7 days" call
  produced a permanent suspension in practice, with the 7-day figure surviving
  only as decorative audit-log text. Now:
  - `suspendAccountHandler` persists `users/{uid}.suspensionExpiresAt`
    (a `Timestamp`, or `null` for an indefinite suspension).
  - `reactivateAccountHandler` clears it back to `null`.
  - A new scheduled function,
    `functions/src/functions/admin/reactivateExpiredSuspensions.ts`
    (`onSchedule`, hourly), queries `suspensionExpiresAt <= now` and
    auto-reactivates, writing its own audit entry under the actor sentinel
    `"system:scheduled-reactivation"` so it's clearly distinguishable from an
    admin-initiated reactivation.
  - **This needs a new composite Firestore index** —
    `firestore.indexes.json` is outside this chunk's ownership, so the
    index isn't added yet. See
    `feature/admin/INTEGRATION_REQUIREMENTS.md` §6 for the exact
    definition. Until it exists, the scheduled function's query throws
    `FAILED_PRECONDITION` (a safe failure mode — it does not silently return
    wrong results) rather than running.
  - **No Android UI currently sets an expiry** — `UserDetailScreen`'s
    suspend dialog and `ReportDetailScreen`'s suspend action both always
    submit an indefinite suspension today; the backend now supports a
    temporary one end-to-end, but no screen in this chunk exposes a
    duration picker yet. Tracked as a known limitation, not a regression —
    the previous state was "accepted, then silently ignored," this is
    "correctly enforced once a caller sets it," which is strictly better
    even with no UI yet.

**Admin cannot accidentally suspend themselves** without an extra,
explicit confirmation step — implemented identically on both paths that can
suspend a user (`UserDetailScreen` directly, `ReportDetailScreen` via a
user report): an `AlertDialog` ("Suspend your own account?") gates the
normal reason-entry dialog.

---

## 6. Audit log

Immutable records at `adminAuditLogs/{logId}`:

```ts
{
  schemaVersion: 1,
  actorUid, actorRoles, actionType, entityType, entityId,
  beforeSummary: input.beforeSummary ?? null,
  afterSummary: input.afterSummary ?? null,
  reason: input.reason ?? null,
  requestId: input.requestId ?? null,
  createdAt: FieldValue.serverTimestamp(),
}
```

`firestore.rules`:

```
match /adminAuditLogs/{logId} {
  allow read: if isAdmin();
  allow write: if false;
}
```

— the Admin SDK is the only writer, ever; confirmed by reading every call
site in this chunk's own handlers (all pass short, free-text summary
strings like `` `accountStatus=${beforeStatus}` ``, never a raw verification
document, password, token, or full payment payload). `actionType` is a
closed Zod enum (`AdminAuditActionTypeSchema`) rather than a free-form
string, so "search/filter by safe fields" means querying on a known,
bounded vocabulary.

Two write paths exist:

- **`writeAuditLogInTransaction`** — used by every callable this chunk
  owns, writing the audit entry inside the *same* Firestore transaction as
  the mutation it describes, so the two can never disagree or be silently
  skipped.
- **`writeAuditLog`** (non-transactional) — the standalone
  `recordAdminAuditLog` callable's best-effort fallback, for actions
  performed by a callable this chunk doesn't own (`reviewVerificationRequest`,
  §2; the moderator-triggered path of `moderateBuzzMessage`, owned by the
  Buzz chunk). **Now idempotent on `requestId`** (fixed this chunk) — a
  retry with the same `requestId` returns the original doc's ID instead of
  creating a duplicate entry; omitting `requestId` (every transactional call
  site does) gets no dedup, matching the fact that those calls are already
  atomic with their mutation and never need a retry-driven second write.

**Retention policy**: no automated deletion/archival exists for
`adminAuditLogs` — every entry is retained indefinitely. This is an
intentional starting point (an audit trail that silently expires defeats
its own purpose) but means storage cost grows unbounded; revisit with a
real retention policy (e.g. archive-to-cold-storage after N years) once
volume actually warrants it — not needed at this project's current scale.

---

## 7. Admin backend functions

| Function | File | Role required | Writes audit log |
|---|---|---|---|
| `resolveReport` | `functions/src/functions/admin/resolveReport.ts` | moderator (admin for suspend/reactivate actions) | atomic |
| `moderateContent` | `functions/src/functions/admin/moderateContent.ts` | moderator | atomic |
| `suspendAccount` | `functions/src/functions/admin/suspendAccount.ts` | admin | atomic |
| `reactivateAccount` | `functions/src/functions/admin/reactivateAccount.ts` | moderator | atomic |
| `featureContent` | `functions/src/functions/admin/featureContent.ts` | admin | atomic |
| `unfeatureContent` | `functions/src/functions/admin/unfeatureContent.ts` | admin | atomic |
| `getAdminDashboard` | `functions/src/functions/admin/getAdminDashboard.ts` | moderator | n/a (read-only) |
| `getOperationalMetrics` | `functions/src/functions/analytics/getOperationalMetrics.ts` | moderator | n/a (read-only) |
| `recordAdminAuditLog` | `functions/src/functions/admin/recordAdminAuditLog.ts` | moderator | itself (best-effort, §6) |
| `updateAppConfig` | `functions/src/functions/admin/updateAppConfig.ts` | admin | atomic |
| `reactivateExpiredSuspensions` | `functions/src/functions/admin/reactivateExpiredSuspensions.ts` | n/a (scheduled) | atomic, per account |

All ten callables use Firebase Functions v2 (`onCall`), validate every
request with Zod (`contracts/admin/schemas.ts`), require
`request.auth` (`unauthenticated` otherwise), and pass
`enforceAppCheck: environment.enforceAppCheck` matching every other
callable in this repo.

**None are exported from `functions/src/index.ts`** — this is by explicit
design for this chunk's scope, not an oversight: `functions/src/index.ts` is
outside this chunk's file ownership, and this project runs on the Firebase
Spark plan, which cannot host Cloud Functions at all regardless of exports
(same constraint documented for `provisionUserProfile.ts`,
`recordEngagement.ts`, and `reviewVerificationRequest.ts`). Every function
here is written, and unit-tested against pure logic, exactly as if it were
about to be deployed — see `feature/admin/INTEGRATION_REQUIREMENTS.md` §5
for the exact export lines to add once both conditions (Blaze plan, an
admin UI actually shipping) are met.

**Idempotency**, three distinct patterns coexist by design (not
inconsistency — each fits its own I/O shape):

1. **Dedup-key transaction** (`recordEngagement.ts`, a different chunk's
   pattern this chunk's `writeAuditLog` now mirrors, §6) — a repeat call
   with the same key returns the original result rather than an error or a
   duplicate write.
2. **Status-guard** (`reviewVerificationRequest`'s "already resolved" check,
   §2; implicitly, resolving an already-resolved report) — re-processing an
   already-final item throws rather than replaying success. Prevents
   double side-effects, but a client retrying after a timeout gets a hard
   failure rather than the original success payload.
3. **No guard at all** — `moderateContent`, `suspendAccount`,
   `reactivateAccount`, `featureContent`/`unfeatureContent` have no
   dedup/idempotency mechanism: calling `hide` twice on the same event just
   re-writes the same status and writes a second, functionally-redundant
   audit-log entry each time. Harmless to the entity's final state, but a
   known source of audit-log duplication on client retry — not fixed this
   chunk (would need a `requestId`-style guard threaded through every one
   of these handlers, a larger change than this pass's scope).

---

## 8. Initial admin assignment — `scripts/admin/assign-admin.ts`

A standalone CLI script (not a callable — never reachable from the Android
app):

- Accepts a Firebase **UID**, not an email, by default (`--uid`).
- Requires real Admin SDK credentials (`applicationDefault()`) — never a
  raw service-account-file path.
- Displays the target project ID and UID before doing anything.
- Requires explicit typed confirmation (`--confirm`), or `--dry-run` to
  preview only; omitting both aborts.
- Supports both `--role admin` and `--role moderator` (narrower claim), each
  with `--revoke` to remove instead of grant.
- **Preserves unrelated existing claims** — merges into the existing claims
  object rather than replacing it: `const nextClaims = { ...existingClaims };
  ...`.
- Refuses when the target project name matches Firebase's `demo-*` emulator
  convention combined with `--confirm` — a narrower "ambiguity" guard than
  "any emulator ambiguity whatsoever" (it does not separately detect
  `FIRESTORE_EMULATOR_HOST` pointing elsewhere while `--project` names a real
  project); tightening that further is a reasonable follow-up, not done this
  chunk.
- Writes an audit record to `adminAuditLogs` via the Admin SDK after every
  grant/revoke, using the reserved `role_assignment_script` action type.
- **Token refresh requirement**: a custom-claims change does not take effect
  for an already-signed-in client until its ID token refreshes — either
  naturally (~1 hour) or forced. `AdminAccessViewModel.checkAccess()`
  force-refreshes on every admin-section entry (§1) specifically so a
  freshly-granted admin doesn't have to wait or manually sign out/in; a
  freshly-*revoked* admin loses access the same way, the next time they open
  the admin section (not necessarily instantly if they're mid-session inside
  it already — there's no push-based claim-revocation signal).

**No automated test exists for this script** — a real gap, not fixed this
chunk. It has genuine destructive power (grants Firebase Auth custom claims)
and zero regression coverage today; a future pass should extract its pure
argument-parsing/claim-merging logic into a testable module (mirroring how
every callable's Zod parsing is separated from its `onCall` wrapper) rather
than testing the script's `main()` end-to-end.

---

## 9. Known limitations summary

See `feature/admin/FEATURE_STATUS.md` for the full, current list (test
results, environment constraints, everything not fixed this chunk). The
highest-priority items, repeated here because they cross into this
document's authorization/audit-trail claims:

1. Business verification review (owned by a different chunk) has no
   self-approval check and writes no atomic audit log — §2.
2. `assign-admin.ts` has no automated tests — §8.
3. No emulator-level integration test exists for any of this chunk's
   *transactional* handlers (only their pure planning/validation logic is
   unit-tested) — `functions/test/rules/` is outside this chunk's test-path
   ownership (`functions/test/admin/`, `functions/test/analytics/` only).
4. The admin Config screen's "maintenance mode" toggle writes to a
   different data store than the one the app actually reads at runtime —
   this is a config/analytics-layer issue, detailed in
   `ANALYTICS_AND_CONFIG.md` §5, not an authorization issue, but it means
   toggling maintenance mode from this chunk's own UI currently has **no
   effect** on any real device.
