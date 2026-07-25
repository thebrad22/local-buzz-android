# Buzz — Integration Requirements

Everything in this file is a change **outside** this chunk's file ownership
(`feature/buzz/`, `domain/usecase/buzz/`, `data/repository/BuzzRepository*`,
`data/datasource/buzz/`, `functions/src/functions|services|contracts/moderation/`,
`app/src/main/res/values/strings_buzz.xml`, `BUZZ.md`) — none of it has been
applied by this chunk. See `BUZZ.md` for the full reasoning behind each item.

## 1. Navigation registration

Already done, no action needed — `feature/buzz/BuzzNavigation.kt`'s
`buzzScreen(navController)` was already registered on `MainScreen`'s
NavHost by an earlier chunk (`import com.localbuzz.app.feature.buzz.buzzScreen`
+ the `buzzScreen(navController)` call inside the shared `NavHost {}` block).
This chunk only *extended* `buzzScreen()` in place with three new
`composable<BuzzRoutes.*>` entries (`Thread`, `Report`, `Guidelines`) — no
`MainScreen.kt`/`MainNavigation.kt` edit was needed or made.

`core/navigation/AppRoutes.kt` gained a new `BuzzRoutes` object (`Thread`,
`Report`, `Guidelines`) — this file is not on the chunk brief's forbidden
list (only "root NavHost or root navigation graph" — `MainNavigation.kt`/
`MainScreen.kt` — are), and the existing `HomeRoutes` object is the
established precedent for a per-feature route object living there. Flagging
this edit for visibility since it's the one place this chunk touched a file
outside its literal directory-prefix ownership list, alongside the
`domain/model/`/`data/mapper/BuzzMapper.kt` edits (see `BUZZ.md`'s
file-ownership note at the top).

## 2. Subscription route hookup

Already wired — `onNavigateToSubscription` in `BuzzRoute` calls
`navController.navigate(SubscriptionRoute)`, the same pre-existing
`SubscriptionRoute` destination Home/Account already use. No change needed.

## 3. Required entitlement checks

