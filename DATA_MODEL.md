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
aiUsage/{uid}/days/{yyyyMMdd}          — server-write, owner-read
moderationQueue/{itemId}               — server-only write, moderator read
analyticsDaily/{documentId}            — server-only write, admin read
adminAuditLogs/{logId}                 — server-only, admin read
feedback/{feedbackId}                  — owner create/read, admin read
dataExportRequests/{requestId}         — owner create/read, server processing
accountDeletionRequests/{requestId}    — owner create/read, server processing
```

## 2. Ownership, visibility, and who writes what

| Collection | Owner-scoped? | Publicly readable? | Client-writable fields | Server/admin-only fields |
|---|---|---|---|---|
| `users/{uid}` | Yes (uid) | No | displayName, photoUrl, onboardingComplete, email, lastActiveAt | roles, accountStatus, isBusinessOwner |
| `users/{uid}/private/profile` | Yes (uid) | No | everything (owner) | — |
| `publicProfiles/{uid}` | Yes (uid) | Any signed-in user | displayName, photoUrl, bio, approximateAreaLabel | supporterBadge |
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
3. Run one Firestore query per bound concurrently (`status == X && geohash >= start && geohash < end`).
4. Merge results across bounds, deduplicating by document ID (`GeoDistance.mergeUniqueById`).
5. Compute exact Haversine distance for each result; drop anything actually outside the radius (a geohash-range match is always a *superset* of the true answer — this step is mandatory, never optional).
6. Sort by distance ascending.

**Pagination limitation**: this fetches every matching document across the bounded cells and sorts in memory — there's no Firestore cursor over "distance from a point," since Firestore itself doesn't support that natively. Large-radius, high-density queries should narrow the radius or add filters (category, date range) rather than relying on this for deep pagination. Documented in `GeoQueryExecutor.kt`.

## 5. Denormalization

| Field | Authoritative source | Duplicated where | Sync method | Failure behavior |
|---|---|---|---|---|
| `geohash` | Computed from `geo` (GeoPoint) | Same document, sibling field | Written together at create/update time by the same client write | If ever out of sync, radius queries against the stale `geohash` silently miss/misplace the document — no reconciliation job exists yet; a future chunk should add one if this is ever hand-edited outside the normal write path |
| `PublicProfile.displayName`/`photoUrl` | `UserAccount.displayName`/`photoUrl` (conceptually) | Separate document, not automatically synced | None yet — each is written independently by its own owner-update call | If a user updates one but not the other, they can genuinely diverge; acceptable for this chunk since profile-edit UI doesn't exist yet, revisit when it does |
| `Business.name`/`city`/etc. copied onto `Event`/`Special` (`venueName`, `city`, `state`, etc.) | `Business` document | `Event`/`Special` documents at creation time | One-time copy at create, never re-synced | If the business's address changes later, already-created events/specials keep their original venue snapshot — this is intentional (an event's venue at the time it was created shouldn't retroactively change), not a bug |

No other duplication exists in this chunk's model — every other relationship is a plain reference (`businessId`, `ownerUid`, `eventId`) resolved via a lookup, not a copy.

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
| Active businesses within radius, filtered by status | `businesses`: status + geohash (+ category) | **Implemented** — `BusinessRepository.queryActiveBusinessesNear` (the 3-field `status+category+geohash` index also serves the simpler 2-field `status+geohash` shape as an index prefix) |
| Published events within radius | `events`: status + geohash (+ startAt) | **Implemented** — `EventRepository.queryPublishedEventsNear` |
| Published specials within radius | `specials`: status + geohash (+ expiresAt) | **Implemented** — `SpecialRepository.queryPublishedSpecialsNear` |
| Events by status + date, optionally by category/city/business/sponsored | `events`: 6 composite indexes (status+startAt, status+category+startAt, status+city+startAt, status+geohash+startAt, businessId+status+startAt, sponsored+status+startAt) | **Planned** — these support Home/Explore's upcoming-events-sorted-by-date query shapes; the Kotlin repository method for "list upcoming events sorted by date" isn't built yet (out of scope for this foundational chunk), but the indexes are added now per this chunk's explicit brief |
| Specials by status + expiry, optionally by city/business | `specials`: 3 additional composite indexes | **Planned**, same rationale |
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
