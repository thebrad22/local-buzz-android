# Gemini Event Discovery — design writeup (Chunk E)

Trip-scoped, source-backed external event discovery: search setup, phased
loading, results, filters, and detail screens on Android; a trusted
`discoverExternalEvents` Cloud Function on the backend that grounds a
search, extracts structured candidates with Gemini, validates every fact
server-side, caches, and enforces a daily per-user quota. Never fabricates
an event — every candidate traces back to a real HTTP(S) source URL, and a
failed/empty search returns an honest empty state rather than invented
data (`APP_SPEC.md` §6.5).

## 1. Layering

```text
functions/src/contracts/eventDiscovery/eventDiscoveryContracts.ts
  — Zod schemas + TS types: request, raw (untrusted) extraction shape,
    validated candidate shape, provider interfaces, cache/quota interfaces
functions/src/services/eventDiscovery/
  candidateValidation.ts        — pure factuality/dedup/rejection logic (no I/O)
  geminiGroundedSearchProvider.ts / geminiExtractionProvider.ts  — production
  fakeEventDiscoveryProviders.ts     — deterministic, used under the emulator
  disabledEventDiscoveryProviders.ts — selected when no Gemini key is configured
  eventDiscoveryCache.ts         — externalSearchCache/{queryHash}
  eventDiscoveryQuota.ts         — aiUsage/{uid}/days/{yyyyMMdd}
functions/src/functions/gemini/discoverExternalEvents.ts — the callable
functions/test/eventDiscovery/  — unit tests (pure) + handler tests (real Firestore emulator)

domain/usecase/trips/discovery/
  EventDiscoveryContracts.kt     — Android mirror of the backend contract
  GeminiExternalEventDiscoveryService.kt — adapter into Trips Core's simpler,
    already-wired ExternalEventDiscoveryService interface (see §7)
data/repository/ExternalEventDiscoveryRepository(.kt/Impl.kt)
data/datasource/eventdiscovery/EventDiscoveryFunctionsMapper.kt — wire-shape mapping
feature/trips/discovery/
  TripEventDiscoveryRoutes.kt / TripEventDiscoveryNavigation.kt
  TripEventDiscoveryViewModel.kt / TripEventDiscoveryUiState.kt
  TripEventDiscoverySearchScreen.kt / FiltersScreen.kt / ResultsScreen.kt / DetailScreen.kt
  component/DiscoveredEventCard.kt
  CategoryDisplay.kt
```

## 2. Backend flow

Exactly the brief's own numbered flow, in `discoverExternalEventsHandler`:

1. `request.auth` required by the `onCall` wrapper (unauthenticated → `HttpsError("unauthenticated")`).
2. `enforceAppCheck: environment.enforceAppCheck` (never enforced under the emulator — matches every other callable in this repo).
3. Zod validation (`DiscoverExternalEventsRequestSchema`).
4. Load `trips/{tripId}` via the Admin SDK.
5. `trip.ownerUid !== uid` → `permission-denied`.
6. **Never trusts client-provided dates/destination**: the request's `startDate`/`endDate` must fall within the trip's own `startDate`/`endDate`, and — when the trip has a resolved `destinationGeo` — the request's destination must be within 100 miles of it. Either check failing is an `invalid-argument` "mismatch" error, not a silent auto-correction.
7. Resolves free-vs-Pro quota from `entitlements/{uid}.activeEntitlements` (never a client-asserted tier).
8. Computes a normalized query hash (destination/dates/filters only — deliberately excludes `tripId`, so two different trips searching the same destination/dates/filters share one cache entry).
9. Checks `externalSearchCache/{queryHash}` — a hit returns immediately, **without consuming quota** (the point of caching).
10. On a miss, checks quota (`aiUsage/{uid}/days/{yyyyMMdd}`) and consumes one unit atomically inside a transaction.
11. Calls the grounded-search provider (`GroundedEventSearchProvider`).
12. Passes the grounded result to the extraction provider (`EventExtractionProvider`) — a **separate** Gemini call, never the same request as the search step.
13. `candidateValidation.validateExtractedCandidates` enforces every factuality rule (§3) and dedupes.
14. Caches the validated candidates (even an empty list, so a genuinely-empty search doesn't re-run the expensive search for the TTL window).
15. Returns normalized results + quota metadata, paginated (`cacheCursor`/`nextCacheCursor`, 10 per page).

## 3. Factuality rules (`candidateValidation.ts`)

| Rule | Enforcement |
|---|---|
| Must have a source URL | Missing/empty `sourceUrl` → rejected |
| Only `http`/`https` | Any other scheme (incl. `javascript:`) → rejected |
| No invented date | Missing/unparseable `startAt` → rejected |
| Date must overlap the trip range | Outside `[startDate, endDate]` → rejected |
| Cancelled/stale events rejected | `cancelled === true` → rejected |
| Coordinates must be geographically reasonable | >150 miles from the request destination (when both lat/lng present) → rejected; absent coordinates are never guessed |
| Duplicates removed | Normalized `title + day + venue` composite key |
| Low-confidence results labeled, not rejected | `confidence < 0.4` → `verificationStatus = low_confidence`, still returned |
| Never "business verified" | `verificationStatus` is only ever `source_confirmed` / `partial_information` / `low_confidence` — never any of `EventVerificationStatus`'s business/admin-verified values |
| Free-only/family-friendly/category filters | Re-checked server-side, never just trusted from the model's own output |

## 4. Provider architecture

`GroundedEventSearchProvider`/`EventExtractionProvider` are two separate
interfaces for two separate Gemini calls (grounded search, then structured
extraction from the grounded text) — matching the brief's own two-step
flow even though both are backed by the same model today. Three
implementations each, selected in `discoverExternalEvents.ts`'s
`resolveProviders()`:

- **Disabled** (no `GEMINI_API_KEY` secret, production) — returns
  `null`/`[]` immediately, never attempts a network call. This is what
  makes the callable's `service_not_configured` response honest.
- **Fake** (emulator) — deterministic canned grounded text + two candidate
  events, scoped to the request's own destination/dates so tests can rely
  on stable output. A `noeventsfound` substring in the destination label
  simulates a genuine empty search. **The project builds and every non-Gemini-specific test passes with zero Gemini key configured**, per the brief's explicit requirement.
- **Gemini** (production, secret present) — plain `fetch` against the REST
  `generateContent` endpoint (no new SDK dependency — `functions/package.json`
  is outside this chunk's file ownership anyway). The search call enables
  the built-in Google Search grounding tool; the extraction call is a
  second, plain structured-JSON request over the grounded text only.

## 5. Cache and quota

- `externalSearchCache/{queryHash}` — `ExternalSearchCacheDoc` shape
  already existed in `types/backendCollections.ts`/`firestore.rules`
  (server-only) since an earlier chunk; this is its first real reader/writer.
  6-hour TTL. `queryHash` = SHA-256 of the normalized destination/dates/filters.
- `aiUsage/{uid}/days/{yyyyMMdd}` — likewise pre-existing, first real
  reader/writer here. Free: 5/day, Pro: 25/day (the brief's stated
  defaults) — both constants live in exactly one file
  (`eventDiscoveryQuota.ts`), not scattered. Pro is any non-empty
  `entitlements/{uid}.activeEntitlements`.
  **Bug found by actually running the tests**: the day-key doc ID must be
  the no-dash `yyyyMMdd` form (matching `DATA_MODEL.md`'s literal path and
  `recordEngagement.ts`'s own precedent) — an earlier version used a
  dashed `yyyy-MM-dd` key, which silently wrote to the wrong document
  (quota appeared to never reset, and a test cleanup helper that assumed
  the correct no-dash key never actually found anything to delete). Fixed
  in `eventDiscoveryQuota.ts`.

## 6. Android

`domain/usecase/trips/discovery/EventDiscoveryContracts.kt` mirrors the
backend contract field-for-field. `feature/trips/discovery/` is a
self-contained flow (Setup → Results → Filters/Detail as siblings) sharing
one `TripEventDiscoveryViewModel` instance across all four routes, scoped
to the Setup route's own back-stack entry — the same pattern
`HomeSeeAllScreen` uses to reuse `HomeViewModel` (`PROJECT_STATE.md`
decision #39).

- **Setup screen**: destination/dates/timezone (read-only, sourced from
  the trip — see §8 for why this sidesteps the "confirm a conflicting
  search" requirement rather than building a full override-and-confirm
  flow), category chips, free-only/family-friendly toggles, radius chips,
  quota display, backend-availability messaging, Search.
- **Loading**: phased (`Checking cached results` → `Searching trusted
  sources` → `Structuring event details` → `Validating results`) — an
  honest, elapsed-time-driven sequence, not a fabricated percentage (the
  callable is one atomic RPC, not a streaming API, so there's no real
  intermediate progress to report; the phase job is cancelled the instant
  a real response arrives).
- **Results**: one `DiscoveredEventCard` per candidate — title, date/time,
  venue, address, category, cost, source name + "Information from source"
  badge, Verify Details, Save to Trip, and either "Date confirmed by
  source" or an uncertainty warning (never a raw confidence score).
- **Detail**: everything the brief lists (description, source, retrieval
  date, original URL via `SafeUrl`/`ExternalIntents.launchWebsite`,
  organizer, venue, date/time, timezone, price, address, verification
  wording, missing-field labeling, Save to Trip) — never exposes raw model
  output or prompts.
- **Save to Trip**: `TripRepository.createTripItem(type = EXTERNAL_EVENT,
  sourceType = EXTERNAL, ...)` — the client never sets
  `verificationStatus` itself (server-pinned to `UNVERIFIED` regardless,
  per `TripGeminiContracts.kt`'s existing contract). Duplicate-save
  prevention checks both this session's own saves and the trip's existing
  items by `sourceUrl` (a real, persisted guard, not just an in-memory one).

## 7. `GeminiExternalEventDiscoveryService` — closing Trips Core's own gap

Trips Core's `feature/trips/INTEGRATION_REQUIREMENTS.md` §8 explicitly asked
a future Gemini chunk to replace `NotConfiguredExternalEventDiscoveryService`
with a real `ExternalEventDiscoveryService` implementation.
`domain/usecase/trips/discovery/GeminiExternalEventDiscoveryService.kt` is
exactly that — it adapts this chunk's richer request/result shape into
Trips Core's simpler one (no categories/quota/pagination), translating
`InterestCategory` IDs to `EventCategory` and falling back to the device
timezone (Trips Core's own contract carries no resolved timezone). Two
fields are always lossy by construction, not by oversight: `imageUrl`
(this pipeline never extracts one) and `address` (never split from a
single free-text line into structured components — that would mean
guessing a split point, which the factuality rules forbid). **Not wired
into `AddEventViewModel` yet** — see `INTEGRATION_REQUIREMENTS.md`.

## 8. Known, deliberate scope decisions

- **Destination/dates are read-only on the Setup screen, sourced from the
  trip** — no in-app override-and-confirm flow this chunk. This is a
  smaller surface than the brief's literal "do not let the client silently
  search a conflicting destination/date range without confirmation," but
  makes the requirement true by construction (there's no way to construct
  a conflicting request from this UI) rather than building a bespoke
  confirmation dialog for a feature (arbitrary destination override) nothing
  else in this screen currently needs. The backend's own mismatch check
  (§2 step 6) still guards the API regardless of what any client sends.
- **`SERVICE_NOT_CONFIGURED`/timeout/"search ran but found nothing" all
  collapse into one honest "empty" status** server-side, with distinct
  internal logging — matches the brief's "do not return raw provider
  responses" instruction; six distinct client-visible failure states would
  mostly restate the same "we don't have anything to show you" fact.
- **Pagination is real but simple**: 10 per page, `cacheCursor` as a plain
  offset string. Paging into an already-cached result set costs no
  additional quota (it's a cache hit by construction, once search results
  are cached).
