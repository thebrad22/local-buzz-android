# LocalBuzz — Engagement Analytics (Chunk 6)

Two entirely separate systems, never conflated:

| | Client Analytics events | Protected engagement aggregates |
|---|---|---|
| Written by | Android app directly, `core.firebase.AnalyticsLogger` | `recordEngagement` Cloud Function only |
| Backend | Firebase Analytics (Google) | `analyticsDaily/{entityType}_{entityId}_{yyyyMMdd}` (Firestore, admin-read-only) |
| Purpose | Product usage analysis | Future business-owner dashboards (`APP_SPEC.md` §4.5) |
| Client can write aggregates? | N/A (Firebase Analytics is the client SDK's own pipe) | **No** — `firestore.rules`: `allow write: if false` |

## 1. Client Analytics events

Unchanged mechanism from Chunk 5 (`core.firebase.AnalyticsLogger`, no-op
safe if Firebase isn't configured). New events this chunk:

| Event | When |
|---|---|
| `event_detail_viewed` | Event detail screen composes with a loaded event |
| `special_detail_viewed` | Special detail screen composes with a loaded special |
| `business_detail_viewed` | Business detail screen composes with a loaded business |
| `content_saved` | Save succeeds on any detail screen (`content_type` param) |
| `content_card_opened` | Similar-content / business-content-list item tapped |
| `report_submitted` | Not yet logged as a client event — see `recordEngagement`'s own `report_submitted` action below, which covers it |

Parameters are the same coarse, privacy-safe set Chunk 5 established: entity
type, category, verification type, sponsored boolean, coarse distance
bucket where relevant. Never: exact address, exact coordinates, user email,
user name, full title text, coupon code, phone number, free-text report
details.

## 2. Protected engagement aggregates

`recordEngagement` (`functions/src/functions/analytics/recordEngagement.ts`)
is the **only** writer of `analyticsDaily`. The Android client calls it via
`EngagementRepository`/`EngagementRepositoryImpl` (`FirebaseFunctions`
callable — the first real consumer of the `FirebaseFunctions` Hilt binding
that's existed, unused, since Chunk 2).

### 2.1 Action vocabulary

`domain.model.EngagementActionType` — wire values match the callable's Zod
schema exactly:

```text
detail_view, save, unsave, share, directions, calendar_open, ticket_open,
source_open, offer_open, coupon_copy, phone_open, website_open,
social_open, report_submitted
```

### 2.2 Request shape

```text
entityType: "event" | "special" | "business"
entityId: string
actionType: (one of the 14 values above)
businessId?: string       (the owning business, when known)
idempotencyKey?: string   (see §2.4)
```

### 2.3 Aggregate document

`analyticsDaily/{entityType}_{entityId}_{yyyyMMdd}` (UTC calendar day) —
full shape in `functions/src/types/backendCollections.ts`'s
`AnalyticsDailyDoc`: `entityType`, `entityId`, `businessId`, `date`, one
integer counter per action type (`detailViews`, `saves`, `unsaves`,
`shares`, `directions`, `calendarOpens`, `ticketOpens`, `sourceOpens`,
`offerOpens`, `couponCopies`, `phoneOpens`, `websiteOpens`, `socialOpens`,
`reports`), `updatedAt`. **No UID list, no per-event log** — every write is
a `FieldValue.increment(1)` against one field of one per-day document.

### 2.4 Idempotency and deduplication

When `idempotencyKey` is provided (Android sends one for `detail_view`
impressions: `detailview_{uid}_{entityType}_{entityId}_{yyyyMMddHH}` — a
per-hour bucket, so reopening the same screen within the hour doesn't
double-count), the handler checks `analyticsDedup/{idempotencyKey}` inside
the same transaction as the aggregate increment: if the dedup doc already
exists, the aggregate is **not** incremented a second time, and the
response reports `recorded: false` (not an error — the accompanying
user-visible action already happened once, this just prevents a second
silent counter bump).

### 2.5 Rate limiting

`engagementRateLimits/{uid}_{yyyyMMddHHmm}` — a per-uid, per-minute counter
document, capped at 60 calls/minute, checked and incremented inside the
same transaction. Exceeding it throws `resource-exhausted`
(`RecordEngagementRateLimitError`) — a basic, server-side backstop; real
abuse prevention (e.g. App Check + Firebase's own callable rate-limiting
config) is a documented future step, not claimed as complete here.

### 2.6 Validation

Zod (`functions/package.json` — the first real dependency on it in this
project; every prior callable did manual sanitization, per
`provisionUserProfile.ts`). Invalid `entityType`/`actionType`/oversized
strings all reject with `invalid-argument` before any Firestore read.
Entity existence is verified with a real `.get()` against the
`events`/`specials`/`businesses` collection before any aggregate write —
`not-found` for anything that doesn't resolve.

### 2.7 Authentication and App Check

`request.auth` is required for every call (`unauthenticated` otherwise) —
even `detail_view` impressions, since LocalBuzz has no anonymous/guest auth
mode (`PROJECT_STATE.md` decision #5). `enforceAppCheck: environment.enforceAppCheck`
matches `provisionUserProfile`'s existing pattern — never enforced under the
emulator, configurable via `ENFORCE_APP_CHECK` in a real deployment.

## 3. Not deployed in this environment

**This project runs on the Firebase Spark plan, which cannot host Cloud
Functions at all** — the same constraint documented for
`provisionUserProfile.ts` (`SECURITY.md` §1.1). `recordEngagement` is
written, linted, built, and tested against the real Firestore emulator
(`functions/test/rules/recordEngagement.test.ts`) exactly like every other
Function in this repo, but is not deployed. In production today, Android's
`EngagementRepositoryImpl.recordEngagement` calls fail (network/`UNAVAILABLE`)
— every call site treats this as fire-and-forget and non-fatal (never
blocks the user-visible Save/Share/Directions/etc. action it accompanies),
so this is a silent no-op in practice until the project upgrades to Blaze
and this function is actually deployed.

## 4. Business-dashboard future use

`analyticsDaily` is explicitly **not** used for billing or financial
accounting (`APP_SPEC.md`) — it's a coarse, privacy-safe engagement signal
only. A future chunk building `APP_SPEC.md` §4.5's "Basic analytics cards
(views, saves, clicks-to-directions per event/special, last 30 days)" reads
directly from this collection, filtered by `businessId` — the schema
already carries that field for exactly this purpose. No business-owner-
facing read UI exists yet; `firestore.rules` currently gates all reads to
`isAdmin()` only (the doc comment on `AnalyticsDailyDoc` flags
business-owner read as "arrives later").
