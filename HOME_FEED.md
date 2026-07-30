# LocalBuzz — Home Discovery Feed (Chunk 5)

This document covers the Home discovery feed built in Chunk 5: screen
structure, the geo-query strategy, timezone rules, ranking formula,
sponsored-content policy, pagination strategy, offline behavior, index
requirements, analytics events, and known limitations. See `APP_SPEC.md`
§4.1 for the original product spec this implements, `DATA_MODEL.md` for the
underlying collection shapes, and `SECURITY.md` for the authorization model.

---

## 1. Screen structure

Single primary `LazyColumn` (`feature/home/HomeScreen.kt`), top to bottom:

```text
Top app bar (wordmark, tappable location label, notifications icon)
Location + radius summary row (source description, "Within N miles", Change)
Offline/stale banner (only when offlineState != ONLINE_FRESH)
Category chip row
Recommended Near You     (horizontal rail, mixed events/specials/businesses)
Happening Soon           (horizontal rail, events only, next 5 days)
This Weekend             (horizontal rail, events only)
Nearby Specials          (horizontal rail, specials only)
New Local Businesses     (horizontal rail, businesses only)
"Last updated <time>" footer
```

Horizontal `LazyRow`s live *inside* single `item {}` blocks of the outer
`LazyColumn` — there is exactly one scrolling container per axis, never a
scrollable nested inside another scrollable of the same axis.

Each of the five sections is independently one of `SectionUiState.{Loading,
Content, Empty, Error}` (`feature/home/model/SectionUiState.kt`) — one
section's failure never blanks another (`HomeViewModel.singleSourceSectionState`).

Category chips (`Events`/`Specials`) don't hide Today/Weekend/Specials
outright, but they do change which sections are relevant:

| Chip | Recommended mix | Today/Weekend | Specials | New Businesses |
|---|---|---|---|---|
| All / a category (Food, Music, ...) | events + specials + businesses | shown | shown | shown |
| Events | events only | shown (already events-only) | hidden | hidden |
| Specials | specials only | hidden | shown (already specials-only) | hidden |

A real category chip (Food/Music/Family/Sports/Outdoors/Community) filters
events server-side by `EventCategory` and businesses server-side by a
best-effort string match on `Business.category` (see §9). `Special` has no
category field, so category chips never filter Nearby Specials.

"See all" (`HomeRoutes.SeeAll`) and card taps (now the real
`EventDetailRoute`/`SpecialDetailRoute`/`BusinessDetailRoute`, replacing this
chunk's original `HomeRoutes.DetailShell` placeholder — see `DETAIL_SCREENS.md`
§2) are registered on the *same* `NavHost` as `MainRoutes.Home`
(`feature/home/HomeNavigation.kt`), so `HomeSeeAllScreen` can fetch the
already-running `HomeViewModel` via
`navController.getBackStackEntry(MainRoutes.Home)` instead of re-querying.

## 2. Query strategy

One concurrent, one-shot fetch per collection per refresh
(`LoadHomeFeedUseCase`) — never a real-time listener on events/specials/
businesses (only saved-item state uses a listener, since that's small and
genuinely needs to stay live). Each fetch:

1. `EventRepository.queryPublishedEventsNear(center, radius, category?, limit)`
2. `SpecialRepository.queryPublishedSpecialsNear(center, radius, limit)`
3. `BusinessRepository.queryActiveBusinessesNear(center, radius, category?, limit)`

All three return `DomainResult<NearbyQueryPage<T>>` — a page of
`NearbyMatch<T>` (item + exact distance) plus `isFromCache` (see §7). Each
collection's result is independent, so one query failing doesn't fail the
others (`HomeFeedBundle`).

From the single events fetch, `HomeViewModel.applyBundle` derives *both*
Today and Weekend in memory (date-range filtering, see §4) — it does not
re-query Firestore per section. Similarly, Nearby Specials filters the one
specials fetch down to `startsAt <= now && expiresAt > now`, and New Local
Businesses filters the one businesses fetch down to `createdAt` within the
last 60 days. This is why status/category are pushed server-side (cheap,
selective) while date-window filtering happens client-side over an
already-small, already-geo-bounded batch (see §9 for why).

## 3. Radius algorithm (geohash + exact distance)

Unchanged from Chunk 3's design (`core/location/Geohash.kt`,
`GeoDistance.kt`), extended in Chunk 5 to also return distance and a
cache flag:

1. Validate center coordinates and radius.
2. `Geohash.queryBounds()` — up to 9 `[start, end)` prefix ranges covering
   the 3×3 geohash-cell neighborhood around the center.
3. Run one Firestore query per bound concurrently, each with
   `status == X [&& category == Y]`, `geohash` in `[start, end)`, and
   `.limit(limit)` (`GeoQueryExecutor.queryWithinRadius`).
4. Merge results across bounds, deduplicating by document ID.
5. Compute exact Haversine distance for every result; drop anything the
   geohash bound falsely included (a geohash-range match is always a
   superset of the true answer — this step is mandatory).
6. Sort by distance ascending, truncate to `limit`.

Every bound query is capped with `.limit(limit)`, so a single call never
scans a whole collection — see §6 for why this still isn't a "real" cursor.

## 4. Timezone rules

`domain/time/HomeDateRanges.kt` — pure, `Clock`-injected, `java.time`-only.

- **Happening Soon** = `[start-of-today, end-of-day 4 days from now]` (a
  rolling 5-day window, today inclusive) in the *active discovery location's*
  timezone (`HomeUiState.activeTimezoneId`, resolved from the selected
  `LocationSelection.timezone`, falling back to the device zone only if
  that's missing). `HomeDateRanges.next5DaysRange`.
- **This Weekend** = **Friday 17:00 through Sunday 23:59:59**, in the same
  zone. If "now" is a Saturday or Sunday, the range is the *already-started*
  current weekend (last Friday), not next week's; Monday–Friday resolves to
  the upcoming (or today's, if today is Friday) weekend.
- **Per-event zone**: each event's *own* `timezone` field wins over the
  active-location zone when present and parseable
  (`HomeDateRanges.zoneForEvent`) — a location-wide "today" can still
  include an event whose organizer recorded a different IANA zone.
- **Missing `endAt`**: treated as lasting through the end of the event's own
  local start day (no explicit "all-day" flag exists in the domain model —
  a documented simplification, not a claim the event is still happening at
  11:59 PM).
- **Overnight events / DST**: both fall out naturally from a plain interval-
  overlap check (`HomeDateRanges.overlaps`) built entirely on
  `ZonedDateTime`/`Instant` — no manual hour arithmetic that could drift
  across a spring-forward/fall-back transition. Unit-tested directly,
  including a real DST-crossing weekend (`HomeDateRangesTest`).

## 5. Ranking formula

`feature/home/ranking/HomeFeedRanker.kt` — deterministic, no randomness,
never reads a protected field (DOB, gender):

```text
score = 0.30 * distanceScore        (1.0 at center, 0.0 at the search radius)
      + 0.25 * timeRelevanceScore   (1.0 within 24h "until", decays to 0.5 by
                                      one week out, floors at 0.25 beyond that;
                                      0.5 neutral when there's no start time —
                                      businesses. Specials reuse this same
                                      curve against `expiresAt`: expiring soon
                                      is exactly as urgency-relevant as
                                      starting soon.)
      + 0.20 * interestMatchScore   (1.0 if the item's category maps onto one
                                      of the user's selected PrivateProfile
                                      interests, else 0.0)
      + 0.10 * verificationScore    (1.0 if business/admin/source-verified)
      + 0.10 * popularityScore      (raw popularityScore / 100, clamped)
      + 0.05 * freshnessScore       (businesses only today: 1.0 brand new,
                                      linearly down to 0.0 at 60 days old;
                                      0.5 neutral where freshness doesn't apply)
```

`RankHomeContentUseCase` (the "RankHomeContent" use case) partitions
candidates into organic/sponsored, ranks each pool independently by the
formula above, then applies §6's placement policy. Ranking never gives
sponsored items a scoring boost — placement is the only sponsored-specific
step, and it's separate and transparent.

## 6. Sponsored-content policy

- Every sponsored card carries a visible **"Sponsored"** label
  (`SponsoredLabel`) — never disguised.
- `SponsoredPlacementPolicy.place`: inserts **at most one sponsored item
  after every 6 organic items**, walking the sponsored pool in ranked order
  and never repeating an item within one placement call. If organic
  content exists, sponsored never displaces it — every organic item
  survives, sponsored ones are only ever inserted between them. If there is
  **no organic content at all** (a sparsely-covered area), eligible
  sponsored items are still shown on their own — "must not displace all
  organic results" means sponsored can't crowd out organic content that
  exists, not that it must be hidden when organic content doesn't.
- **Pro users never see sponsored content** — `RankHomeContentUseCase`
  passes `isSponsoredEligible = !isProActive`, read from
  `core.billing.EntitlementRepository` (the existing no-op-until-RevenueCat
  interface — this chunk adds no client-side Pro override).
- Sponsored candidates still pass through the exact same status/radius/
  category query filters as organic content — there is no separate,
  looser sponsored query path.
- Impressions vs. opens: `sponsored_impression`/`sponsored_opened` are
  reserved analytics event names (§10); wiring an actual impression
  tracker (visibility-based, not just "rendered once") is listed under
  Known limitations (§11).

## 7. Offline and stale-data behavior

`GeoQueryExecutor.GeoQueryPage.isFromCache` propagates up through
`NearbyQueryPage.isFromCache` from each collection's Firestore
`QuerySnapshot.metadata.isFromCache` (true if *any* of the up-to-9 bounded
queries was answered from Firestore's local persistence cache). Combined
with whether previous section content already exists
(`HomeViewModel.applyBundle`'s `hadDataBefore`), the offline state is:

```text
!anySuccess && hadDataBefore   -> OFFLINE_CACHED   (keep showing old content)
!anySuccess && !hadDataBefore  -> OFFLINE_NO_CACHE  (nothing to show, explain + retry)
anyFromCache                   -> OFFLINE_CACHED
anySuccess && stale            -> STALE             (> 6h since last successful refresh)
otherwise                      -> ONLINE_FRESH
```

`ONLINE_REFRESHING` is set transiently the instant a refresh begins,
*unless* the prior state was already one of the two offline states (so a
retry from offline doesn't flash "online" before the result is known).
The stale threshold (6 hours) is a `private companion` constant in
`HomeViewModel` today — "configurable" in the sense that it's one named
constant, not yet wired to Remote Config (see §11).

Refreshing never clears existing section content before new content
arrives — `applyBundle` only ever *replaces* a section's state with a
`Content`/`Empty` on success; on failure it keeps whatever `Content` was
already displayed and only shows `Error` if there was nothing to fall back
on.

## 8. Pagination strategy

There is **no persistent cursor** across a merged, distance-sorted result
set — Firestore has no notion of "distance" to build a cursor around, and a
per-geohash-bound `startAfter` cursor can't be composed into one coherent
page boundary once bounds are interleaved by distance
(`GeoQueryExecutor`'s doc comment).

Instead:

- Each refresh fetches up to `NearbyQueryDefaults.DEFAULT_LIMIT` (60) items
  per collection, geohash-bounded (never a full collection scan).
- `HomeViewModel` keeps the *entire* ranked/filtered result for each section
  in memory (`HomeFeedCache`, not persisted, cleared on the next refresh)
  and exposes only `displayLimits[section]` (initially 10) items to the UI.
- `HomeUiAction.LoadMore(section)` increases that section's display limit
  by 10 and re-slices the same in-memory list — **no network call**, so
  there's no "duplicate concurrent load request" class of bug to guard
  against (there's nothing async to race).
- `SectionUiState.Content.hasMore` is `true` only while the in-memory list
  is longer than the current display limit; once the 60-item fetch cap
  itself is exhausted, `HomeSeeAllRoute` shows "That's everything nearby —
  try increasing your radius" rather than pretending more data exists.
- Any location, radius, or category change triggers a full `refresh()`,
  which resets every section's display limit back to 10 and re-fetches all
  three collections from scratch.

`HomeSeeAllRoute` (`feature/home/HomeSeeAllScreen.kt`) reuses this same
cache by sharing the `HomeViewModel` instance (scoped to the
`MainRoutes.Home` back-stack entry) rather than a separate paginated
network path.

## 9. Known limitations

- **Business category matching is best-effort.** `Business.category` is a
  free-form string (no enforced enum yet, per `DATA_MODEL.md`) — a category
  chip filters businesses by an exact (case-sensitive) match against the
  chip's backend ID (`food`, `live_music`, ...). Businesses that don't use
  this exact vocabulary won't match a category chip until Chunk 8 (Business
  management) defines a real taxonomy.
- **Specials have no category field at all** — category chips never filter
  Nearby Specials, and specials never contribute to a category chip's
  "interest match" ranking component.
- **Date/recency filtering happens in memory, not in the Firestore query.**
  Firestore can't combine a second range filter (`startAt`/`expiresAt`/
  `createdAt`) with the geohash range filter in one query, so Today/
  Weekend/active-specials/new-businesses filtering all happen after the
  geohash-bounded, status-filtered fetch — bounded by the 60-item fetch cap
  per collection, not a full scan, but a very dense single cell could in
  theory push a real Today/Weekend event past that cap. Acceptable for this
  chunk's scope; revisit if it becomes a real problem.
- **"New on LocalBuzz" business special/event counts are not computed.**
  `BusinessCard`'s `activeEventsCount`/`activeSpecialsCount` are always
  `null` (hidden) — computing them would mean an extra query per business
  card, which isn't justified yet.
- **Special → business name/verification join is best-effort.** `Special`
  has no embedded business name; `FeedItem.SpecialItem.businessName`/
  `isBusinessVerified` are populated only when that special's `businessId`
  also appears in the *same refresh's* nearby-businesses batch (falls back
  to "Local business" text otherwise).
- **The stale-data threshold is a compile-time constant**, not yet wired to
  Remote Config.
- **`RetrySection` re-runs the entire bundle fetch**, not just the failed
  collection — all three are already fetched concurrently in one call, so a
  narrower per-collection retry path wasn't justified yet.
- **Sponsored impression tracking is not wired up** — `sponsored_impression`
  is a reserved analytics event name; nothing calls it yet (would need a
  scroll-visibility observer, not just "was composed").
- **Compose instrumented tests for Home are written but unexecuted** in
  this environment — see `PROJECT_STATE.md`'s pre-existing
  `compileDebugAndroidTestKotlin` AAPT resource-linking gap (unrelated to
  this chunk, blocks every instrumented test file, not just Home's).

## 10. Analytics events

Logged through `core.firebase.AnalyticsLogger` (never throws, no-op if
Firebase isn't configured) — never with exact coordinates, DOB, gender, or
raw Firestore document contents:

| Event | When | Params |
|---|---|---|
| `home_refreshed` | User-initiated pull-to-refresh completes | — |
| `home_location_changed` | A new active discovery location is applied | — |
| `home_radius_changed` | Radius changed (preset or custom) | — |
| `home_category_selected` | A category chip is selected | `category` (chip ID) |
| `content_card_opened` | A card is tapped | `content_type` (event/special/business) |
| `content_saved` | A save succeeds | `content_type` |
| `content_shared` | Share is tapped (fires alongside the Sharesheet intent) | `content_type` |
| `directions_opened` | Directions is tapped (fires alongside the map intent) | `content_type` |

`sponsored_impression`/`sponsored_opened` are reserved names (see §11);
`home_viewed`/`feed_section_viewed` are reserved for a future
scroll-visibility pass, not yet wired to a specific trigger this chunk.

## 11. Index requirements

See `DATA_MODEL.md` §8 for the full index list. This chunk's queries need:

| Collection | Query shape | Index |
|---|---|---|
| `events` | `status ==`, `geohash` range | `status+geohash+startAt` (existing — prefix match) |
| `events` | `status ==`, `category ==`, `geohash` range | `status+category+geohash+startAt` (existing — prefix match) |
| `specials` | `status ==`, `geohash` range | `status+geohash+expiresAt` (existing — prefix match) |
| `businesses` | `status ==`, `geohash` range | `status+geohash` (**added this chunk** — see below) |
| `businesses` | `status ==`, `category ==`, `geohash` range | `status+category+geohash` (existing — prefix match) |

**The `businesses` `status+geohash` index was missing** — the existing
`status+category+geohash` index does *not* serve a query that filters on
`status` and `geohash` but skips `category` (Firestore composite indexes
only serve a query whose required fields form a literal *prefix* of the
index; skipping a middle field doesn't work, only omitting a *trailing*
field does). Every unfiltered ("All" chip) nearby-business query — which
is exactly what "New Local Businesses" and the default Recommended mix use
— needed this added. This was a latent gap since Chunk 3 (the query shape
already existed in `BusinessRepositoryImpl` before this chunk; nothing had
exercised it against a real index-checking environment yet).
