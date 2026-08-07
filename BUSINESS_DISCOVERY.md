# Business Discovery — design writeup

Location-scoped, source-backed external business discovery: a trusted
`discoverExternalBusinesses` Cloud Function that grounds a web search around
a lat/lng/radius, extracts structured local-business candidates with
Gemini, validates every fact server-side, caches, enforces a daily per-user
quota, and — the one thing that goes beyond `discoverExternalEvents`
(`GEMINI_EVENT_DISCOVERY.md`) — writes accepted candidates directly into the
`businesses` collection as **unclaimed** records that mix into Home/
Explore's "Recommended near you" next to real, self-registered listings. An
owner can then walk through a **"Claim this business"** flow that pre-fills
the existing registration wizard and transfers ownership instead of
creating a duplicate.

Never fabricates a business: every candidate traces back to a real HTTP(S)
source URL, and a failed/empty search returns an honest empty state rather
than invented data (`APP_SPEC.md` §6.5) — the same factuality contract as
event discovery.

## 1. Layering

```text
functions/src/contracts/businessDiscovery/businessDiscoveryContracts.ts
  — Zod schemas + TS types: request (location-scoped, no trip/date concepts),
    raw (untrusted) extraction shape, validated candidate shape, provider
    interfaces, cache/quota interfaces
functions/src/services/businessDiscovery/
  candidateValidation.ts        — pure factuality/dedup/rejection logic (no I/O)
  geminiGroundedSearchProvider.ts / geminiExtractionProvider.ts  — production
  fakeBusinessDiscoveryProviders.ts     — deterministic, used under the emulator
  disabledBusinessDiscoveryProviders.ts — selected when no Gemini key is configured
  businessDiscoveryCache.ts     — externalBusinessSearchCache/{queryHash}
  businessDiscoveryQuota.ts     — aiUsage/{uid}/days/{yyyyMMdd} (businessSearchCount field)
  geohash.ts                    — server-side mirror of `core/location/Geohash.kt`'s encode()
  businessUpsert.ts             — writes validated candidates into `businesses`
functions/src/functions/gemini/discoverExternalBusinesses.ts — the callable
functions/test/businessDiscovery/  — unit tests (pure) + handler tests (real Firestore emulator)

domain/model/Business.kt        — `sourceType` (BusinessSourceType), `UNCLAIMED` status
data/dto/BusinessDto.kt          — mirrors `sourceType`
data/mapper/BusinessMapper.kt    — `businessClaimMap()`, `sourceType` mapping
domain/repository/BusinessRepository.kt (+ Impl) — `claimBusiness()`,
  `queryActiveBusinessesNear` widened to `['active', 'unclaimed']`
feature/business/register/RegisterBusinessViewModel.kt — `prefillBusinessId`
  claim path (`loadPrefillBusiness`/`saveIdentity`'s claim branch)
feature/home/component/DiscoveryCardParts.kt — `UnclaimedBadge()`
feature/home/component/BusinessCard.kt — badge + "Claim this business" CTA
feature/details/business/BusinessDetailScreen.kt — same badge + CTA, detail screen
```

## 2. Backend flow

`discoverExternalBusinessesHandler`, closely mirroring
`discoverExternalEventsHandler`'s own numbered flow (`GEMINI_EVENT_DISCOVERY.md`
§2) but **location-scoped only** — no parent-resource ownership/mismatch
check, since this isn't trip-owned or date-bounded:

1. `request.auth` required by the `onCall` wrapper (unauthenticated → `HttpsError("unauthenticated")`).
2. `enforceAppCheck: environment.enforceAppCheck` (never enforced under the emulator).
3. Zod validation (`DiscoverExternalBusinessesRequestSchema`: `centerLat`, `centerLng`, `radiusMiles`, optional `category`, optional `cacheCursor`).
4. Resolves free-vs-Pro quota from `entitlements/{uid}.activeEntitlements` (never a client-asserted tier).
5. Computes a normalized query hash (center rounded to 3dp, radius, category).
6. Checks `externalBusinessSearchCache/{queryHash}` — a hit skips the Gemini calls (and consumes no quota) but **still re-runs the Firestore upsert** against the cached candidates, since the upsert step (not just the search) needs to stay correct even on a cache hit — a previous run's write could have raced with a since-claimed business.
7. On a miss, checks quota (`aiUsage/{uid}/days/{yyyyMMdd}`, `businessSearchCount` field) and consumes one unit atomically inside a transaction.
8. Calls the grounded-search provider (`GroundedBusinessSearchProvider`).
9. Passes the grounded result to the extraction provider (`BusinessExtractionProvider`) — a **separate** Gemini call.
10. `candidateValidation.validateExtractedCandidates` enforces every factuality rule (§3) and dedupes.
11. Caches the validated candidates (even an empty list).
12. **Upserts** every accepted candidate into `businesses` (`businessUpsert.ts`, §5) — the actual new behavior beyond events discovery.
13. Returns a summary (`upsertedCount`/`newCount`/quota/`fromCache`) — **never the candidate payloads themselves**. The client discovers new unclaimed businesses the same way it discovers anything else: `BusinessRepository.queryActiveBusinessesNear`, once the write has landed. There's no per-user "save to my list" step the way event discovery has, because an unclaimed business isn't a personal save — it's a shared, public directory entry.

## 3. Factuality rules (`candidateValidation.ts`)

| Rule | Enforcement |
|---|---|
| Must have a source URL | Missing/empty `sourceUrl` → rejected |
| Only `http`/`https` | Any other scheme (incl. `javascript:`) → rejected |
| Must have a source name | Missing/empty `sourceName` → rejected |
| Must have a name | Missing/empty `name` → rejected |
| Permanently-closed businesses rejected | `permanentlyClosed === true` → rejected |
| Coordinates must be geographically reasonable | >150 miles from the search center (when both lat/lng present) → rejected; absent coordinates are never guessed |
| Duplicates removed (within one response) | Normalized `name + address` composite key |
| Low-confidence results labeled, not rejected | `confidence < 0.4` → `confidenceTier = low_confidence`, still upserted |
| Never "business verified" | `confidenceTier` is only ever `source_confirmed` / `partial_information` / `low_confidence` — the written Firestore doc's `verificationStatus` is unconditionally `unverified`, never derived from this tier |
| Category filter | Re-checked server-side, never just trusted from the model's own output; a candidate with no category is kept (never guessed) even when a category filter was requested |
| Website URL scheme | Invalid/unsafe → dropped (set to `null`), never passed through |
| Cap | 50 candidates per response |

## 4. Provider architecture

`GroundedBusinessSearchProvider`/`BusinessExtractionProvider` — the same
two-call split as events (grounded search, then structured extraction from
the grounded text only), same three implementations selected in
`discoverExternalBusinesses.ts`'s `resolveProviders()`:

- **Disabled** (no `GEMINI_API_KEY` secret, production) — returns
  `null`/`[]` immediately, never attempts a network call. Makes the
  callable's `service_not_configured` response honest.
- **Fake** (emulator) — deterministic canned grounded text + two candidate
  businesses (a cafe and a hardware store), scoped to the request's own
  center so tests can rely on stable output. A search center within
  ~0.0005° of `(0, 0)` simulates a genuine empty search. **The project
  builds and every non-Gemini-specific test passes with zero Gemini key
  configured.**
- **Gemini** (production, secret present) — plain `fetch` against the REST
  `generateContent` endpoint, same `gemini-2.0-flash` model as events. The
  search call enables the built-in Google Search grounding tool; the
  extraction call is a second, plain structured-JSON request over the
  grounded text only.

## 5. Writing to Firestore (`businessUpsert.ts`) — the part that's new

Unlike `discoverExternalEvents` (which only ever returns candidates for the
client to save one-by-one), this pipeline is the first to write directly
into a client-facing collection via the Admin SDK:

