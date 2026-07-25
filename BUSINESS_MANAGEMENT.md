# Business Management — Design Writeup

_Chunk: Business Management (Phase 8). Owner: Agent B. This document
follows the same style as `HOME_FEED.md`/`DETAIL_SCREENS.md` — it explains
**why** things are built the way they are, not just what exists. See
`feature/business/FEATURE_STATUS.md` for what shipped and
`feature/business/INTEGRATION_REQUIREMENTS.md` for what a merge needs from
outside this chunk's owned files._

## 1. Scope and starting point

This chunk implements the complete Android business-owner experience:
register/edit a business, manage multiple businesses, submit verification
requests, upload images/documents, create/edit/publish/unpublish/duplicate/
soft-delete events and specials, and view basic aggregate analytics.

Recon at the start of this chunk found the write layer was **already
partially built** — `BusinessRepository.createBusiness`/
`updateBusinessProfile`/`submitVerificationRequest`, `EventRepository.
createEvent`/`publishEvent`/`cancelEvent`, and `SpecialRepository.
createSpecial`/`publishSpecial` all existed and worked. This chunk's file
ownership (`data/repository/BusinessManagementRepository*`, not those
existing files) meant the design had to be: **compose the existing
repositories where they already cover an operation, add a new
`BusinessManagementRepository` for everything they don't** (business
hours/location/status writes, event/special edit-after-create/unpublish/
duplicate/soft-delete, media uploads, "my businesses" listing, analytics
reads) — not a parallel reimplementation of the whole write layer.

## 2. Idempotency

**Requirement**: repeated submission must not create duplicate events/
specials; a retry after a network interruption must be safe; draft-saving
and final publishing must not create separate accidental records.

**Approach chosen: client-generated deterministic document IDs, not a
server-side idempotency-key/dedup-collection scheme.**

- `EventEditorViewModel`/`SpecialEditorViewModel` generate a `UUID` once,
  at construction time, for a *new* event/special (`workingEventId`/
  `workingSpecialId`) — reused for the lifetime of that editor screen,
  including every retried Save Draft/Publish call.
- The very first successful write uses `BusinessManagementRepository.
  createEventDraft`/`createSpecialDraft`, which does `.document(id).set(map)`
  — not `.document().set(map)` (auto-ID) the way `EventRepository.
  createEvent`/`SpecialRepository.createSpecial` do. Every write after that
  first success uses `updateEvent`/`updateSpecial` (a partial `.update()`)
  against the same ID, tracked client-side via a `hasCreatedDocument` flag.
- **Why this over a server-side dedup collection** (the `analyticsDedup`/
  `idempotencyKey` pattern `recordEngagement.ts` already uses): that pattern
  needs a Cloud Function to check-and-set the dedup marker transactionally.
  This project cannot deploy Cloud Functions at all (Firebase Spark plan —
  see §5) and event/special creation is a *client-only* write path (no
  Function currently mediates it, matching how `EventRepository.createEvent`
  already works today). A deterministic ID makes the *document itself* the
  idempotency guarantee — a retried `.set()` with unchanged data is a no-op
  overwrite, and once `hasCreatedDocument` flips true, later saves are
  updates, which can never create a second document by construction. No
  server-side moving part is needed, and it composes with this project's
  existing precedent (`savedItems`' deterministic `{entityType}_{entityId}`
  ID, `DATA_MODEL.md`).
- Business registration follows the same shape one level up:
  `RegisterBusinessViewModel` calls `registerBusiness` (delegates to the
  existing `BusinessRepository.createBusiness`, auto-ID) exactly **once**
  — the first time Step 1 completes — then persists the resulting
  `businessId` via `BusinessRegistrationPointerStore` (a tiny DataStore
  pointer, not a full field mirror — see §3) and every subsequent step
  writes to that same, already-created business document. Revisiting Step 1
  after the business exists calls `updateBusinessProfile`/
  `updateBusinessLocation` instead of `registerBusiness` again — so
  "draft-saving and final publishing" can never diverge into two records:
  there is only ever one Firestore document for a given registration
  attempt, from the very first step onward.

## 3. Registration draft persistence (process death / offline)

**Requirement**: preserve draft state through process recreation and
offline interruptions.

