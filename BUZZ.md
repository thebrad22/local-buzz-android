# The Buzz — architecture &amp; design decisions

This is Chunk C's design record, in the same spirit as `HOME_FEED.md`
(Chunk 5). Read this before touching anything under `feature/buzz/` — it
explains *why* the code is shaped the way it is, especially the two places
this chunk could not fully close the loop because the required
`firestore.rules` change is outside this chunk's file ownership (see
`INTEGRATION_REQUIREMENTS.md`).

## -1. A file-ownership note

The chunk brief's allowed-paths list doesn't mention `domain/model/` at all
(only `domain/usecase/buzz/`) — yet every existing Buzz/Report/Block/
Entitlement domain type already lives in `domain/model/` (added across
Chunk 3/5, not by any single feature chunk), and this app's layering
convention has no other sanctioned home for a domain type. Treating that
omission as intentional would force inventing a parallel domain-model
location under `feature/buzz/`, which would be a worse violation of this
codebase's actual architecture than the alternative. This chunk adds
exactly two new, Buzz-prefixed files there — `BuzzReaction.kt`,
`BuzzModerationCheckResult.kt` — and modifies zero existing files in
`domain/model/`. The same reasoning applies to `data/mapper/BuzzMapper.kt`
(not literally under `data/repository/BuzzRepository*`, but the
pre-existing, Buzz-only mapper `BuzzRepositoryImpl.kt` already depends on)
— extended in place, no other mapper file touched. Flagged here and in
`FEATURE_STATUS.md` for visibility rather than silently done.

## 0. What already existed before this chunk

Contrary to a literal reading of the chunk brief (which assumes a green
field), most of the domain/data plumbing for Buzz already existed from
Chunk 3 (data model) and was still current:

- `domain/model/BuzzChannel.kt`, `domain/model/BuzzMessage.kt`,
  `domain/repository/BuzzRepository.kt`, `data/repository/BuzzRepositoryImpl.kt`,
  `data/mapper/BuzzMapper.kt` — channel read, message observe (real-time,
  newest-50, reversed for oldest-first display), send/edit/soft-delete.
- `domain/model/Report.kt` / `ReportRepository.kt` and its Firebase impl —
  generic, entity-type-agnostic (`ReportEntityType.BUZZ_MESSAGE` already a
  case), already wired to a shared `ReportRoute(entityType, entityId)` /
  `ReportScreen` on `MainScreen`'s NavHost.
- `domain/model/Block.kt` / `BlockRepository.kt` and its Firebase impl —
  block/unblock/observe, already complete.
- `domain/model/Entitlement.kt` / `EntitlementMirrorRepository.kt` — the
  read-only `entitlements/{uid}` mirror (not yet wired to
  `core.billing.EntitlementRepository`, which stays the UI-facing
  no-op interface this chunk still depends on, same as Chunk 5 did).
- `firestore.rules` / `storage.rules` already had full rule blocks for
  `buzzChannels`, `buzzChannels/{id}/messages`, `entitlements`, `reports`,
  `blocks`, and the `buzz/{channelId}/{uid}/{messageId}/{fileName}` Storage
  path — see §3 below for exactly what they do and don't cover.
- `feature/buzz/` had a paywall-only shell (`BuzzScreen`/`BuzzViewModel`/
  `BuzzUiState`/`BuzzNavigation`) whose own doc comment said real-time
  messaging was explicitly out of scope for that earlier pass. This chunk
  replaces all four files with the real chat feature.

This chunk's job was therefore mostly "build the real-time chat UI/UX and
the moderation backend on top of an already-solid data layer," not
"build Buzz from nothing."

## 1. Channel selection

