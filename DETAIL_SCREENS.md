# LocalBuzz — Detail Screens (Chunk 6)

Companion to `HOME_FEED.md` (the feed these screens are reached from),
`DATA_MODEL.md`, `SECURITY.md`, `DEEP_LINKS.md`, and `ENGAGEMENT_ANALYTICS.md`.
Covers the Event/Special/Business detail screens, saved-item management,
Android action intents, reporting, and offline/error handling built this
chunk — replacing Chunk 5's temporary `HomeDetailShellScreen` placeholder.

---

## 1. Screen structure

Three real detail screens, each `feature/details/{event,special,business}/`:

- `EventDetailScreen.kt` / `EventDetailViewModel.kt` / `EventDetailUiState.kt`
- `SpecialDetailScreen.kt` / `SpecialDetailViewModel.kt` / `SpecialDetailUiState.kt`
- `BusinessDetailScreen.kt` / `BusinessDetailViewModel.kt` / `BusinessDetailUiState.kt`

Plus `feature/saved/` (Saved Items screen, replacing the Chunk-1-era
placeholder) and `feature/details/report/` (the standalone `report/{entityType}/{entityId}`
route). Shared, genuinely-common pieces live in `feature/details/component/`
(`VerificationBadge`, `SourceInformationCard`, `LocationInformationCard`,
`OrganizerBusinessCard`, `EngagementActionBar`, `DetailStatusBanner`,
`DetailUnavailableState`, `ReportContentSheet`) and `feature/details/format/`
(`EventTimeFormatter`, `SpecialExpirationFormatter`, `BusinessOpenStatusFormatter`,
`DetailShareTextBuilder`). Deliberately **not** shared: `DetailLoadingState`/
`DetailErrorState` — every screen reuses the existing `core.designsystem`
`LoadingScreen`/`ErrorState` directly rather than wrapping them in a
redundant one-line indirection.

Each screen follows the same shape: a `Scaffold` with a `LocalBuzzTopBar`
(back, share, save, report actions) and a `LazyColumn` body whose sections
are individually conditional — one section's absence (no source card, no
business match, an empty similar-content rail) never blanks the rest of the
screen (`APP_SPEC.md`: "no one-section failure blanking the whole detail
screen").

## 2. Navigation

`EventDetailRoute(eventId)` / `SpecialDetailRoute(specialId)` /
`BusinessDetailRoute(businessId)` / `ReportRoute(entityType, entityId)`
(`core/navigation/AppRoutes.kt`) are registered directly on `MainScreen`'s
single flat `NavHost` (`MainScreen.kt`) — the same `NavHost` that already
hosts Home/Explore/Buzz/Trips/Account/Saved/Business/Subscription — **not**
nested inside any one feature's own sub-graph. This is what makes every
required navigation source work with the same routes and the same
`navController` reference:

- Home cards (`HomeNavigation.kt`, replacing Chunk 5's `HomeRoutes.DetailShell`)
- Saved items (`feature/saved/SavedNavigation.kt`)
- A business's own content lists (Business detail's Active Events/Specials rows)
- Similar-content sections (Event → Similar Events, Special → Similar Specials)
- Organizer/business cards (Event/Special detail → "View Business")

Every `navigate()` call site uses `launchSingleTop = true` — tapping into
the same detail destination that's already on top of the back stack (e.g.
opening the same event twice from two different rails) doesn't pile up a
duplicate entry. Bottom navigation hides automatically on every detail
screen: `MainScreen`'s `showBottomBar` already only shows the bar on the 5
`TopLevelDestination` routes, so nothing extra was needed for that
requirement. Back navigation is plain `popBackStack()` throughout, so Home's
`LazyColumn` scroll position survives a round trip exactly the way it
already did for "See all" (Chunk 5) — the detail routes are siblings on the
same flat graph, not a nested pop-to-different-graph case.

