# LocalBuzz — Application Specification

Durable product and architecture specification for LocalBuzz. This document is the
source of truth for product decisions, UI structure, and backend architecture. It
should be updated when decisions change, not superseded by chat history.

---

## 1. Brand

| Attribute | Value |
|---|---|
| App name | LocalBuzz |
| Application ID | `com.localbuzz.app` |
| Primary blue | `#2563EB` |
| Secondary accent | `#F59E0B` (amber) |
| Light background | White / near-white (`#FAFAFA`) |
| Dark mode | Supported, full Material 3 dark color scheme |
| Card style | Rounded corners (16dp default radius) |
| Visual language | Friendly, warm, local-community feel — not corporate/enterprise |
| Logo concept | Lightning-bolt / "buzz" mark, paired with wordmark "LocalBuzz" |
| Design system | Material 3 (Material You), dynamic color optional on Android 12+ |
| Accessibility | WCAG AA contrast minimum, 48dp minimum touch targets, dynamic font scaling (respects system font size up to at least 200%) |

### Design tokens (starting point)

- `primary`: `#2563EB`, `onPrimary`: white
- `secondary`: `#F59E0B`, `onSecondary`: near-black
- `surface` (light): `#FFFFFF`, `surface` (dark): `#121212`
- `error`: Material 3 default red ramp
- Corner radius scale: small=8dp, medium=16dp (cards), large=24dp (sheets/dialogs)
- Elevation kept low (1–3dp) in favor of tonal surfaces per M3 guidance

---

## 2. User Types

A single account may hold multiple roles simultaneously. Roles are additive, not
exclusive.

| Role | Description |
|---|---|
| Guest | Unauthenticated. Can browse Home/Explore in read-only form, cannot save, post, or register a business. |
| Registered user | Authenticated via Firebase Auth. Can save items, build trips, post in Buzz (subject to Pro gate, see below), manage profile. |
| Pro user | Registered user with an active `pro` entitlement. Unlocks premium features (see §8). |
| Business owner | Registered user who has registered and owns at least one business. Full control over that business's content. |
| Business manager | Registered user granted manager access to a business by its owner. Can edit/publish content but cannot delete the business or transfer ownership. |
| Moderator | Trusted role (custom claim) with authority over Buzz content moderation and reports. |
| Administrator | Full backend authority (custom claim): role management, business verification, global configuration, audit log access. |

Role source of truth: Firestore role/entitlement documents mirrored into Firebase
Auth custom claims by trusted Cloud Functions (see §11, §14). Client-side role
flags are never authoritative for security decisions.

---

## 3. Navigation

### 3.1 Bottom navigation (5 destinations)

1. **Home**
2. **Explore**
3. **Buzz**
4. **Trips**
5. **Account**

