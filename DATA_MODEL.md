# LocalBuzz — Data Model

The complete Firestore data model introduced in Chunk 3. This is the
narrative companion to the actual source of truth, which lives in code:

- **Field definitions**: `app/src/main/java/com/localbuzz/app/domain/model/*.kt`
  (Kotlin domain models — the authoritative field list per entity)
- **Security rules**: `firestore.rules` / `storage.rules`
- **Composite indexes**: `firestore.indexes.json`

This document explains the *shape* and *why*, not a field-by-field
duplicate of the Kotlin source (which would drift out of sync with it).

---

## 1. Collection tree

```text
users/{uid}
  private/profile
  savedItems/{savedItemId}
publicProfiles/{uid}
businesses/{businessId}
businessVerificationRequests/{requestId}
events/{eventId}
specials/{specialId}
buzzChannels/{channelId}
  messages/{messageId}
trips/{tripId}
  items/{itemId}
entitlements/{uid}
reports/{reportId}
blocks/{uid}/blockedUsers/{blockedUid}
notifications/{uid}/items/{notificationId}
fcmTokens/{uid}/tokens/{tokenId}
appConfig/{documentId}
externalSearchCache/{cacheId}          — server-only
externalBusinessSearchCache/{cacheId}  — server-only (BUSINESS_DISCOVERY.md)
aiUsage/{uid}/days/{yyyyMMdd}          — server-write, owner-read
moderationQueue/{itemId}               — server-only write, moderator read
analyticsDaily/{entityType}_{entityId}_{yyyyMMdd}   — server-only write, admin read
                                        (Chunk 6: `recordEngagement` is the sole writer)
analyticsDedup/{idempotencyKey}        — server-only (deny-by-default fallback;
                                        Chunk 6, `recordEngagement`'s per-hour
                                        detail_view dedup)
engagementRateLimits/{uid}_{yyyyMMddHHmm} — server-only (deny-by-default fallback;
                                        Chunk 6, `recordEngagement`'s 60/min rate limit)
adminAuditLogs/{logId}                 — server-only, admin read
feedback/{feedbackId}                  — owner create/read, admin read
dataExportRequests/{requestId}         — owner create/read, server processing
accountDeletionRequests/{requestId}    — owner create/read, server processing
```

## 2. Ownership, visibility, and who writes what

| Collection | Owner-scoped? | Publicly readable? | Client-writable fields | Server/admin-only fields |
|---|---|---|---|---|
| `users/{uid}` | Yes (uid) | No | displayName, photoUrl, onboardingComplete, email, lastActiveAt (update only — see Chunk 4 note below) | roles, accountStatus, isBusinessOwner, **document creation** |
| `users/{uid}/private/profile` | Yes (uid) | No | everything (owner) | — |
| `publicProfiles/{uid}` | Yes (uid) | Any signed-in user | displayName, photoUrl, bio, approximateAreaLabel (update only) | supporterBadge, **document creation** |
| `businesses/{businessId}` | Owner/managers | Active businesses only | profile fields (name, description, contact, hours, images...) | verificationStatus, verificationMethod, managerUids, status→suspended |
| `businessVerificationRequests/{requestId}` | Requester (create/read) | No | create fields only | status transitions, reviewerUid, reviewReason |
| `events/{eventId}` | Owner/managing business | Published only | most profile fields | sourceType/sourceUrl/sourceName/sourceConfidence, verificationStatus, sponsored, popularityScore |
| `specials/{specialId}` | Owner/managing business | Published only | most profile fields | sponsored, popularityScore |
| `users/{uid}/savedItems/{id}` | Yes (uid) | No | entityType, entityId | — |
| `buzzChannels/{channelId}` | No (shared) | Signed-in users (active/read_only) | — | everything (admin/server) |
| `buzzChannels/{id}/messages/{id}` | Author (own message) | Signed-in, active-account users | text (edit window), soft-delete | moderationStatus, moderationLabels, reactionCounts |
| `trips/{tripId}` | Yes (ownerUid) | No | everything (owner) | — |
| `trips/{id}/items/{id}` | Via parent trip owner | No | everything except verificationStatus | verificationStatus |
| `entitlements/{uid}` | Yes (read-only) | No | — | everything (RevenueCat webhook mirror) |
| `reports/{reportId}` | Reporter (create/read) | No | create fields only | status, assignedModeratorUid, resolution |
| `blocks/{uid}/blockedUsers/{id}` | Yes (uid) | No | createdAt (create-only) | — |
| `notifications/{uid}/items/{id}` | Yes (uid) | No | readAt only | everything else (server-created) |
| `fcmTokens/{uid}/tokens/{id}` | Yes (uid) | No | everything (owner) | — |
| `appConfig/{documentId}` | No | Only if `isPublic: true` | — | everything |
| `externalSearchCache`, `moderationQueue`, `analyticsDaily`, `adminAuditLogs` | No | No (moderator/admin only where noted) | — | everything |
| `feedback/{id}`, `dataExportRequests/{id}`, `accountDeletionRequests/{id}` | Yes (uid) create/read | No | create fields only | processing/status fields |