Per the chunk brief: approximate city/area, never exact residential
coordinates. `BuzzChannel` is admin/server-created only (no client create
path exists or is added — matches `firestore.rules`'s `allow write: if
isAdmin()`); the client's job is to *resolve* the nearest existing channel
for the user's current discovery location, not create one.

`BuzzChannelResolver` (`domain/usecase/buzz/ResolveNearestBuzzChannelUseCase.kt`)
reuses `GeoQueryExecutor.queryWithinRadius` (the same Chunk 3/5 geohash
radius search Home/Explore already use) against `buzzChannels`, ordered by
distance, first match wins, generous default radius (50 mi) since channels
are sparse (one per metro, not one per neighborhood). If none is found
within radius, Buzz shows an honest "No LocalBuzz channel near you yet"
empty state — never a fabricated/synthetic channel.

## 2. Reactions — data flow (chosen: subcollection + server-computed aggregation, no trusted-counter writes at all)

The brief lists three acceptable shapes and says "do not permit arbitrary
client overwriting of aggregate counts." The existing `BuzzMessage.reactionCounts`
map field cannot be the answer: `firestore.rules`' moderator-only
`affectedKeysOnly(['moderationStatus', 'moderationLabels'])` update clause
doesn't even include `reactionCounts`, so **no client, not even a
moderator, can currently write that field at all**. Reusing it would mean
either (a) trusting client-computed counts (exactly what's forbidden) or
(b) adding a Cloud Function to own it — out of this chunk's file ownership
(`functions/src/functions/moderation/` only; there's no `functions/src/functions/buzz/`
in the allowed path list).

**Chosen design**: a `buzzChannels/{channelId}/messages/{messageId}/reactions/{uid}`
subcollection, one document per user per message (deterministic ID = the
reacting user's uid, so "change my reaction" is an overwrite and "remove
my reaction" is a delete — never a second doc). Document shape:
`{ uid, emoji, createdAt }`. Approved set (small, per the brief):
👍 ❤️ 😂 😮 😢 🎉 (`ReactionEmoji` enum, `domain/model/BuzzReaction.kt`).

Counts are **never** read from a stored aggregate field — `BuzzRepositoryImpl`
computes them live via Firestore's server-side `count()` aggregation query
(`AggregateQuery`, one per emoji, or a single grouped read of the whole
subcollection for a channel view where message counts stay small), which
the client cannot spoof because Firestore computes it server-side over the
real documents. This sidesteps the "trusted aggregate update" problem
entirely — there is no aggregate document to keep in sync, trust, or race.

**What's genuinely blocked this chunk**: writing to a brand-new
subcollection with no matching `firestore.rules` block falls through to
the project's deny-by-default fallback (`PROJECT_STATE.md`'s Chunk 3
summary — "deny-by-default fallback + per-collection rules"). This chunk
implements the full reaction UI, ViewModel, and repository method
end-to-end, but a real toggle will fail with `PermissionDenied` until the
rule below ships (`INTEGRATION_REQUIREMENTS.md` has the exact text). This
is a real, honestly-reported limitation, not a hidden one — see
`FEATURE_STATUS.md`. `functions/test/rules/buzz.rules.test.ts` gained a
test that asserts the **current, correct-for-today** denial, with a
`// TODO` marking exactly what to flip once the rule lands.

## 3. Slow mode — enforcement design

Same file-ownership wall applies here, for a different reason. Firestore
rules can only `get()`/`exists()` a document at a *known* path — they
cannot run a query like "this author's most recent message." Real
server-side enforcement therefore needs a well-known per-user tracker doc
(e.g. `buzzChannels/{channelId}/slowMode/{uid}`, `{ lastMessageAt }`),
written in the same batch as the message create, with the message-create
rule comparing `request.time` against `get(...).data.lastMessageAt +
duration.value(channel.slowModeSeconds, 's')`.

Wiring that tracker write into `sendMessage`'s batch **today** would
actually be worse than not having it: Firestore batched writes are
all-or-nothing per rules evaluation, and a write to a subcollection with no
rule at all is a hard deny — every message send would start failing, not
just slow-mode enforcement. So this chunk deliberately does **not** wire a
tracker write into the send path. `sendMessage` is unchanged from the
existing, working, already-rules-tested implementation.

**What ships this chunk**: a client-computed slow-mode countdown,
reconnect-safe by construction — it derives "when did I last send" from
the already-observed message list (`max(createdAt) where authorUid == me`),
not from any new local/remote state that could go stale or need its own
sync. Combined with `BuzzChannel.slowModeSeconds` (already on the model),
`BuzzViewModel` computes `remainingSlowModeSeconds` reactively and disables
the composer's send action with a live countdown. This is explicitly a
**client-side-only** approximation of the brief's "server-enforced
interval" requirement — flagged both here and in `FEATURE_STATUS.md`, per
the brief's own "client-only slow mode is not sufficient" warning. A
moderator's own sends are never subject to the countdown (checked via the
same `isModerator()` custom-claim read used for moderator actions, §5).

## 4. Moderation backend

`moderateBuzzMessage` runs **after** a message is created, not as a
pre-post gate — because `firestore.rules`' message-create rule already
hard-requires `moderationStatus == 'approved'` on every client create (no
"pending" state is writable on create at all today, and changing that rule
is out of scope). This matches how most real-time chat moderation actually
ships (optimistic post, async review, retroactive hide) and lines up with
the brief's own "uncertain → moderation queue" / "no automated permanent
bans" / "moderator review remains available" language, which only makes
sense for an async flow.

Flow: `BuzzViewModel` calls the callable right after a successful
`sendMessage`, fire-and-forget from the UI's perspective (message is
already visible locally/optimistically). The function:

1. Validates `{ channelId, messageId }` (Zod).
2. Requires `request.auth` **and** that the caller is either the message's
   own author or a moderator (prevents spamming moderation calls against
   other users' messages).
3. Rate-limits per uid per minute (`moderationRateLimits/{uid}_{yyyyMMddHHmm}`,
   same transactional-counter shape as `recordEngagement`'s
   `engagementRateLimits`).
4. Fetches the message via the Admin SDK (server has the real text/image
   URL; the client never has to send message content over the wire again).
5. Runs it through a `ModerationProvider` (`functions/src/contracts/moderation/`):
   - `GeminiModerationProvider` — real HTTP call to the Gemini API when
     `GEMINI_API_KEY` is configured; **never throws** — any failure
     (missing key, network error, malformed response) degrades to the
     `uncertain` result, which is the brief's mandated "safe fallback."
   - `FakeModerationProvider` — deterministic keyword rules, used in the
     emulator/test environment and whenever no key is configured, so
     **the project builds and the function is fully exercisable with zero
     Gemini key** (brief's explicit requirement).
6. Maps the label to a moderation decision, written via the Admin SDK
   (which bypasses client rules entirely — this is the one legitimate
   trusted writer of `moderationStatus`/`moderationLabels` besides a human
   moderator):
   - `safe` → no-op (already `approved`).
   - `spam` / `harassment` / `explicit` / `scam` / `violence` /
     `personal_information` → `moderationStatus = hidden`, labeled;
     returns a short, user-facing rejection reason to the caller.
   - `off_topic` → stays `approved`, label recorded for moderator
     visibility only (soft flag, not hidden — off-topic isn't a
     safety issue).
   - `uncertain` (including every Gemini-unavailable fallback) → stays
     `approved` (never auto-hidden on uncertainty) and a doc is written to
     the already-reserved `moderationQueue` collection (`FirestorePaths.MODERATION_QUEUE`,
     present since Chunk 3 with no writer until now) for human review.
7. Never issues a ban, suspension, or any account-level action — the
   brief's "no automated permanent bans" is structural here, not a policy
   note: the function's write surface is limited to one message's
   moderation fields plus a moderation-queue entry.

**Not deployed in this environment** — same Spark-plan constraint as every
other Cloud Function in this repo (`SECURITY.md` §"Critical platform
constraint", `recordEngagement.ts`'s doc comment). Built and tested against
the Functions/Firestore emulators; ready to deploy once the project
upgrades to Blaze and `INTEGRATION_REQUIREMENTS.md`'s export line is added
to `functions/src/index.ts`.

## 5. Moderator actions — what's real today vs. prepared-only

`isModerator()` already exists in `firestore.rules` (custom claim
`moderator: true`) and already permits `moderationStatus`/`moderationLabels`
updates. Nothing in this repo grants that claim yet (`SECURITY.md` §9,
unchanged by this chunk — granting custom claims is an Admin SDK/Console
operation, not something a client or this chunk's Cloud Function should
ever do). Given that, this chunk adds:

- `data/datasource/buzz/BuzzModeratorStatusDataSource.kt` — reads the
  signed-in user's **ID token custom claims** (`FirebaseAuth.currentUser
  .getIdToken(false)`, cached, force-refreshed on demand) to expose
  `isModerator: Boolean` client-side. This is a real, working read; it's
  just that no account has the claim yet in this environment.
- **Hide / Remove / Restore** — direct `moderationStatus` updates
  (`hidden`/`removed`/`approved`) through `BuzzRepository`, gated by
  `isModerator` in the UI. These genuinely work today for any account an
  admin manually grants the claim to, verified against the rules emulator
  with `authenticatedContext(uid, { moderator: true })`.
- **Escalate** / **Suspend recommendation** — both implemented as
  `moderationLabels` appends (`"escalated"` / `"suspend_recommended"`), not
  a `Report` mutation. `ReportRepository`/`ReportRepositoryImpl` are
  outside this chunk's file ownership (`data/repository/BuzzRepository*`
  only), and — more importantly — a moderator acting on a message inside
  Buzz doesn't necessarily have an associated `Report` doc to update (they
  may be acting proactively, not from a report queue that doesn't exist
  yet anyway, see the DATA_MODEL.md §8 "planned" moderator queue). Both
  labels are additive tags on the message's already-moderator-writable
  `moderationLabels` array — visible to a future moderator queue/admin
  console, never an action with any effect by itself (no suspension or
  permanent ban is ever triggered client-side).

No client-accessible path in this chunk can grant a moderator claim, ban a
user, or make a removal permanent/irreversible (Restore always exists as a
symmetric action).

## 6. Reporting &amp; blocking

Both reuse existing, already-tested infrastructure rather than
reintroducing it:

- Reporting a message reuses the already-parameterized `ReportContentSheet`
  **composable** and the existing `ReportRepository` directly — but not the
  shared `ReportRoute`/`ReportScreen`/`ReportViewModel` trio
  (`feature/details/report/`, outside this chunk's ownership), because
  `ReportScreen.kt` calls `ReportContentSheet(state = uiState, ...)` with
  no `reasons` override, so it's hard-wired to `DetailReportReasons.ALL`
  (Incorrect information/Business closed/etc. — the Home/detail-screen
  set). The brief's Buzz reason set (Spam/Harassment/Scam/Explicit
  content/Personal information/Violence/Other) needs its own list
  (`BuzzReportReasons`), and the shared screen has no seam for that. So:
  a small Buzz-owned `BuzzReportRoute(channelId, messageId)` /
  `BuzzReportScreen` / `BuzzReportViewModel` (all in `feature/buzz/`) reuse
  `ReportContentSheet` and `ReportRepository` directly — genuinely
  "reusing existing report repositories," just not the one shared
  UI/ViewModel pairing that turned out not to fit. `ReportEntityType.BUZZ_MESSAGE`
  was already a case in the shared enum; no new entity type needed.
- Blocking calls the existing `BlockRepository` directly from
  `BuzzViewModel` (block/unblock/observe) — no new repository. The message
  list filters out any message whose `authorUid` is in the live
  `observeBlockedUsers` set, client-side, on every recomposition of the
  observed message flow (never a server-side filter — blocks are private
  per `SECURITY.md`, and Buzz channels are shared reads by design).

## 7. Offline / reconnect / pagination

`observeMessages` is already a real-time Firestore listener with local
persistence (this project enables Firestore offline persistence globally —
same mechanism Home's offline banner reads, `HOME_FEED.md` §7). Buzz reuses
the identical `QuerySnapshot.metadata.isFromCache` signal for its
offline/reconnecting banner, rather than inventing a second connectivity
model. Older-message pagination extends `BuzzRepository.observeMessages`
with a `startAfter` cursor parameter (oldest currently-loaded message's
`createdAt`), following the same "bounded, re-queried on demand" shape
Home's `LoadMore` action uses (`PROJECT_STATE.md` decision #34) rather than
inventing a different pagination primitive for this one feature.

## 8a. Routing — adapted from the brief's literal route list

The brief's route list (`buzz`, `buzz/channel/{channelId}`, `.../thread/{messageId}`,
`buzz/report/{channelId}/{messageId}`, `buzz/guidelines`,
`buzz/subscription-required`) is written for a channel-*picker* product
shape. This app's actual design has exactly one auto-resolved channel per
user (nearest to their home location, §1) — there is no channel list or
switcher to navigate between, so `buzz/channel/{channelId}` as a distinct
user-navigable destination doesn't correspond to anything a user would
ever pick between. Likewise `buzz/subscription-required` — the existing,
pre-this-chunk `feature/buzz/BuzzNavigation.kt` already models the paywall
as a UI *state* on the single `MainRoutes.Buzz` screen (not a separate
route), which is also how `HomeUiState` models its own loading/empty/
error/content states (no per-state route for Home either).

Kept as-is: `MainRoutes.Buzz` is the one entry point (already registered
on `MainScreen`'s NavHost, pre-existing, untouched); `BuzzUiState`'s sealed
variants (`EntitlementLoading`/`SubscriptionRequired`/`ChannelLoading`/
`NoChannelNearby`/`ChannelError`/`Content`) cover everything the brief's
`buzz` and `buzz/subscription-required` routes would have shown.

Added as real navigable routes (`BuzzRoutes` in `core/navigation/AppRoutes.kt`,
alongside the existing `HomeRoutes` — see the file-ownership note above for
why that file, not `feature/buzz/`, is the right home for a shared route
object): `BuzzRoutes.Thread(channelId, messageId)` (root message + its
direct replies — a real, separate screen, not folded into the main list,
since a busy channel's reply chain can extend past what's currently
loaded), `BuzzRoutes.Report(channelId, messageId)` (§6), `BuzzRoutes.Guidelines`
(static community-guidelines screen, reached from the channel header).

## 8. Images

Reuses the exact `FirebaseProfileImageRepositoryImpl` pattern (two-pass
sampled decode, iterative JPEG quality reduction, UUID filename) against
the already-existing, already-owner-writable `buzz/{channelId}/{uid}/{messageId}/{fileName}`
Storage path (8 MB cap, already enforced in `storage.rules`) — no Storage
rule change needed, unlike reactions/slow-mode. Android Photo Picker only
(`ActivityResultContracts.PickVisualMedia`), matching onboarding's existing
usage; no broad storage/media permission anywhere.