Business management is not a bottom-nav destination. It is reached from **Account
→ My Businesses**, and contextually from business detail screens ("Manage this
business" for owners/managers) and from a "Register your business" CTA surfaced on
Home/Explore/Account for eligible users.

### 3.2 Full navigation graph

```text
Splash
├── Authentication
│   ├── Welcome
│   ├── Sign in
│   ├── Create account
│   ├── Verify email
│   └── Reset password
├── Onboarding
│   ├── Name and photo
│   ├── Location
│   ├── Search radius
│   ├── Interests
│   ├── Optional personal details
│   ├── Notifications
│   └── Completion
└── Main
    ├── Home
    │   ├── Event detail
    │   ├── Special detail
    │   └── Business detail
    ├── Explore
    │   ├── Search
    │   ├── Filters
    │   ├── List results
    │   └── Map results
    ├── Buzz
    │   ├── Channel
    │   ├── Thread/replies
    │   ├── Report
    │   └── Subscription gate
    ├── Trips
    │   ├── Trip list
    │   ├── Create trip
    │   ├── Trip detail
    │   ├── Find events
    │   ├── Itinerary optimization
    │   └── Map
    └── Account
        ├── Profile
        ├── Saved items
        ├── My businesses
        ├── Subscription
        ├── Notifications
        ├── Privacy and security
        ├── Help
        └── Delete account
```

Splash always resolves to either Authentication (no session) or Main (session
present, custom claims fresh). Onboarding runs once after account creation (or
first sign-in if profile fields are incomplete) and is skippable per-step where
noted below, except Location which is required for core functionality.

Deep links: event/special/business detail and Buzz channel screens support deep
links (from FCM notifications, share links, and App Links) that resolve directly
into Main without re-running onboarding for existing users.

---

## 4. Screen Specifications

### 4.1 Home

- **Top app bar**: LocalBuzz logo/wordmark, tappable current location label
  (opens location selector), notification bell icon (badge count) opening a
  notifications list.
- **Location selector sheet**: current-location option (device GPS, with
  permission rationale), manual city search, recent locations, "search another
  city" entry point that also seeds Explore.
- **Optional greeting**: "Good afternoon, {name}" — only shown for registered
  users with a display name; omitted for guests.
- **Horizontal category chips**: e.g. Food & Drink, Live Music, Markets, Family,
  Nightlife, Arts, Outdoors, Sales/Deals — tapping filters the feed in place and
  deep-links into Explore for "see all."
- **Sections** (each a horizontally-scrolling card rail with a "See all" link):
  - Recommended near you
  - Happening today
  - This weekend
  - Nearby specials
  - New local businesses
- **Event/special card**: image, title, business name, distance, date/time or
  "Ends in Xh", price indicator if applicable, save (bookmark) icon.
  Card actions via overflow menu: Share, Directions, Report.
- **Pull to refresh** on the whole feed.
- **Paged/infinite loading** per section with "See all" leading to a full
  paged list (Explore-style).
- **Skeleton loading state** for first load and section refresh.
- **Offline/stale-data banner**: non-blocking banner ("You're offline — showing
  saved results from {time}") when Firestore serves cached data.
- **Empty state**: illustration + "No events near you yet" with two actions:
  "Change location" and "Explore another city."
- **Sponsored cards**: visually distinct (subtle border/background tint) and
  labeled "Sponsored" — never mixed in without the label, never more than one
  per rail.

**Implemented (Chunk 5)** — see [`HOME_FEED.md`](HOME_FEED.md) for the query
strategy, the deterministic ranking formula, the exact "This Weekend"
definition (Friday 17:00 through Sunday 23:59:59 in the active location's
timezone), the sponsored-placement policy, the pagination strategy, and
known limitations. Full Event/Special/Business detail screens
**(implemented, Chunk 6)** — see [`DETAIL_SCREENS.md`](DETAIL_SCREENS.md)
for availability states, verification/source display, similar-content
sections, saved-item management, and Android action intents; card taps now
route to the real detail screens rather than a placeholder shell.

### 4.2 Explore

- **Search field** pinned near top, persistent across list/map toggle.
- **Location control**: current-location vs. destination-city selector (shared
  component with Home's location sheet).
- **Filter chips**: quick toggles (Today, This weekend, Free, Open now, category
  shortcuts) inline below search.
- **Filters bottom sheet**: full filter set — category (multi-select), date
  range, price range, distance radius, accessibility features, "specials only."
- **Results count**: "128 results near Austin, TX."
- **List/map segmented control** toggling result presentation.
- **Sort menu**: Relevance, Distance, Date, Popularity.
- **Recent searches**: chip list shown when search field is focused/empty.
- **Suggested categories**: shown on empty search field for discovery.
- **Result card**: same visual language as Home cards, denser layout in list
  mode.
- **Map mode**: clustered markers by category color, tapping a marker opens a
  bottom sheet with a mini card and "View details."
- **No-results state**: suggestions to broaden radius, clear filters, or change
  date range; never fabricated results.

### 4.3 Buzz

- **Location channel header**: channel name derived from active location (e.g.
  "Austin, TX — The Buzz"), member/activity indicator.
- **Community guideline notice**: dismissible banner/first-run sheet linking to
  full guidelines.
- **Real-time message list**: newest at bottom, auto-scroll on new message,
  infinite scroll upward for history.
- **Composer**: text input, image attachment button, send button (48dp target),
  character limit indicator near limit.
- **Image attachment**: preview thumbnail before send, upload progress.
- **Reply preview**: quoted parent message shown above composer when replying
  in a thread.
- **Reactions**: emoji reaction bar on long-press/tap, aggregate counts.
- **User block and report controls**: available from message overflow menu and
  from user profile popovers.
- **Slow-mode indicator**: shown when channel is rate-limited ("Slow mode:
  1 message per 30s"), composer disabled with countdown when on cooldown.
- **Moderator states**: moderators see a pin/delete/mute affordance on
  messages and a moderation queue entry point.
- **Pro subscription gate**: non-Pro users see a preview of the channel (read
  limited history) with a paywall card ("Join the conversation with LocalBuzz
  Pro") in place of the composer; existing content remains partially visible
  for discovery, not fully blocked.
- **Offline/reconnect states**: "Connecting…" and "You're offline — messages
  will send when reconnected" banners; outbound messages queue locally.

### 4.4 Trips

- **Trip list cards**: destination, date range, cover image, itinerary
  progress ("3 of 5 days planned").
- **Create-trip stepper**: Destination → Date range → Interests → Budget →
  Pace (relaxed/balanced/packed) → Travel mode (walking/driving/transit).
- **Trip detail**: day-by-day itinerary, per-day summary, map toggle.
- **Day-by-day itinerary**: time-ordered list of items per day, drag-and-drop
  reorder, conflict badges (overlapping times, closed venue, too-far-to-walk).
- **Find events**: search scoped to trip destination/dates, "Add to trip"
  action from result cards.
- **Custom itinerary items**: manually added items (not tied to a LocalBuzz
  event/business) with title, time, location, notes.
- **Itinerary optimization (Gemini preview)**: shows a proposed re-ordering/
  schedule with rationale, diff-style preview against current itinerary,
  explicit Accept/Discard — never silently applied.
- **Share and add-to-calendar actions** per trip and per itinerary item.
- **Offline itinerary access**: full itinerary readable offline via Firestore
  persistence cache; edits queue and sync on reconnect.

### 4.5 Business

- **My Businesses list**: cards per business with role badge (Owner/Manager),
  verification status, published-content count.
- **Register Business form**: name, category, address (geocoded to
  GeoPoint+geohash), description, contact info, hours, logo/cover upload.
- **Verification-status banner**: Unverified / Pending review / Verified /
  Rejected (with reason), shown on dashboard and business detail (owner view).
- **Business dashboard**: profile-completeness card, tabs for content, quick
  actions (Create event, Create special).
- **Draft / Published / Expired tabs** for events and specials.
- **Create Event form**: title, description (optional Gemini-assisted draft,
  always editable before save), category, date/time, location (defaults to
  business address, editable), image, ticket link (optional, never
  auto-generated), capacity (optional).
- **Create Special form**: title, description, discount/offer details, valid
  date range, recurring option (e.g. "every Tuesday"), image.
- **Preview before publishing**: renders exactly as it will appear on Home/
  Explore card and detail screen.
- **Basic analytics cards**: views, saves, clicks-to-directions, per event/
  special, last 30 days.
- **Verification-request flow**: document upload (business license/proof of
  address), submitted to `businessVerificationRequests`, reviewed by admin —
  business owners cannot self-verify.

### 4.6 Account

- **Profile header**: photo, display name, role badges (Pro/Business
  Owner/Moderator where applicable).
- **Edit profile**: name, photo, bio, interests.
- **Saved events and specials**: same card component, filter by type.
- **My trips**: shortcut into Trips tab data.
- **My businesses**: shortcut into Business management.
- **Pro plan status**: current plan, renewal date, entry to Subscription
  screen.
- **Restore purchases** action (RevenueCat).
- **Manage subscription**: deep link to Play Store subscription management (or
  RevenueCat customer center if used).
- **Notification settings**: per-category toggles (events, specials, Buzz
  activity, trip reminders, business updates).
- **Location and radius**: default location and default search radius.
- **Interests**: editable category preference list, feeds Home
  recommendations.
- **Blocked users**: list with unblock action.
- **Privacy, terms, and feedback**: static/legal content + feedback form
  (writes to `feedback` collection).
- **Data export**: request export (writes to `dataExportRequests`, processed
  by Cloud Function, user notified when ready).
- **Delete account**: confirmation flow, explains consequences, writes to
  `accountDeletionRequests`, processed by Cloud Function.
- **Sign out**.

---

## 5. Pro Features

- Entitlement identifier: **`pro`** (RevenueCat entitlement ID, mirrored into
  Firestore `entitlements/{firebaseUid}`).
- Pro unlocks:
  - **The Buzz** (posting; read access may remain partially open per §4.3)
  - **Ad-free experience** (no sponsored cards, no interstitials)
  - **Higher Gemini search quota** (event discovery searches per day)
  - **Higher itinerary-optimization quota**
  - **Premium discovery filters** (e.g. advanced accessibility filters, "hidden
    gems" sort, saved custom filter presets)
  - **Optional supporter badge** shown on profile and Buzz messages

---

## 6. Backend Architecture

```text
Native Android application
├── Firebase Authentication
├── Cloud Firestore
├── Firebase Storage
├── Firebase Cloud Functions
├── Firebase Cloud Messaging
├── Firebase App Check
├── Firebase Analytics
├── Firebase Crashlytics
├── Firebase Remote Config
├── Gemini through secure Cloud Functions
├── RevenueCat Android SDK
├── Google Play Billing
└── Stripe through RevenueCat Web or other policy-permitted flows
```

The finished app must **not** require: Expo, React Native, Flutter, Next.js,
PostgreSQL, a WebView wrapper, localhost, a developer computer running, or a
permanently running private server. Firebase and managed cloud services are the
entire backend post-deployment.

### 6.1 Firebase Authentication

- Email/password registration, email verification, sign-in, password reset.
- Google Sign-In.
- Persistent sessions (Firebase Auth default token refresh).
- Account deletion (client-initiated request → Cloud Function performs full
  data cleanup, see §11).
- Role checks always go through custom claims or trusted Firestore documents
  read via security rules / Cloud Functions — never a client-set flag.
- No custom email OTP system; Firebase Auth's built-in flows are sufficient
  unless a concrete future requirement forces otherwise.

### 6.2 Firestore Collections

| Collection | Notes |
|---|---|
| `users` | Core account doc: uid, role flags (read-only mirror of claims), createdAt. |
| `privateProfiles` | Email, phone, precise location, notification prefs — owner + backend only. |
| `publicProfiles` | Display name, photo, bio, interests, supporter badge — publicly readable. |
| `businesses` | Name, category, GeoPoint+geohash, ownerUid, managerUids[], verification status. |
| `businessVerificationRequests` | Submitted documents, status, reviewer, timestamps. |
| `events` | Business-linked or discovered; GeoPoint+geohash, date/time, source (manual/Gemini-discovered), sourceUrl. |
| `specials` | Similar shape to events, validity window, recurrence rule. |
| `savedItems` | Owner-only join collection: uid, itemType, itemId, savedAt. |
| `buzzChannels` / `buzzMessages` | Per-location channel docs + subcollection of messages. |
| `trips` / `tripItems` | Owner-only; trip doc + subcollection of itinerary items with day/order. |
| `entitlements` | `{firebaseUid}` doc mirrored from RevenueCat webhook via Cloud Function. |
| `reports` | User/content reports — not publicly readable, moderator/admin only. |
| `blockedUsers` | Owner-only join collection. |
| `notifications` | Per-user notification feed, owner-only read. |
| `fcmTokens` | Owner-only, keyed by uid, used by Cloud Functions for delivery. |
| `geminiSearchCache` | Server-written cache of expensive discovery searches, keyed by location+query hash. |
| `aiUsageQuotas` | Per-user daily/monthly counters for Gemini search and optimization, server-write only. |
| `moderationQueue` | Buzz content flagged for review — moderator/admin only. |
| `analyticsAggregates` | Server-computed rollups (views/saves/clicks) — read scoped to business owner for their own data. |
| `adminAuditLogs` | Every privileged admin/moderator action — admin-only read, server-write only. |
| `appConfig` | Remote-configurable app settings not suited to Remote Config (e.g. category taxonomy). |
| `feedback` | User-submitted feedback — write by owner, read by admin. |
| `dataExportRequests` | Owner-created, server-processed, status + download link when ready. |
| `accountDeletionRequests` | Owner-created, server-processed. |

Geolocation: every geo-tagged document stores both a `GeoPoint` (source of
truth) and a `geohash` string field for prefix-range radius queries.

All private collections (`privateProfiles`, `savedItems`, `trips`/`tripItems`,
`reports`, `blockedUsers`, `notifications`, `fcmTokens`, `aiUsageQuotas`,
`moderationQueue`, `adminAuditLogs`, `dataExportRequests`,
`accountDeletionRequests`) are protected by Firestore security rules scoped to
the owning uid or to custom-claim-gated roles — never broadly readable/writable
by any authenticated user.

### 6.3 Firebase Storage

Buckets/paths for: user profile images, business logos, business cover images,
event images, special images, Buzz attachments, business verification
documents, temporary data-export files. Storage rules validate: request
auth uid matches the owning path segment (or role permits it), content-type is
an allowed image/document MIME type, and file size is under a per-category
cap (e.g. 5MB images, 15MB verification documents).

### 6.4 Firebase Cloud Functions

Trusted server-side logic for: Gemini requests, external event discovery,
itinerary optimization, Buzz moderation, RevenueCat webhooks, Stripe webhooks,
entitlement mirroring, FCM notification delivery, event reminders, expiration
jobs (auto-archiving past events/specials), account deletion, data exports,
business verification actions, protected analytics counters, and admin
actions. No privileged API key (Gemini, RevenueCat secret, Stripe secret) is
ever placed in the Android app — all such calls are proxied through callable/
HTTPS Cloud Functions guarded by App Check + Auth.

### 6.5 Gemini Integration

Called exclusively through Cloud Functions (or another secure Firebase-managed
server path) — never directly from the Android app. Used for:

- Extracting structured event data from grounded search results
- Summarizing event descriptions
- Categorizing events
- Detecting likely duplicate listings
- Optimizing itineraries
- Drafting editable business event/special descriptions
- Assisting with Buzz moderation

Gemini is **not** treated as a factual source of truth. Requirements:
structured JSON output; server-side validation of every response; source URLs
preserved and shown to users; dates, venues, and ticket links are never
invented — unknown values remain unknown, and a failed/empty search returns an
honest empty state rather than fabricated events. Per-user quotas apply (higher
for Pro, see §5), expensive searches are cached in `geminiSearchCache`, and
model usage is logged without unnecessary personal information.

---

## 7. Payment System

- **RevenueCat is the subscription-entitlement authority** — the single
  source of truth for whether a user's subscription is active.
- **Google Play Billing** handles Android in-app Pro purchases.
- **Stripe Billing**, connected through **RevenueCat Web**, handles
  web-originated subscriptions.
- **Firebase mirrors RevenueCat entitlements** into `entitlements/{uid}` for
  trusted backend authorization and analytics — the Android app never trusts a
  local `isPro` boolean; it reads the mirrored entitlement (or asks
  RevenueCat's SDK directly, then reconciles with the backend for anything
  privileged).
- RevenueCat secret keys and Stripe secret keys are never present in the
  Android app. Only a RevenueCat **public** Android SDK key is included in
  Android configuration.
- Stripe Checkout is not used inside the normal Android Pro paywall for
  digital features (Play Store policy compliance) unless a supported policy
  program is intentionally configured later.

### 7.1 Android purchase flow

```text
Android paywall
→ RevenueCat Android SDK
→ Google Play Billing
→ RevenueCat customer entitlement
→ RevenueCat webhook
→ Firebase Cloud Function
→ entitlements/{firebaseUid}
```

### 7.2 Optional web-originated subscription flow

```text
RevenueCat Web purchase flow
→ Stripe Billing
→ RevenueCat customer entitlement
→ RevenueCat webhook
→ Firebase entitlement mirror
→ Android app recognizes Pro
```

### 7.3 Subscription screen contents

LocalBuzz Pro heading; benefit list; monthly package; optional annual package;
store-provided price (never hard-coded); trial/introductory-offer text when
available; Subscribe button; Restore purchases; Manage subscription;
recurring-billing disclosure; privacy and terms links; existing-subscriber
state; billing-issue state (e.g. "There's a problem with your payment method").

---

## 8. Security Principles

- No secret API key in the Android app.
- No service-account file ever committed to the repository.
- No broad authenticated Firestore read/write rule ("if request.auth != null"
  as a blanket rule is disallowed).
- Users cannot grant themselves roles.
- Users cannot grant themselves Pro access.
- Users cannot verify their own businesses.
- Business owners/managers can modify only businesses they own or manage.
- Trips and saved items are owner-only (read and write).
- Reports are not publicly readable.
- Admin and moderator actions require custom claims and are re-validated on
  the backend (never trust a client-asserted role for a privileged write).
- Firebase App Check protects Firestore, Storage, Cloud Functions, and
  Gemini-related endpoints from unauthorized clients.
- Debug bypasses (e.g. App Check debug tokens, test role overrides) must never
  function in release builds.
- Sensitive user data (precise location history, private profile fields,
  payment identifiers) is excluded from Analytics events and Gemini prompts.

---

## 9. Offline and Reliability

- Firestore offline persistence enabled for cache-first reads.
- Home and Explore data cached for offline/stale viewing with honest
  "stale data" labeling (never presented as live).
- Trips remain fully readable offline; edits queue locally.
- Business drafts (events/specials being created) queue locally when offline
  and sync when reconnected.
- WorkManager handles retry of queued writes/uploads with backoff.
- Uploads (images, verification docs) show progress and are resumable/
  retryable.
- Create operations (event, special, trip, message, report) are idempotent —
  client-generated IDs prevent duplicate writes on retry.
- Network and authentication errors are surfaced with clear, actionable
  messaging — never silently swallowed.
- Backend errors never trigger fake/placeholder data; the UI shows an honest
  error or empty state instead.

---

## 10. Accessibility

- All interactive elements carry screen-reader labels (`contentDescription` /
  Compose semantics).
- Text and UI meet WCAG AA contrast minimums in both light and dark themes.
- Text scales with system font size settings (supports large accessibility
  sizes without clipping/truncation).
- Minimum 48dp touch targets throughout.
- Keyboard/focus navigation works for all interactive flows where applicable
  (forms, dialogs).
- No essential information is conveyed by color alone (status uses icon + text
  + color).
- Error messages are descriptive and specific, not generic ("Enter a valid
  email address" not "Invalid input").
- All form fields have accessible, visible labels.