Rather than mirroring the entire registration form into a local
`DataStore` blob (`OnboardingDraftStore`'s approach for onboarding), this
chunk treats the **Firestore business document itself** as the source of
truth for in-progress registration data, from the moment Step 1 completes.
`BusinessRegistrationPointerStore` only remembers `{businessId, step}` per
`uid` — a pointer, not a copy. Resuming registration re-fetches the real
business document (`BusinessRepository.getBusiness`) and hydrates every
field from it, then resumes at the saved step index.

**Why**: this project's `businesses/{businessId}` document is already
created as `status: draft` on Step 1 and updated incrementally by every
later step (§2) — there is no meaningful separate "draft" representation to
maintain in parallel. A full local mirror would risk the two copies
diverging (e.g. an edit made from a different device, or a future admin
action) and adds an entire parallel serializable model
(`BusinessRegistrationDraftDto`-shaped types) for no real benefit. The one
genuinely local-only piece of registration state — which step the user was
on, and locally-selected-but-not-yet-uploaded image URIs mid-upload — is
small enough that losing it on an actual process kill (as opposed to a
config change, which `ViewModel` already survives) is an acceptable,
documented limitation (see Known limitations in `FEATURE_STATUS.md`).

## 4. Business category taxonomy (resolves a Chunk 5 gap)

`Business.category` remains a free-form `String` on the domain model (that
file isn't owned by this chunk). `HOME_FEED.md` §9 and `PROJECT_STATE.md`
decision #38 both flagged this as a real gap: Home's category chips send a
fixed vocabulary (`food`, `live_music`, `nightlife`, ...) as an equality
filter to `BusinessRepository.queryActiveBusinessesNear`, but nothing
constrained what string a business actually stored in `category`, so chip
filtering against businesses was "best-effort" in practice, meaning: almost
never actually matching.

This chunk adds `domain.usecase.business.BusinessCategory` — an enum used
**only by the registration/edit UI's category picker** — whose `.value`
strings are deliberately identical to `EventCategory`'s vocabulary. Writing
`BusinessCategory.FOOD.value` ("food") into `Business.category` means a
business registered through this chunk's UI will, for the first time,
actually match Home's "Food" chip. A new, business-specific taxonomy with
different string values would have "solved" the free-text problem while
leaving the real chip-matching problem exactly as broken as before — so the
fix had to reuse the existing vocabulary, not invent a new one.

## 5. Storage — the admin-only-write blocker, and what this chunk did anyway

`storage.rules`' business-asset paths (logo, cover, event/special images,
verification documents) are **admin-only writes today** — a documented,
tested fallback from Chunk 3 (`PROJECT_STATE.md`'s "Known deviation": the
textbook cross-service `firestore.get()` ownership check from Storage rules
consistently failed at runtime against the real emulator with a `"Null
value error"`, despite matching Firebase's own documented syntax).

This chunk's `BusinessMediaDataSource` implements every upload path
(logo/cover/event-image/special-image/verification-document) fully and
correctly — two-pass sampled bitmap decode, iterative JPEG-quality
reduction, UUID filenames, progress callbacks, client-side MIME/size
pre-validation — matching `FirebaseProfileImageRepositoryImpl`'s pattern
exactly. **None of these uploads will succeed for a real (non-admin) owner
today**, because the underlying Storage path is still admin-only. This is
not a bug in this chunk's code; it's an unresolved platform-level blocker
from three chunks ago that this chunk's ownership boundary (no
`storage.rules` edits) cannot fix. The code is deliberately written to be
correct *the moment* the rules change, not as a placeholder — see
`feature/business/INTEGRATION_REQUIREMENTS.md` for the exact rules diff
needed and the two ways to unblock this (a resource-scoped Storage rule
using a signed custom claim, or revisiting the cross-service check now that
more Firebase CLI releases have shipped since Chunk 3).

## 6. Business analytics — two parallel unblocking paths, neither wired to rules changes

`firestore.rules` gates all `analyticsDaily` reads to `isAdmin()` only
(`ENGAGEMENT_ANALYTICS.md`) — a business owner reading their own content's
engagement numbers needs a rules change this chunk cannot make. Two
independent paths were built so the project can pick either:

1. **Direct Firestore read** (what Android actually uses today):
   `BusinessAnalyticsDataSource` queries `analyticsDaily` by a
   **document-ID range** (`{entityType}_{entityId}_{startDate}` through
   `{entityType}_{entityId}_{endDate}`), the same prefix-range trick
   `Geohash.kt`'s query bounds already use, summing the 14 counter fields
   client-side. This needs a `firestore.rules` addition (documented
   exactly in `INTEGRATION_REQUIREMENTS.md`) to actually return data for a
   non-admin caller — until then it returns `PermissionDenied`, which the
   Analytics screen surfaces as a clear (non-crashing) error state.
2. **`getBusinessAnalyticsSummary` callable** (`functions/src/functions/
   business/`): reads the same collection via the Admin SDK, authorizing
   the caller with `assertControlsBusiness()` instead of a rules change.
   This works the moment Cloud Functions can be deployed (Blaze plan) with
   **zero** `firestore.rules` change — but this project is on Spark and
   cannot deploy any Function today (§8), so it's equally blocked right
   now, just by a different constraint.

Both are real, tested (against the Firestore emulator), and documented —
picking between them is a product/infrastructure decision for whoever owns
`firestore.rules`/the Blaze upgrade, not something this chunk can resolve
unilaterally.

## 7. Protected fields — explicit write models, never whole-object writes

Every write this chunk performs builds a hand-constructed
`Map<String, Any?>` (`data/datasource/business/BusinessManagementWriteMaps.kt`)
or reuses an existing one (`eventCreateMap`/`specialCreateMap`/
`eventPublishMap`/`specialPublishMap` from `data.mapper`) — never a DTO or
domain object passed directly to `.set()`/`.update()`. This is the existing
codebase convention (`BusinessMapper.kt`'s doc comment: "so server-forced
fields can never be smuggled in from caller input") and this chunk follows
it exactly: `verificationStatus`, `sponsored`, `popularityScore`,
`sourceType`/`sourceUrl`/`sourceConfidence`, `reviewerUid`/`reviewReason`,
and admin-only `status` transitions are never present in any client-facing
write-model function signature this chunk defines.

## 8. Backend Functions — what exists, and why none of it is deployed or exported

`functions/src/functions/business/`, `functions/src/services/business/`,
`functions/src/contracts/business/` implement:

- `reviewVerificationRequest` (admin-only callable) — approves/rejects a
  `businessVerificationRequests` doc and atomically syncs the parent
  business's `verificationStatus` in one transaction. This is the
  **protected status transition** module the spec calls for — there is
  literally no other way an admin can resolve a verification request,
  since `firestore.rules` gives the requester no update path at all.
- `getBusinessAnalyticsSummary` (owner/manager-only callable) — see §6.
- `validateVerificationDocument` (any signed-in caller) — a pre-upload
  content-type/size check mirroring `storage.rules`' write-time
  validation, so a client gets a clear rejection reason before spending
  upload bandwidth.
- `businessAuthorization.ts` (`assertControlsBusiness`) — the
  server-side "does this uid own/manage this business" check every
  business-scoped callable above needs, mirroring `firestore.rules`'
  `controlsBusiness()` on the Admin SDK side (which bypasses rules
  entirely, so this is the *only* enforcement for these callables).

**None of these are exported from `functions/src/index.ts`** (explicit
instruction) and **none are deployed** — this project runs on the Firebase
Spark plan, which cannot host any Cloud Function at all, the same
constraint every other Function in this codebase already documents
(`recordEngagement.ts`, `moderateBuzzMessage.ts`). They are built, linted,
type-checked, and tested against the real Firestore emulator (29 tests) so
they are ready to export and deploy the moment both an admin-review
surface and a Blaze upgrade exist — see `INTEGRATION_REQUIREMENTS.md` for
the exact export lines and admin-tooling dependencies.

## 9. Navigation — a parallel graph, not a modification of the existing one

`feature/business/BusinessManagementRoutes.kt` + `BusinessManagementGraph.kt`
define a complete, type-safe (kotlinx.serialization) route set and a
`businessGraph()` `NavGraphBuilder` extension — but this chunk's Chunk-1-era
placeholder files (`feature/business/BusinessNavigation.kt`'s
`businessScreens()`, and the five placeholder screens it registers) are
**left completely untouched**, because `MainScreen.kt`'s root `NavHost`
(not owned by this chunk) already calls `businessScreens(navController)`
today. Deleting or repurposing those files would break the whole app's
compile the moment this chunk's changes land, for a `MainScreen.kt` edit
this chunk isn't allowed to make. The new, real screens live in their own
subpackages (`feature/business/list/`, `register/`, `dashboard/`, `edit/`,
`verification/`, `events/`, `specials/`, `analytics/`) specifically so
there's no filename collision with the old placeholders either. See
`INTEGRATION_REQUIREMENTS.md`'s "Resource conflicts" for the exact
one-time swap (`businessScreens` → `businessGraph`, plus deleting the now-
dead placeholder files) a root-navigation-owning change needs to make.

## 10. Hilt wiring — a chunk-local module, not an edit to `di/RepositoryModule.kt`

`feature/business/di/BusinessManagementModule.kt` binds
`BusinessManagementRepository`/`BusinessRegistrationPointerStore` in a
module that lives entirely inside this chunk's owned `feature/business/`
tree, rather than adding `@Binds` lines to the shared
`di/RepositoryModule.kt` (not owned). Hilt has no requirement that every
binding live in one central module — this compiles and injects correctly
standalone. See `INTEGRATION_REQUIREMENTS.md` for the (optional) cleanup
of folding this into the shared module later.

## 11. Known, deliberate simplifications

- **Special editor has no location fields** — matching the spec's literal
  field list for the Special editor (no address/coordinates listed, unlike
  Event). A special's location fields (`address`/`geo`/`geohash`/`city`/
  `state`/`country`/`timezone`) are populated automatically from the
  owning business at creation time, not exposed as editable UI.
- **Edit Business is one scrollable form, not a re-run of the 6-step
  stepper** — editing an existing business's already-set fields doesn't
  need the same guided, one-question-at-a-time flow a first-time
  registration does; a single form with one "Save changes" action is a
  more appropriate edit-mode UX and reuses the exact same validators.
- **Overnight-hours overlap detection is same-day-only** — an overnight
  interval (e.g. Monday 22:00–02:00) is checked for overlap against other
  intervals *on that same day's list*, not against the *next* day's
  opening interval. Documented in `BusinessHoursValidation`'s doc comment
  as a deliberate scope boundary, not an oversight.