None outstanding. `BuzzViewModel` depends only on the existing
`core.billing.EntitlementRepository` (currently the Chunk 1 no-op — always
reports non-Pro, `BillingConfigurationState.NOT_CONFIGURED`), exactly as
instructed ("default unconfigured users to non-Pro… never a release Pro
bypass"). Once RevenueCat billing lands in a future chunk and starts
backing `core.billing.EntitlementRepository` for real (per that interface's
own doc comment), Buzz's Pro gate starts working with **zero Buzz code
changes** — this was the whole point of depending on that seam.

## 4. Required Firestore rule changes

Two additive rule blocks, neither of which exists today. Current
`firestore.rules` already has full `buzzChannels`/`buzzChannels/{id}/messages`
coverage (see `BUZZ.md` §0) — these are new sibling `match` blocks only.

### 4a. Reactions (`BUZZ.md` §2) — blocks the entire reactions feature until applied

```javascript
match /buzzChannels/{channelId}/messages/{messageId}/reactions/{uid} {
  allow read: if isActiveAccount();
  allow create: if isActiveAccount() &&
    uid == request.auth.uid &&
    request.resource.data.emoji in ['👍', '❤️', '😂', '😮', '😢', '🎉'] &&
    request.resource.data.keys().hasOnly(['emoji', 'createdAt']);
  allow delete: if isActiveAccount() && uid == request.auth.uid;
  allow update: if false; // re-reacting is a delete+create in this design, never a partial update
}
```

Verified today (this chunk) that writes to this path are correctly denied
by the current deny-by-default fallback — see the two
`TODO(reactions rule)`-labeled tests added to
`functions/test/rules/buzz.rules.test.ts`. **Post-merge action**: flip
those two `assertFails` calls to `assertSucceeds` (the self-reaction case;
the impersonation case should keep failing) once this rule ships, and
re-run `npm run test:rules`.

### 4b. Slow-mode tracker (`BUZZ.md` §3) — required for server-enforced slow mode; today's client countdown is an approximation only

```javascript
match /buzzChannels/{channelId}/slowMode/{uid} {
  allow read: if isOwnerPath(uid);
  allow write: if isOwnerPath(uid);
}
```

...and the message-create rule's existing block needs one additional
clause (shown as a diff against the current rule text):

```diff
 allow create: if isActiveAccount() &&
   request.resource.data.authorUid == request.auth.uid &&
   request.resource.data.moderationStatus == 'approved' &&
   request.resource.data.reactionCounts.size() == 0 &&
+  (get(/databases/$(database)/documents/buzzChannels/$(channelId)).data.slowModeSeconds == 0 ||
+    isModerator() ||
+    !exists(/databases/$(database)/documents/buzzChannels/$(channelId)/slowMode/$(request.auth.uid)) ||
+    request.time > get(/databases/$(database)/documents/buzzChannels/$(channelId)/slowMode/$(request.auth.uid)).data.lastMessageAt +
+      duration.value(get(/databases/$(database)/documents/buzzChannels/$(channelId)).data.slowModeSeconds, 's')) &&
   (request.resource.data.get('text', null) == null || isValidString(request.resource.data.text, 1, 1000)) &&
   (request.resource.data.get('replyToMessageId', null) == null || exists(...));
```

**Also required once this lands**: `BuzzRepositoryImpl.sendMessageWithOptionalImage`
needs to become a `WriteBatch` that also sets
`buzzChannels/{channelId}/slowMode/{uid}` to `{ lastMessageAt: FieldValue.serverTimestamp() }`
in the same batch as the message create — deliberately **not** done by
this chunk, since wiring that batch write today (with no matching rule)
would make the whole batch — including the message itself — fail closed,
breaking message sending entirely (`BUZZ.md` §3 explains why). This is
Buzz-owned code (`data/repository/BuzzRepository*`), so a follow-up Buzz
chunk/session should make this specific change once the rule above ships,
not this integration doc's owner.

One test (`TODO(slow-mode rule)` in `functions/test/rules/buzz.rules.test.ts`)
documents the current, correct-for-today denial the same way.

## 5. Required Storage rule changes

None. Buzz images already have full coverage —
`buzz/{channelId}/{uid}/{messageId}/{fileName}` (owner-writable, 8 MB cap,
image-type-restricted) existed before this chunk and needed no changes.

## 6. Required indexes

`firestore.indexes.json` has no `buzzChannels` composite index for
`status + geo` (or `status + geohash`), which `BuzzRepositoryImpl.findNearestChannels`
needs for `GeoQueryExecutor.queryWithinRadius` to run efficiently at any
real scale. It works today without one (Firestore doesn't hard-require a
composite index for a single-field-range-plus-equality query at small
data volumes in the emulator, and this chunk's own testing never hit an
index-required error), but this is exactly the same category of gap
Chunk 5 hit and fixed for `businesses` — flagging it now rather than
waiting for it to surface as a production `FAILED_PRECONDITION` once real
channel data volume grows:

```json
{
  "collectionGroup": "buzzChannels",
  "queryScope": "COLLECTION",
  "fields": [
    { "fieldPath": "status", "order": "ASCENDING" },
    { "fieldPath": "geohash", "order": "ASCENDING" }
  ]
}
```

The existing `messages` COLLECTION_GROUP index
(`moderationStatus + createdAt`, already present) is unrelated to this
chunk and unchanged — see `BUZZ.md` §0 for the doc-drift note (DATA_MODEL.md
§8 calls it "planned," but it already exists).

## 7. Required moderation Function exports

`functions/src/functions/moderation/moderateBuzzMessage.ts` exports
`moderateBuzzMessage` (the callable) and `geminiApiKeySecret` (a
`defineSecret("GEMINI_API_KEY")` reference) — neither is exported from
`functions/src/index.ts` (explicit brief instruction: "Do not add it to
`functions/src/index.ts`"). Required one-line addition:

```typescript
export { moderateBuzzMessage } from "./functions/moderation/moderateBuzzMessage";
```

Until this ships, `BuzzRepositoryImpl.requestModerationCheck` calls
`getHttpsCallable("moderateBuzzMessage")` against a function that doesn't
exist in the deployed/emulated Functions set — every call fails with
`DomainError.BackendUnavailable`/`NOT_FOUND`, handled as a silent non-fatal
no-op by `BuzzViewModel` (matching every other unconfigured-backend call
site in this codebase). Messages stay visible/approved; nothing breaks,
but no real moderation happens until this export lands **and** the project
upgrades off the Spark plan (Cloud Functions can't deploy at all today —
`SECURITY.md`'s "Critical platform constraint").

## 8. Gemini secret requirements

`GEMINI_API_KEY` — a Firebase Secret Manager secret (`defineSecret`, not a
plain environment variable — see `moderateBuzzMessage.ts`). Required only
for real Gemini-backed moderation; the function runs correctly with **zero
key configured** by falling back to `FakeModerationProvider` under the
emulator (`environment.isEmulator`) and to `GeminiModerationProvider`'s
own safe-uncertain fallback in any other environment where the secret is
unset (verified in `functions/test/moderationProviders.test.ts`). Set via:

```bash
firebase functions:secrets:set GEMINI_API_KEY
```

No other secret is needed for this chunk.

## 9. Remote Config values

None required. Every Buzz-side tunable this chunk introduced
(`BuzzChannel.slowModeSeconds`/`minimumAccountAgeHours`, the approved
reaction set, `BuzzMessage.MAX_TEXT_LENGTH`/`EDIT_WINDOW_MINUTES`) is
already either a per-channel Firestore field (admin-settable per channel,
no app-wide Remote Config needed) or a compile-time constant matching
`firestore.rules`' own hard-coded bounds — introducing Remote Config for
values that must already match a hard-coded rule constant would just add
a second place they could drift out of sync.

## 10. Notification dependencies

Not implemented this chunk. `PrivateProfile.notificationPreferences.buzzReplies`
already exists as a per-user toggle (Chunk 4), but nothing in this repo
sends FCM notifications for Buzz activity yet (no Buzz-specific Cloud
Function triggers on new messages/replies/reactions). A future chunk
needs: a Firestore-triggered Function (`onDocumentCreated` on
`buzzChannels/{channelId}/messages/{messageId}`) that resolves the reply
target's author, checks their `buzzReplies` preference and block list
(**never notify a user who's blocked the sender** — brief's explicit
requirement, already structurally possible since `blocks/{uid}/blockedUsers`
is queryable), and sends via the existing `messaging` export in
`config/firebaseAdmin.ts`. Out of scope for this chunk (no
`functions/src/functions/notifications/` file was touched — that
directory's `.gitkeep` is unchanged).

## 11. Admin dependencies

- **Moderator custom claims**: nothing in this repo grants the
  `moderator: true` custom claim to any account (`SECURITY.md` §9,
  unchanged by this chunk). Setting it is an Admin SDK/Firebase Console
  operation performed manually today. `data/datasource/buzz/BuzzModeratorStatusDataSource.kt`
  reads real ID token claims — it will correctly reflect `true` the moment
  an admin sets the claim on an account, no app code changes needed.
- **BuzzChannel creation**: still admin-only (`firestore.rules`:
  `allow write: if isAdmin()` on `buzzChannels/{channelId}`), unchanged.
  This chunk never adds a client channel-creation path. New channels are
  created via the Admin SDK/Console/a future admin tool, not by this app.
- **Moderation queue review UI**: `moderateBuzzMessage` writes uncertain
  results to `moderationQueue` (a collection reserved since Chunk 3 with
  no writer until now) — there is still no UI anywhere in this app to
  *read* that queue. A moderator today would need to inspect it directly
  in the Firebase Console. Building that queue UI is out of this chunk's
  scope (the brief only asks for message-level Hide/Remove/Restore/
  Escalate/Recommend-suspension actions reachable from a message's own
  overflow menu, which this chunk implements in full).

## 12. Exact post-merge tests

Run these again after applying §4's rule changes and §7's export, in this
order:

```bash
cd functions
npm run lint                                # expect: 0 problems
npm run build                                # expect: success
npm test                                     # expect: all passing (moderationProviders.test.ts + healthCheck.test.ts)
npm run test:rules                           # expect: all passing, INCLUDING the two
                                              #   flipped TODO(reactions rule) tests and the
                                              #   flipped TODO(slow-mode rule) test in
                                              #   test/rules/buzz.rules.test.ts (update them
                                              #   from assertFails to assertSucceeds first —
                                              #   they will fail otherwise, correctly, since
                                              #   they'd still be asserting the pre-integration
                                              #   behavior)

cd ..
./gradlew test lint assembleDebug            # expect: BUILD SUCCESSFUL, 0 lint errors,
                                              #   no new warnings beyond this chunk's baseline
                                              #   (see feature/buzz/FEATURE_STATUS.md)
```

Then, once §4b's rule/index/batch-write change lands (a larger follow-up,
not a single-file post-merge check): re-verify slow mode is actually
server-enforced by attempting two rapid sends as a non-moderator against
the real rules emulator and confirming the second is denied — today's
`BuzzViewModelTest`'s slow-mode coverage only exercises the client-side
countdown math (see `FEATURE_STATUS.md`'s known limitations).