- Every accepted candidate becomes (or matches) a `businesses/{businessId}`
  document with:
  - `sourceType: "external_discovered"`
  - `status: "unclaimed"`
  - `ownerUid: ""` (the sentinel — see `Business.kt`'s doc comment)
  - `managerUids: []`
  - `verificationStatus: "unverified"`
  - `geohash` computed server-side (`geohash.ts`, a small standalone mirror
    of `core/location/Geohash.kt`'s `encode()` — no other Cloud Function
    had needed to write a `geohash` before this one) so the doc composes
    correctly with `BusinessRepository.queryActiveBusinessesNear`'s
    existing geohash-range queries.
  - Discovery provenance fields (`discoverySourceUrl`, `discoverySourceName`,
    `discoveryConfidence`, `discoveryConfidenceTier`, `discoveryRawAddress`,
    `discoveredAt`) kept for debugging/audit only — never read by the
    Android client's `Business` domain model.
- **Dedup, not just insert**: before creating a new doc, every candidate is
  checked against existing `businesses` docs by **normalized name** (a
  batched `in` query) **and geo proximity** (≤0.25 miles) — both signals
  together, since name alone is too weak (common names repeat) and distance
  alone is too weak (different businesses share a block). A match — whether
  still unclaimed or already claimed by a real owner — is left completely
  untouched. Re-running a search over the same area is therefore a safe,
  idempotent no-op; it never creates a duplicate and never resets a
  since-claimed business back to `unclaimed`.
- **Known, documented limitation**: a discovered business's structured
  address fields (`address`, `city`, `state`, `country`) are left `null` —
  the raw address text from the source is never split into those
  components, since doing so would mean guessing a split point (the same
  factuality reasoning `GEMINI_EVENT_DISCOVERY.md` documents for events'
  own `address` field). The raw text survives only in the debug-only
  `discoveryRawAddress` field until the business's owner claims it and
  fills the real address in through the registration wizard.

## 6. Cache and quota

- `externalBusinessSearchCache/{queryHash}` — server-only
  (`firestore.rules`: `allow read, write: if false`), 6-hour TTL.
  `queryHash` = SHA-256 of the normalized `{centerLat, centerLng (3dp),
  radiusMiles, category}`.
- `aiUsage/{uid}/days/{yyyyMMdd}` — **reuses the exact same per-day doc**
  `eventDiscoveryQuota.ts` already reads/writes, keyed off a separate
  `businessSearchCount` field so an event search and a business search
  never share (or steal from) one another's daily budget. Free: 5/day,
  Pro: 25/day — both constants live in exactly one file
  (`businessDiscoveryQuota.ts`). Pro is any non-empty
  `entitlements/{uid}.activeEntitlements`. Same no-dash `yyyyMMdd` day-key
  convention as every other per-day doc in this repo.

## 7. Data model / rules changes

- `Business.kt`: new `sourceType: BusinessSourceType` (`USER_REGISTERED` /
  `EXTERNAL_DISCOVERED`) and a new `UNCLAIMED` `BusinessStatus` value.
  `ownerUid` stays a non-nullable `String`, with `""` documented as the
  "no owner yet" sentinel — avoids a breaking nullable-type change across
  every existing `ownerUid ==` comparison in the codebase.
- `firestore.rules` (`businesses/{businessId}`):
  - `read` now also allows `status == 'unclaimed'` (alongside `'active'`) —
    an unclaimed listing must be publicly browsable without being owned.
  - `create` is **untouched** — unclaimed docs are Admin-SDK-only writes
    (the Cloud Function bypasses rules entirely), so a client still cannot
    fake an unclaimed doc for itself.
  - A new, narrow `update` branch permits the **claim transition**: any
    signed-in user may set exactly `ownerUid` (to themselves), `status`
    (to `draft`), and `updatedAt` on a document that is currently
    `status == 'unclaimed' && ownerUid == ''` — nothing else, and only
    from that exact starting state (so a second claim attempt on an
    already-claimed doc fails on the precondition, not just the
    allowlist). This is what lets `BusinessRepository.claimBusiness` run
    as a plain client-side Firestore transaction rather than needing its
    own Cloud Function — it works even before the project's eventual
    Blaze upgrade, unlike the discovery function itself.
  - `externalBusinessSearchCache/{cacheId}`: `allow read, write: if false`
    (server-only), same as `externalSearchCache`.

## 8. Claim flow (Android)

- `BusinessRepository.claimBusiness(businessId, claimingUid)` — a Firestore
  transaction: read the doc, verify `status == "unclaimed"` and `ownerUid
  == ""`, then write `ownerUid = claimingUid`, `status = "draft"` (via
  `businessClaimMap()`, which is exactly the rules' allowed-field set).
  `sourceType` is deliberately left untouched (stays
  `external_discovered`) — claiming transfers ownership, not provenance.
  Fails cleanly (`DomainError.Conflict`, from Firestore's `ABORTED` code)
  if someone else claimed it first; `DomainError.NotFound` if the doc no
  longer exists.
- `BusinessManagementRoutes.RegisterBusiness` gained a nullable
  `prefillBusinessId` nav argument. `RegisterBusinessViewModel` reads it
  from `SavedStateHandle` and, when present, calls `loadPrefillBusiness()`
  instead of `resumeDraftIfAny()` — this loads the unclaimed business
  directly (not via the per-user draft-pointer lookup, since an unclaimed
  business isn't "this user's draft") and pre-populates every wizard step
  with the exact same field-population logic `resumeDraftIfAny()` already
  uses. `RegisterBusinessUiState.businessId` stays `null` until the
  identity step's first save actually succeeds in claiming the doc
  (`saveIdentity`'s `pendingClaimBusinessId` branch calls `claimBusiness`
  instead of `businessManagementRepository.registerBusiness`); every
  subsequent step reuses the exact same update path an ordinary
  self-registration would.

## 9. UI: "Unclaimed" badge + claim CTA

- `UnclaimedBadge()` (`feature/home/component/DiscoveryCardParts.kt`)
  mirrors `VerifiedBadge()`'s exact `Row { Icon + Text }` shape, with a
  distinct icon (`LocalBuzzIcons.Unclaimed`, an outline question mark) and
  copy ("Unclaimed") so the two badges are never visually confusable.
- `BusinessCard.kt`: renders `UnclaimedBadge()` in the existing badge row
  alongside `VerifiedBadge()`/"New on LocalBuzz", and — when
  `BusinessCardActions.onClaim` is non-null (only ever supplied for an
  `UNCLAIMED` business) — a "Claim this business" button **alongside** the
  card's normal actions, not in place of them (an unclaimed business is
  otherwise a completely ordinary discovery-card entry: share, directions,
  and report are all still meaningful). `accessibilityDescription` appends
  `", Unclaimed"`, matching the existing pattern for Verified/New.
- `BusinessDetailScreen.kt`: the same badge next to `VerificationBadge`,
  plus an explainer line and "Claim this business" button.

## 10. Known, deliberate scope decisions

- **The discovery-search trigger itself is not built this chunk.**
  Nothing in the Android app currently calls `discoverExternalBusinesses`
  — there's no `feature/business/discovery/` package mirroring
  `feature/trips/discovery/`'s setup/results screens the way the original
  plan sketched. The backend pipeline is fully built, tested against fake
  providers + the Firestore emulator, and ready to be exercised by a
  future admin/debug-triggered search UI (or, longer-term, a scheduled
  background job that proactively searches new areas) — this is an
  explicitly documented follow-up, not a silent gap.
- **The "Claim this business" CTA's final navigation target is not wired
  up.** `BusinessCard`'s `onClaim` and `BusinessDetailScreen`'s
  `onClaimBusiness` both render and are threaded down to real callbacks,
  but `HomeScreen.kt`/`BusinessDetailNavigation.kt` currently pass a
  documented no-op rather than `navController.navigate(BusinessManagementRoutes.RegisterBusiness(prefillBusinessId = ...))` —
  because `BusinessManagementGraph` (which owns that route) isn't wired
  into `MainScreen.kt`'s root `NavHost` at all yet, independent of this
  feature (see `BusinessManagementGraph.kt`'s own doc comment). Once that
  pre-existing integration gap is closed, wiring these two callbacks is a
  one-line change each — everything else in the claim flow (repository
  method, rules, ViewModel prefill/claim logic, navigation route argument)
  is fully built and unit-tested.
- **Discovered businesses never get a real `slug` or structured address**
  at write time (`§5`) — both are left as placeholders (`""`/`null`) until
  the owner claims the listing and completes the registration wizard,
  which already collects both.
- **`SERVICE_NOT_CONFIGURED`/timeout/"search ran but found nothing" all
  collapse into one honest "empty" status**, same reasoning as events.
- Since this can't be deployed to production (Spark plan, no Cloud
  Functions hosting yet), all verification is against the Firebase Local
  Emulator Suite — same as `discoverExternalEvents`.
