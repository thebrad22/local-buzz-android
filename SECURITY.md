# LocalBuzz — Security Model

Companion to `DATA_MODEL.md` (data shapes) and `SECRETS.md` (secret
handling). This document covers the authorization model enforced by
`firestore.rules` / `storage.rules`, why it's structured the way it is, and
what's explicitly deferred.

## 1. Authentication model

No authentication UI exists yet (arrives in Chunk 4 — see
`PROJECT_STATE.md`'s `NEXT_CHUNK_HANDOFF`). This chunk's rules and
repositories are written against the *eventual* Firebase Auth model
described in `APP_SPEC.md` §6.1: email/password and Google Sign-In,
persistent sessions via Firebase Auth's own token refresh, no custom OTP
system.

Every rule and repository method that requires a signed-in caller checks
`request.auth != null` (`isSignedIn()` in rules; `FirebaseAvailability` +
Firebase Auth session state on the Android side, once wired up). Rules
tests in this chunk use `@firebase/rules-unit-testing`'s
`authenticatedContext(uid)`/`unauthenticatedContext()` to simulate both
states without needing real sign-in UI.

## 2. Custom claims are the only trusted role source

`admin` and `moderator` are Firebase Auth **custom claims**, never a
Firestore field a client can write. `firestore.rules`' `hasRole(role)`
checks `request.auth.token.get(role, false) == true` — using `.get(key,
default)`, not direct property access, because a token with no such claim
key at all (the common case for an ordinary user) throws on direct access
instead of safely returning `false`. This was a real bug caught by actually
running the rules tests against the emulator, not just by review — see
§7 and `PROJECT_STATE.md`.

`UserAccount.roles` (a Firestore array field) is **display-only** — never
consulted for authorization decisions. A client could theoretically write
any value there (rules restrict it to `['user']` on create and never allow
changing it afterward, but even if they somehow did, no rule reads it for a
privileged decision). This mirrors `APP_SPEC.md` §8's explicit requirement.

Custom claims themselves can only be set via the Admin SDK — no path exists
(and none will) for a client to request or set its own claim.

## 3. Business ownership/management checks

`controlsBusiness(businessId)` (in `firestore.rules`) looks up the actual
`businesses/{businessId}` document and checks `ownerUid == request.auth.uid
|| request.auth.uid in managerUids`. This is a real Firestore `get()` inside
the rule, evaluated fresh on every request — not a cached/denormalized
claim — so revoking a manager's access (removing them from `managerUids`,
a trusted-backend-only operation) takes effect immediately on their very
next request, no token refresh needed.