## 3. Timestamp and date conventions

- **Precise moments** (`createdAt`, `updatedAt`, `startAt`, `expiresAt`, etc.) use Firestore `Timestamp`, always written with `FieldValue.serverTimestamp()` on the server-controlled fields (`createdAt`/`updatedAt`) — never a client-supplied clock value.
- **Date-only fields** (`Trip.startDate`/`endDate`, `TripItem.date`) use an ISO local date string (`yyyy-MM-dd`, mapped to/from `java.time.LocalDate` in Kotlin) — no time-of-day, no timezone, matching "a trip day" being a calendar concept, not an instant.
- **Timezone identifiers** (`America/Denver`, etc.) are stored as plain IANA strings alongside geo-tagged entities, used to render local event/business times correctly regardless of the viewer's own timezone.
- Every document has an integer `schemaVersion` (currently `1` everywhere) — see §7.

## 4. Geolocation model

Every geo-tagged document stores a Firestore `GeoPoint` (`geo`, or `homeGeo`/`destinationGeo`/`center` depending on entity) as the source of truth, plus a sibling `geohash` string field for radius-query bounding (see `core/location/Geohash.kt`). The Kotlin domain layer never sees a raw `GeoPoint` — mappers convert to/from `GeoLocation(latitude, longitude)`, keeping `domain/` Firebase-agnostic.

Radius queries (`BusinessRepository.queryActiveBusinessesNear`, `EventRepository.queryPublishedEventsNear`, `SpecialRepository.queryPublishedSpecialsNear`) follow this flow (`GeoQueryExecutor.kt`):

1. Validate center coordinates and radius.
2. `Geohash.queryBounds()` returns up to 9 `[start, end)` prefix ranges covering the 3×3 geohash-cell neighborhood around the center (see that file's doc comment for why this is a neighbor-cell approach rather than GeoFire's bit-merged ranges — simpler, still correct, just not range-count-optimal).
3. Run one Firestore query per bound concurrently, each capped with `.limit(limit)` (`status == X [&& category == Y] && geohash >= start && geohash < end`).
4. Merge results across bounds, deduplicating by document ID (`GeoDistance.mergeUniqueById`).
5. Compute exact Haversine distance for each result; drop anything actually outside the radius (a geohash-range match is always a *superset* of the true answer — this step is mandatory, never optional).
6. Sort by distance ascending, truncate to `limit`.