`SavedStateHandle` + `savedStateHandle.toRoute<...>()` (Navigation Compose
2.8+) is how each detail ViewModel resolves its own ID — a small,
deliberate departure from the existing ad-hoc "pass `businessId: String` as
a plain Composable parameter" pattern seen in the still-placeholder Business
management screens, since these are real, testable ViewModels that need
their ID available at construction time, not threaded through a Composable
parameter.

## 3. Availability states

**Event** (`EventAvailability`, derived from `EventStatus`):
`ACTIVE` / `CANCELLED` / `EXPIRED` / `UNPUBLISHED` (covers `draft`,
`unpublished`, `removed`).

**Special** (`SpecialAvailability`, derived from `SpecialStatus` +
`expiresAt`/`startsAt` vs. now): `ACTIVE` / `STARTS_SOON` / `EXPIRED` /
`UNPUBLISHED`.

**Business**: `BusinessStatus` stays binary from the client's point of view
— `active` is the only publicly-readable status (unchanged from Chunk 3/5);
`suspended`/`inactive`/`deleted` businesses are simply unreadable, which
Business detail surfaces as `DetailUnavailableState` ("This business is
unavailable — it may have closed or been suspended"), never a generic error.

Cancelled/expired **events and specials remain visible** when reached
through Saved Items or a direct route — see §7 for the rules decision that
makes this possible — with a `DetailStatusBanner` stating the status
plainly (never color alone). Actions adjust per availability: cancelled
events hide the ticket button but keep Directions/Calendar available;
expired specials hide the offer-open button; disabled actions are omitted
from the UI rather than shown-but-non-functional.

## 4. Verification and source display

Both Event and Business detail use the same 4-state wording (never a raw
numeric confidence score, per `APP_SPEC.md`):

```text
Verified by business   (Event: business_verified)
Verified by LocalBuzz  (Event: admin_verified)
Information from source (Event: source_backed)
Not yet verified        (Event: unverified / rejected / unknown)
```

Business detail uses its own 3-state wording (`VerificationBadge`'s
`onClick` opens `VerificationExplanationDialog`):

```text
Verified business      — "Ownership confirmed by LocalBuzz."
Pending verification   — "The owner has submitted verification information."
Unverified business    — "Ownership has not yet been confirmed."
```

Externally-sourced events (`SourceType.EXTERNAL`/`USER_SUBMITTED`) always
show `SourceInformationCard`: source name, last-checked date, and "Verify
event details before traveling or purchasing tickets" — never hidden,
matching `APP_SPEC.md`'s explicit requirement. Every outbound URL (ticket,
source, redemption, website, social) is validated through
`core.common.SafeUrl` first — only `http`/`https` are ever opened; a
missing or unsafe URL simply omits the action rather than crashing or
opening an unsafe scheme.

## 5. Cost, discount, and coupon display

Event cost reuses `feature.home.format.EventCostFormatter` (unchanged from
Chunk 5) — "Cost unknown" rather than a fabricated price. Special pricing
reuses `feature.home.format.SpecialPriceFormatter`/`PriceFormatter`
unchanged: a discount percentage is computed only when both prices are
present, non-negative, and the offer is strictly cheaper — never shown
otherwise. Coupon codes are plain text plus a `Copy` action
(`ExternalIntents.copyToClipboard`) with a Snackbar confirmation; copying
never happens without an explicit tap.