`managerUids` itself is never in any client-writable field allowlist — a
user cannot add themselves as a manager of a business they don't already
control. Manager changes are documented as a trusted backend workflow
(no Cloud Function implements it yet — this chunk only enforces that
clients can't do it themselves).

## 4. Entitlement protection

`entitlements/{uid}` is `allow read: if isOwner(uid); allow write: if
false;` — full stop, no admin exception even. The only writer is the
(not-yet-built) RevenueCat-webhook-driven Cloud Function via the Admin SDK,
which always bypasses rules. RevenueCat remains the subscription authority
per `APP_SPEC.md` §7; this collection is purely a read-optimized mirror.

The Kotlin-side interface for this is intentionally named
`EntitlementMirrorRepository`, not `EntitlementRepository` — that name is
already taken by `core.billing.EntitlementRepository` (Chunk 1's no-op
"is Pro active" interface feature UI depends on). A future chunk backs that
interface with this one; see that file's doc comment.

## 5. Firestore rules strategy

- **Deny-by-default fallback** (`match /{document=**} { allow read, write:
  if false; }`) catches anything not explicitly matched — a typo'd
  collection name fails closed, not open.
- **Explicit field allowlists** on every update rule
  (`request.resource.data.diff(resource.data).affectedKeys().hasOnly([...])`)
  — protected fields are protected by *omission* from the allowlist, not by
  a separate negative check that could be bypassed by a new field nobody
  thought to exclude.
- **Create-time defaults are asserted, not just permitted** — e.g. a new
  business must have `verificationStatus == 'unverified'` and
  `status == 'draft'` exactly; a client can't create a pre-verified
  business by simply omitting those fields (a default value in the write
  path isn't a substitute for a rule that actively checks it).
- **`.get(field, default)` over direct property access** for any field that
  might genuinely be absent from a request payload — direct access on a
  missing map key throws an evaluation error (which denies the request, but
  as an error rather than a clean, intentional `false`, and can mask a
  *different* condition that should have been the actual reason for
  denial). Applied throughout after finding the `hasRole()`/business-field
  bugs empirically (§7).
- **Numeric/string/array bounds are validated in rules**, not just in the
  Kotlin mapper layer — a modified or malicious client bypasses the mapper
  entirely, so the rule is the actual enforcement point (search radius
  1–100, interests ≤ 20, title/reason/bio length caps, non-negative prices,
  sortOrder range, etc.).
- **Complex trusted transitions stay in (future) Cloud Functions, not
  rules** — business verification approval, manager-list changes, entitlement
  sync, moderation actions. Rules only ever *deny* these paths to ordinary
  clients; they don't try to encode the full trusted workflow.

## 6. Storage rules strategy

- Deny-by-default fallback, same principle as Firestore.
- Owner-path checks (`users/{uid}/profile/...`, `buzz/.../{uid}/...`) use
  the path's own `{uid}` segment matched against `request.auth.uid` — no
  Firestore lookup needed, so these work exactly as designed.
- Business-asset paths (`businesses/{businessId}/...`) do **not** currently
  verify ownership against Firestore — see the "known limitation" in
  `DATA_MODEL.md` §10. Writes are admin-only until a trusted Cloud Function
  upload flow exists; this is intentionally conservative (denies legitimate
  owners for now) rather than open (which would allow any signed-in user).
- MIME-type and size limits are enforced per path, matching
  `APP_SPEC.md` §6.3's caps.

## 7. What was verified empirically (not just written and assumed correct)

Every rule below was actually exercised against the real Firestore/Storage
emulators via 116 `@firebase/rules-unit-testing` tests (see
`functions/test/rules/*.rules.test.ts`), which caught three real bugs that
code review alone would likely have missed:

1. **`hasRole()` unsafe claim access** — `request.auth.token[role] == true`
   (bracket notation) throws when the claim key is entirely absent (the
   normal case for a non-admin/non-moderator user), rather than returning
   `false`. Every rule using `isAdmin()`/`isModerator()` for an ordinary
   user was at risk of an evaluation error masking the real allow/deny
   logic. Fixed with `.get(role, false)`.
2. **Missing-field evaluation errors on create** — `request.resource.data
   .endAt == null` (events) and `.originalPrice`/`.offerPrice == null`
   (specials) threw when a caller's payload simply omitted the key, rather
   than treating it as absent/null. Fixed with `.get(field, null)`
   throughout create-time optional-field checks.
3. **`savedItems` couldn't be re-saved** — the collection's `allow update:
   if false` blocked the second `.set()` on an already-existing
   deterministic-ID document, since Firestore rules evaluate a `.set()` on
   an existing document as an `update`, not a `create` — regardless of
   which client SDK method was called. Fixed by allowing `update` under the
   same validation as `create` for this specifically-idempotent collection.

A fourth item — Storage's cross-service `firestore.get()` for business
ownership — was implemented with syntax verified against Firebase's own
documented example, then found to fail at runtime in this emulator
environment specifically. See `DATA_MODEL.md` §10 for the fallback taken.

## 8. Threats considered

- **Client-forged privileged fields** (roles, verification, sponsored,
  moderation, entitlements) — addressed via field allowlists (§5).
- **Impersonation** (creating/writing data as another uid) — every create
  rule asserts the relevant uid field equals `request.auth.uid`.
- **Cross-tenant data leakage** (reading another user's private data) —
  every owner-scoped collection requires `isOwner(uid)`; no broad
  authenticated-read fallback exists anywhere (`APP_SPEC.md` §8's explicit
  ban on `if request.auth != null` as a blanket rule).
- **Self-escalation** (granting yourself a role, verifying your own
  business, marking your own report resolved) — covered by the field
  allowlists plus custom-claims-only role model.
- **Reply-chain injection in Buzz** (referencing a message ID from a
  different channel to fake thread continuity) — `exists()` check scoped to
  the *same* channel path.
- **Oversized/malformed input** (huge strings, huge arrays, negative
  prices, out-of-range search radius/sort order) — bounds checks in rules,
  not just client-side.

## 9. Known limitations (deferred, not overlooked)

- Business-asset Storage writes are admin-only pending a trusted Cloud
  Function upload flow (§6, `DATA_MODEL.md` §10).
- No moderator/admin UI or Cloud Functions exist yet — rules correctly gate
  these operations to custom-claim holders, but nothing in this repo
  currently grants those claims (that's an Admin SDK / Firebase Console
  operation, performed manually or via a future trusted Function).
- `ReportStatus`'s value set is a first-pass working set, not given
  explicit values in the original spec (see `DATA_MODEL.md` §7).
- Business ownership/management changes have no implemented workflow yet
  (rules only prevent clients from doing it themselves).
- App Check enforcement is prepared (Chunk 2) but not yet turned on for any
  real project — see `FIREBASE_SETUP.md` §7.

## 10. Emulator test strategy

- **Firestore + Storage rules**: `functions/test/rules/*.rules.test.ts`,
  run via `npm run test:rules` (`firebase emulators:exec` against the real
  Firestore + Storage emulators, never a mocked/simulated rules engine).
  Configured to run with `maxWorkers: 1` (see `jest.rules.config.js`) —
  each test file creates its own rules-test environment (its own project ID
  and ruleset compile), and running them concurrently raced the Storage
  emulator's compile step for whichever project happened to load first.
- **Seed data** (`scripts/seed-emulator-data.js`) always writes through the
  Admin SDK, which bypasses rules by design — seeding never depends on (or
  validates) the rules being permissive.
- Every allow/deny assertion in the test suite exercises a real rule
  evaluation against real emulated data — no rule in this file has *only*
  been verified by reading the `.rules` source.