Each repository method returns `DomainResult<NearbyQueryPage<T>>` (Chunk 5,
`domain/model/NearbyMatch.kt`) — a list of `NearbyMatch<T>` (the entity plus
its exact distance in miles) and `isFromCache` (true if any bounded query
was answered from Firestore's local persistence cache rather than the live
server, used by Home's offline/stale banner — see `HOME_FEED.md` §7).

**Pagination strategy** (Chunk 5, see `HOME_FEED.md` §8 for the full
writeup): each bounded query is capped with `.limit`, so a call never scans
a whole collection — but there is still no persistent cursor over "distance
from a point," since Firestore itself doesn't support that natively and a
per-bound cursor can't be composed into one coherent page boundary once
results from different bounds are interleaved by distance. Callers needing
"load more" re-fetch with a larger `limit` (a fresh bounded re-fetch, not an
incremental cursor) or — as Home does — keep the already-fetched batch in
memory and reveal more of it locally.

## 5. Denormalization

| Field | Authoritative source | Duplicated where | Sync method | Failure behavior |
|---|---|---|---|---|
| `geohash` | Computed from `geo` (GeoPoint) | Same document, sibling field | Written together at create/update time by the same client write | If ever out of sync, radius queries against the stale `geohash` silently miss/misplace the document — no reconciliation job exists yet; a future chunk should add one if this is ever hand-edited outside the normal write path |
| `PublicProfile.displayName`/`photoUrl` | `UserAccount.displayName`/`photoUrl` (conceptually) | Separate document, not automatically synced | None yet — each is written independently by its own owner-update call | If a user updates one but not the other, they can genuinely diverge; acceptable for this chunk since profile-edit UI doesn't exist yet, revisit when it does |
| `Business.name`/`city`/etc. copied onto `Event`/`Special` (`venueName`, `city`, `state`, etc.) | `Business` document | `Event`/`Special` documents at creation time | One-time copy at create, never re-synced | If the business's address changes later, already-created events/specials keep their original venue snapshot — this is intentional (an event's venue at the time it was created shouldn't retroactively change), not a bug |

No other duplication exists in this chunk's model — every other relationship is a plain reference (`businessId`, `ownerUid`, `eventId`) resolved via a lookup, not a copy.

### 5.1 Business discovery: `sourceType` and the `unclaimed` status (`BUSINESS_DISCOVERY.md`)

`Business.sourceType` (`user_registered` / `external_discovered`) records
how a `businesses/{businessId}` document came to exist. Every document
created through the normal registration wizard is `user_registered`; the
`discoverExternalBusinesses` Cloud Function (Admin SDK only, not yet
exported/deployed — see `BUSINESS_DISCOVERY.md`) writes `external_discovered`
documents for real local businesses it finds via a grounded web search but
that haven't registered with the app.

A discovered document starts life with `status: "unclaimed"` (a new
`BusinessStatus` value, publicly readable alongside `active`) and
`ownerUid: ""` — the empty string is the documented sentinel for "no owner
yet" (`Business.kt`'s own doc comment explains why `ownerUid` stays a
non-nullable `String` rather than becoming `String?`). `firestore.rules`
gained one narrow `update` branch letting any signed-in user transition
such a document to `ownerUid = themselves, status = "draft"` (the same
state a document is in mid-registration) — this is the **claim** flow, and
it deliberately never touches `sourceType`, since claiming transfers
ownership, not provenance. `BusinessRepository.claimBusiness()` performs
this as a plain client-side Firestore transaction.

`BusinessRepository.queryActiveBusinessesNear` — the query Home/Explore's
"Recommended near you" already calls — was widened from `status ==
'active'` to `status in ['active', 'unclaimed']`, so a discovered business
surfaces in the exact same feed as any self-registered one, badged
"Unclaimed" in the UI. No ranking changes were needed: an unclaimed
business is simply never `BusinessVerificationStatus.VERIFIED`, so it
scores like any other unverified listing.

## 6. Server-controlled fields (never client-writable)

Enforced in `firestore.rules` via `affectedKeysOnly([...])` allowlists that simply never include these fields for non-admin callers:

- **Roles/authorization**: `UserAccount.roles`, `.accountStatus`, `.isBusinessOwner`; all custom claims (`admin`, `moderator`) — claims are never client-settable at all, by construction (Firebase Auth custom claims can only be set via the Admin SDK).
- **Verification**: `Business.verificationStatus`/`.verificationMethod`, `Event.verificationStatus`, `BusinessVerificationRequest.status`/`.reviewerUid`/`.reviewReason`, `TripItem.verificationStatus`.
- **Trust/ranking**: `Event.sponsored`/`.popularityScore`, `Special.sponsored`/`.popularityScore`.
- **External-source provenance**: `Event.sourceType`/`.sourceUrl`/`.sourceName`/`.sourceRetrievedAt`/`.sourceConfidence`.
- **Moderation**: `BuzzMessage.moderationStatus`/`.moderationLabels`, `Report.status`/`.assignedModeratorUid`/`.resolution`.
- **Entitlements**: the entire `entitlements/{uid}` document (RevenueCat webhook → Cloud Function mirror only).
- **Public supporter badge**: `PublicProfile.supporterBadge`.
- **Processing state**: `DataExportRequestDoc.status`/`.downloadUrl`/`.completedAt`, `AccountDeletionRequestDoc.status`/`.processedAt`.

## 7. Status enums (per entity)

All stored as lowercase strings; every Kotlin enum includes an `UNKNOWN` fallback so an unrecognized value never crashes a read (`fromValue()` defaults to `UNKNOWN` instead of throwing):