`feature.details.format.SpecialExpirationFormatter` provides the
detail-screen-specific wording ("Ends today" / "Ends tomorrow" / "N days
remaining" / "Expired") — deliberately different from Home's card-space
`HomeDateTimeFormatter.expirationLabel` ("Ends in 45m") and deliberately not
a live countdown timer.

## 6. Event date/time formatting

`feature.details.format.EventTimeFormatter` — full date/time text, always
resolved in the event's own `timezone` (never silently converted to the
viewer's device zone), built entirely on `java.time` `ZonedDateTime`, so
DST transitions and overnight/multi-day spans fall out of plain interval
math. When the viewer's own zone has a different UTC offset at the event's
start instant, a "Your local time: ..." note is added — the event's own
time is always primary, the viewer note is supplementary, never a
replacement. A missing `endAt` simply omits the end-time row (no fabricated
default) — matching the same documented simplification `HomeDateRanges`
already uses for Today/Weekend filtering (`HOME_FEED.md` §4).

## 7. Location, distance, and directions

`LocationInformationCard` never displays raw latitude/longitude — only an
already-formatted address line and `DistanceFormatter`'s mile text. Distance
is computed against the **active discovery location** (`HomeLocationStore`,
the same DataStore-backed location Home's feed already uses), read
independently by each detail ViewModel — not passed through navigation
arguments, since routes only ever carry the entity ID (`DEEP_LINKS.md`).
Directions falls back from coordinates to a formatted address when
coordinates are missing (`ExternalIntents.launchDirections`, unchanged from
Chunk 5); when neither exists, the action is omitted entirely with an
explanatory message rather than a broken button.

## 8. Similar content

`EventRepository.getSimilarEvents`/`SpecialRepository.getSimilarSpecials`
— up to 5 items, same category (events only — specials have no category
field, `HOME_FEED.md`'s known limitation), within the active discovery
radius, published/active, excluding the current item, filtered to
upcoming/active in memory. Modeled as `SimilarContentState<T>` (`Loading` /
`Content` / `Unavailable`) — a failed or empty similar-content fetch
resolves straight to `Unavailable` and the section simply doesn't render;
there's no separate Retry surface for a best-effort discovery aid stacked
on top of the main document's own error handling.

## 9. Saved-item management

`feature/saved/` — tabs for Events/Specials/Businesses
(`SavedTab`), each independently sortable (`EventSortOption`/
`SpecialSortOption`/`BusinessSortOption` — Soonest/Expiring-soon/Recently-
saved/Nearest/Name per `APP_SPEC.md`). `SavedViewModel` resolves every
`SavedItem` reference into a real entity via a bounded, concurrent fan-out
(`coroutineScope { items.map { async { ... } } }`) — saved lists are never
expected to be large, so this is a plain parallel fetch, not a paginated
query. A saved item that fails to resolve (removed, or made unreadable —
see §10) becomes `SavedEntry.Unavailable`: "This item is no longer
available," with only a Remove action, never a crash or a silent drop from
the list.

Deterministic saved-item IDs (`{entityType}_{entityId}`, unchanged from
Chunk 3/5) make save idempotent; optimistic UI updates roll back on
failure, matching `HomeViewModel`'s existing save/unsave pattern exactly.
"No previous user's saved content after sign-out" holds structurally: this
screen's route creates a fresh `SavedViewModel` instance (with its own
`uid` captured at construction) every time it's navigated to, so a
sign-out/sign-in between visits never reuses a stale instance — no bespoke
cache-clearing logic was needed.

## 10. Firestore rules decision — cancelled/expired content stays readable

`DATA_MODEL.md`/`SECURITY.md` flagged three documented strategies for
keeping saved cancelled/expired content viewable without weakening rules
recklessly:

1. Keep cancelled/expired published documents readable, clearly labeled.
2. A trusted callable status/snapshot endpoint for saved items.
3. Preserve safe snapshot metadata in the `savedItems` document itself.

**This chunk chose strategy 1** — `firestore.rules`' `events`/`specials`
read rules now accept `status in ['published', 'cancelled', 'expired']`
(events) / `status in ['published', 'expired']` (specials), up from
`status == 'published'` only. `draft`/`unpublished`/`removed` remain
owner/manager/admin-only, unchanged. This was chosen over strategy 2
(needs a Cloud Function this Spark-plan project can't deploy — see
`ENGAGEMENT_ANALYTICS.md`) and strategy 3 (would mean duplicating
entity fields into every `SavedItem` document and keeping them in sync,
real complexity for a case fully solved by loosening two already-mostly-
public read gates). Businesses are **not** included in this change —
suspended/inactive/deleted businesses stay unreadable, per `APP_SPEC.md`:
"do not show suspended or deleted business content publicly"; a saved
business that later gets suspended correctly becomes `SavedEntry.Unavailable`.

A second real gap was found and fixed while writing this chunk's rules
tests (not just by review): `reports/{reportId}`'s `create` rule checked
`reporterUid`/`status`/`entityType`/`reason` but never restricted
`assignedModeratorUid`/`resolution` — nothing stopped a reporter from
pre-filling their own report as already-triaged. Fixed by pinning both to
`null` on create, matching this ruleset's established idiom (pin known
privileged fields to their only safe value, rather than a `hasOnly()`
allowlist which this codebase's `create` rules don't otherwise use).

No new Firestore indexes were needed — `getPublishedEventsForBusiness`/
`getPublishedSpecialsForBusiness` (Business detail's content tabs, and
Event/Special repositories' business-scoped queries) match the
`businessId+status+startAt`/`businessId+status+expiresAt` composite indexes
already present since Chunk 3, and `getSimilarEvents`/`getSimilarSpecials`
reuse the existing geohash-bounded query indexes unchanged.

## 11. Offline and error handling

Every detail ViewModel observes its document in real time
(`EventRepository.observeEvent`/`SpecialRepository.observeSpecial`/
`BusinessRepository.observeBusiness`, all returning
`Flow<DomainResult<CachedValue<T>>>`) — `CachedValue.isFromCache` (mirroring
`NearbyQueryPage.isFromCache` from Chunk 5) drives a subtle "Showing saved
information" `OfflineBanner`, never a claim that cached content is freshly
verified.

Two genuinely different failure states, both derived from `DomainError`:

- **Permanent** (`DomainError.NotFound`/`PermissionDenied` —
  `isPermanentlyUnavailable()`): retrying the exact same read fails the
  exact same way. Renders `DetailUnavailableState`, no Retry button.
- **Transient** (network/backend/offline-with-no-cache/etc.): renders the
  existing `core.designsystem.ErrorState` with a Retry action that re-
  subscribes to the same real-time listener.

Partial content is the default posture, not a special case: `business`,
`similarEvents`/`similarSpecials`, and `distanceMiles` are all independent,
nullable/optional pieces of `EventDetailUiState`/`SpecialDetailUiState` —
none of their individual failures ever blank the main document.

## 12. Android actions

`core/common/ExternalIntents.kt` gained `launchAddToCalendar` (`ACTION_INSERT`
against `CalendarContract.Events.CONTENT_URI` — never requests
`WRITE_CALENDAR`, always delegates to the device calendar app so the user
confirms before anything is actually saved; a missing `Event.endAt`
defaults to a documented 2-hour duration since `CalendarContract` requires
some end instant) and `copyToClipboard`. `launchWebsite` now runs every URL
through `SafeUrl` first (§4). `launchDirections`/`launchShare`/`launchCall`
are unchanged from Chunk 5. Every launch is guarded against "no matching
app installed" — a missing calendar/maps/dialer/browser app never crashes
the screen.

## 13. Known limitations

- Compose instrumented tests for the new screens are written but
  **not executed** in this environment — blocked by the same pre-existing
  `compileDebugAndroidTestKotlin` AAPT resource-linking gap documented since
  Chunk 4 (`PROJECT_STATE.md`).
- `SavedViewModel.resolveAndApply` re-fetches every saved entity on every
  saved-list change (not just the changed item) — acceptable for the small
  list sizes this screen targets; revisit if saved lists grow large enough
  for this to matter.
- Distance on detail screens depends on `HomeLocationStore`'s active
  discovery location being set; a user who has never opened Home (or
  cleared their location) sees no distance rather than a fallback default —
  consistent with never fabricating a location.
- Similar-content ranking is plain distance-sorted (nearest-first from the
  geo query), not Gemini-ranked or otherwise re-scored — explicitly out of
  scope for this chunk.