- `AccountStatus`: active, suspended, disabled, deletion_pending, deleted
- `UserRole`: user, business_owner, business_manager, moderator, admin
- `BusinessVerificationStatus`: unverified, pending, verified, rejected, suspended
- `BusinessStatus`: draft, active, inactive, suspended, deleted
- `BusinessVerificationRequestStatus`: pending, approved, rejected, cancelled
- `EventCategory`: food, live_music, nightlife, sports, family, outdoors, arts_culture, shopping, community, festival, wellness, travel, other
- `CostType`: free, fixed, range, unknown
- `SourceType`: business, admin, external, user_submitted
- `EventVerificationStatus`: business_verified, admin_verified, source_backed, unverified, rejected
- `EventStatus`: draft, published, cancelled, expired, unpublished, removed
- `SpecialStatus`: draft, published, expired, unpublished, removed
- `SavedItemEntityType`: event, special, business
- `BuzzChannelStatus`: active, read_only, archived, suspended
- `ModerationStatus`: pending, approved, rejected, hidden, removed
- `TripStatus`: active, completed, archived, deleted
- `TripPace`: relaxed, balanced, packed
- `TransportMode`: walking, driving, transit, mixed
- `TripItemType`: local_event, external_event, custom, meal, travel, lodging
- `ReportEntityType`: event, special, business, buzz_message, user
- `ReportStatus`: pending, in_review, resolved, dismissed — a first-pass working set (not given explicit values in the original spec); moderator tooling in a later chunk may extend this.
- `FcmPlatform`: android, ios, web

## 8. Query patterns and index mapping

See `firestore.indexes.json` for the actual index definitions. Mapping:

| Query | Index | Status |
|---|---|---|
| Active businesses within radius, filtered by status only (no category chip) | `businesses`: status + geohash | **Implemented** (Chunk 5) — `BusinessRepository.queryActiveBusinessesNear`. Added in Chunk 5: the existing 3-field `status+category+geohash` index does **not** serve this 2-field shape — a composite index only serves a query whose filtered fields form a literal *prefix* of the index, and this query skips the middle field (`category`), which isn't the same as omitting a trailing one. This was a latent gap since Chunk 3 (the query shape existed in code; nothing exercised it against a real index-checking environment until Home's Chunk 5 queries did) — corrected in `firestore.indexes.json`, see `HOME_FEED.md` §11. |
| Active businesses within radius, filtered by status + category chip | `businesses`: status + category + geohash | **Implemented** — `BusinessRepository.queryActiveBusinessesNear` with a category filter (Home's category chips, `HOME_FEED.md`) |
| Published events within radius, optionally by category chip | `events`: status + geohash (+ startAt); status + category + geohash (+ startAt) | **Implemented** (Chunk 5) — `EventRepository.queryPublishedEventsNear`. Today/Weekend date-window filtering happens in memory over this same fetch, not as a further Firestore filter — see `HOME_FEED.md` §2/§9 for why. |
| Published specials within radius | `specials`: status + geohash (+ expiresAt) | **Implemented** — `SpecialRepository.queryPublishedSpecialsNear`. Active-window (`startsAt`/`expiresAt`) filtering happens in memory, same reasoning as events. |
| Events by status + date, optionally by city/business/sponsored | `events`: status+startAt, status+city+startAt, businessId+status+startAt, sponsored+status+startAt | **Planned** — Explore's upcoming-events-sorted-by-date query shapes; not built yet |
| Specials by status + expiry, optionally by city/business | `specials`: 2 additional composite indexes | **Planned**, same rationale |
| Businesses by status+city+name, ownerUid+status, managerUids+status | `businesses`: 3 additional composite indexes | **Planned** — "My Businesses" list and directory browsing |
| Buzz messages: moderator queue across all channels | `messages` (COLLECTION_GROUP): moderationStatus + createdAt | **Planned** — no moderator UI exists yet |
| Trips: owner's trips sorted by date | `trips`: ownerUid+startDate, ownerUid+status+startDate | **Planned** — Trips list screen |
| Notifications: unread sorted by date | `items` (notifications subcollection): readAt+createdAt | **Planned** — notification center "unread" filter |

Single-field filters/orders (`orderBy("createdAt")` alone, `whereEqualTo("ownerUid", uid)` alone, etc.) don't need a composite index — Firestore indexes every field individually by default. Only *combinations* of equality + range/orderBy on different fields need an explicit entry, which is why the list above is shorter than "every field the app ever queries."

## 9. Migration strategy

- Every document carries `schemaVersion` (starts at `1` everywhere in this chunk).
- Repositories may tolerate reading an older `schemaVersion` only when the shape is actually compatible (nothing to demonstrate yet — every document is v1).
- Real migrations run through `scripts/migrate-firestore.ts` (Admin SDK, or a dedicated Cloud Function for large collections) — never through a client, and never automatically. The script requires an explicit `--project <id>` flag and `--confirm` flag; missing either aborts before touching data. See that file's header for the migration-registration shape.
- The app never runs a migration at startup, and no migration is registered yet (nothing has changed schema since v1).

## 10. Storage path conventions

See `storage.rules` for the enforced rules; paths:

```text
users/{uid}/profile/{fileName}
businesses/{businessId}/logo/{fileName}
businesses/{businessId}/cover/{fileName}
businesses/{businessId}/events/{eventId}/{fileName}
businesses/{businessId}/specials/{specialId}/{fileName}
businesses/{businessId}/verification/{requestId}/{fileName}
buzz/{channelId}/{uid}/{messageId}/{fileName}
exports/{uid}/{requestId}/{fileName}
```

`{fileName}` is always a backend/UUID-generated name, never the original
user-supplied filename (avoids leaking local filesystem info and prevents
collisions) — enforced at the upload-call-site convention, not by Storage
rules themselves (rules can't inspect a filename's provenance).

**Size/type limits** (enforced in `storage.rules`):

| Path | Who writes | Who reads | Type | Max size |
|---|---|---|---|---|
| `users/{uid}/profile/` | Owner | Any signed-in user | image/jpeg,png,webp,heic | 5 MB |
| `businesses/{id}/logo/`, `/cover/`, `/events/{id}/`, `/specials/{id}/` | **Admin only (see below)** | Any signed-in user | image/jpeg,png,webp,heic | 10 MB |
| `businesses/{id}/verification/{id}/` | **Admin only (see below)** | Admin only | application/pdf, image/jpeg,png | 15 MB |
| `buzz/{channel}/{uid}/{msg}/` | Message author (own uid segment) | Any signed-in user | image/jpeg,png,webp,heic | 8 MB |
| `exports/{uid}/{id}/` | Server only | Owner only | — | — |

**Known limitation — business-asset write authorization**: the original
design used Storage's cross-service `firestore.get()`/`firestore.exists()`
to verify business ownership/management directly from `storage.rules`
(exact syntax matching Firebase's own documented example:
`firestore.get(/databases/(default)/documents/businesses/$(businessId))`).
This was implemented and then tested against the real Firestore + Storage
emulators — it consistently failed at runtime ("Null value error") despite
correct syntax (see PROJECT_STATE.md for the exact reproduction). Per this
chunk's own guidance ("where Storage rules cannot safely verify Firestore
ownership... without excessive complexity, use... documented conservative
restrictions"), business-asset writes are **admin-only** for now. Real
owner/manager uploads need a trusted Cloud Function (verifying ownership
server-side via the Admin SDK, then either writing the file itself or
issuing a signed upload URL) — not yet built, since no upload UI exists
this chunk either. Revisit the cross-service approach if a future Firebase
CLI/emulator release fixes the underlying behavior.

## 11. Repository scope (what's foundational vs. deferred)

Per this chunk's brief ("implement enough foundational methods... do not
implement every future complex method"), every repository provides: create
where the client legitimately creates data, a typed get/observe for reading,
and — for the three geo-tagged public-content collections — a radius query.
Deliberately **not** built this chunk: paginated list queries beyond the
radius-query case, business-owner analytics reads, moderator queues, Gemini/
AI usage tracking consumption, and any Storage upload flow (no feature
screens exist yet to drive one). These arrive with the chunks that build the
screens that need them.

## 12. Chunk 4 changes — trusted provisioning, onboarding completion, profile images

- **`users/{uid}` and `publicProfiles/{uid}` creation is client-side,
  validated by rules.** Account/public-profile documents are created by
  `UserRepositoryImpl.provisionUserIfMissing`, invoked by the Android app
  immediately after email registration succeeds and after every Google
  sign-in (idempotent — safe to call when the documents already exist).
  Both collections' `firestore.rules` `create` rule pins every privileged
  field to its only safe value. Update rules are unchanged. This was
  originally a trusted `provisionUserProfile` Cloud Function callable
  (`create: if false` in rules) — reverted to a validated client-side
  create since this project runs on the Spark plan (no Cloud Functions).
  See `AUTH_SETUP.md` and `SECURITY.md` §1.1, and
  `functions/src/functions/provisionUserProfile.ts` (kept, unused, for a
  future Blaze upgrade).
- **Onboarding completion is one client-side Firestore transaction**
  (`UserRepository.completeOnboarding`, `UserRepositoryImpl.kt`), not a new
  Cloud Function — a transaction (not just a batch) so it can read
  `users/{uid}/private/profile` first and only include create-only fields
  (`schemaVersion`, `createdAt`) the first time that document is written,
  never re-stamping `createdAt` on a retry. Touches three documents
  atomically: `private/profile` (upsert), `publicProfiles/{uid}` (update),
  `users/{uid}.onboardingComplete = true` (update, last). Safe to retry —
  re-running with the same input re-applies the same field values rather
  than duplicating anything.
- **Profile images** (`users/{uid}/profile/{uuid}.jpg`) — no rules change
  needed; that Storage path was already owner-writable from Chunk 3.
  `FirebaseProfileImageRepositoryImpl` compresses to JPEG client-side before
  upload (two-pass sampled decode + iterative quality reduction to stay
  under the existing 5 MB cap), which also strips EXIF metadata as a side
  effect of re-encoding through `Bitmap.compress`.

## 13. Chunk 6 changes — readable cancelled/expired content, reports create-rule fix, engagement analytics

- **`events`/`specials` read rules widened** so saved items stay reachable
  after they're no longer active, rather than becoming a permission error:
  `events` now accepts `status in ['published', 'cancelled', 'expired']`
  (was `status == 'published'` only); `specials` now accepts
  `status in ['published', 'expired']`. `draft`/`unpublished`/`removed`
  remain owner/manager/admin-only, unchanged. Of the three strategies this
  file previously flagged (keep-readable, a trusted callable, or a
  duplicated snapshot on `SavedItem`), this chunk chose keep-readable — the
  project can't deploy a callable on its current Spark plan, and a
  duplicated snapshot means keeping fields in sync for a case two loosened
  read gates already solve. **Businesses are explicitly excluded** —
  suspended/inactive/deleted businesses stay unreadable, per `APP_SPEC.md`'s
  ban on showing suspended/deleted business content publicly; a saved
  business that's later suspended surfaces as unavailable to the client
  instead. See `DETAIL_SCREENS.md` §10.
- **`reports/{reportId}`'s `create` rule now pins `assignedModeratorUid`/
  `resolution` to `null`** — found while writing this chunk's rules tests,
  not by review: the previous rule checked `reporterUid`/`status`/
  `entityType`/`reason` but never restricted those two fields, so nothing
  stopped a reporter from pre-filling their own report as already-triaged.
  A `details` field (nullable, ≤2000 chars) was also added to the create
  payload.
- **`analyticsDaily` gains a real writer**: `recordEngagement`
  (`functions/src/functions/analytics/recordEngagement.ts`) is the sole
  writer of `analyticsDaily/{entityType}_{entityId}_{yyyyMMdd}` — the
  collection existed in this schema since Chunk 3 as a server-only-write
  placeholder; Chunk 6 is the first chunk to actually populate it, via one
  `FieldValue.increment(1)` per action-type counter (no UID list, no
  per-event log). Two new server-only collections back it:
  `analyticsDedup/{idempotencyKey}` (per-hour `detail_view` dedup) and
  `engagementRateLimits/{uid}_{yyyyMMddHHmm}` (60 calls/minute per uid) —
  neither has an explicit `firestore.rules` match block, so both fall
  through to the deny-by-default fallback, which is correct since only the
  trusted Function (Admin SDK, bypasses rules entirely) ever touches them.
  **Not deployed in this environment** — see `ENGAGEMENT_ANALYTICS.md` §3
  for why (Spark-plan Cloud Functions constraint, same as
  `provisionUserProfile`).
- No new Firestore indexes were needed this chunk — Business detail's
  content-tab queries and Event/Special's similar-content queries all reuse
  composite indexes already present since Chunk 3/5.
