# LocalBuzz — iOS Build Plan

Companion to `PROJECT_STATE.md` (Android). This document is the authoritative
chunk plan for building the iOS client. Same convention as the Android build:
sequential numbered chunks, each with an exhaustive spec, a strict file-ownership
boundary, and a mandatory end-of-chunk **command-line verification** step
(`xcodebuild build`, `xcodebuild test`, SwiftLint) — not just written-and-assumed
code. Update this file's status table after every chunk and leave a
`NEXT_CHUNK_HANDOFF:` marker, same as `PROJECT_STATE.md`.

## Parity requirement (overrides default iOS conventions)

**The iOS app must look and behave identically to the Android app** — same
screens, same layout structure, same spacing/colors/copy/iconography, same
navigation flows, same state machines (loading/error/empty/availability
banners), same feature set. This is a **port**, not a HIG-native redesign.
SwiftUI is the implementation technology only; it does not license adapting
layouts to iOS conventions (no iOS-style large titles, no swipe-back
reinterpretation of Android's back stack, no SF Symbols substituted for
Android's actual icon set unless the icon asset itself is being ported 1:1,
no native `Picker`/`List` styling where Android uses a custom Compose
component with different visuals). Every chunk's Android source read is
therefore **mandatory, not optional-for-parity** — read the actual Compose
`Screen.kt` files (layout, spacing modifiers, colors, conditional rendering),
not just the `ViewModel`/`UseCase` layer. Two deviations are unavoidable and
pre-approved, nothing else:
1. **Sign in with Apple** — Apple requires offering it whenever another
   third-party sign-in (Google) is present; Android has no equivalent. Add it
   as an additional option on the existing sign-in screen, not a redesign of
   the screen.
2. **Platform system chrome** that SwiftUI cannot fully suppress (status bar,
   home indicator, system back-swipe gesture, keyboard accessory bar) —
   accept the platform default rather than fighting it, since Android has no
   equivalent surface to match against.
3. **Maps**: Android's Explore/Trips map screens use **Google Maps SDK**
   (`com.google.android.gms:play-services-maps`, confirmed in
   `EXPLORE.md` §6), not a generic map. Use **Google Maps SDK for iOS**
   (not MapKit) so markers, clustering, and map styling render identically
   across platforms — a MapKit substitution would visibly diverge (different
   basemap, marker rendering, gesture feel).

Where Android behavior itself is ambiguous or under-specified in the `*.md`
docs, the **Compose source is the source of truth**, not the doc prose — docs
can drift, code doesn't.

## Backend (zero divergence)

The Firebase backend (Firestore, Cloud Functions, Storage, rules) is **shared**
with Android — iOS is a new client against the same project, not a new
backend, and must produce the **same reads/writes** Android does: same
Firestore collection paths, same query shapes (filters, ordering, pagination
cursors, composite indexes reused as-is), same document schema on write, same
Cloud Functions callable names/payloads, same security-rules-implied
client behavior (e.g. the Chunk 6 Android decision to read
`status in ['published','cancelled','expired']` for saved events must be
replicated exactly, not re-derived). No chunk here writes or modifies a
Cloud Function or a Firestore rule for business logic. Several chunks add
iOS-specific **registration only** (APNs key upload to Firebase Console, Sign
in with Apple provider enabled in Firebase Auth, an iOS OAuth client ID for
Google Sign-In) — that's project configuration, not backend code.

---

## 0. Why chunks are sized the way they are

Each chunk below is scoped so a **fresh** Claude Code session (starting cold,
~200k token context) can read everything it needs, write the code, and run
verification without truncating context mid-chunk. Budget per chunk, roughly:

| Budget item | Approx tokens |
|---|---|
| This plan doc + relevant `*.md` spec doc(s) (see "Reads" per chunk) | 15k–30k |
| Full Android source read (Compose `Screen.kt` UI + `ViewModel`/`UseCase`/mapper) for the chunk's feature — required for pixel/behavior parity, not optional | 25k–50k |
| Generated Swift code + iteration/compile-error fixing | 60k–100k |
| Tool overhead (file reads, xcodebuild output, edits) | 20k–40k |
| Headroom | remainder |

Because parity requires reading full Compose UI files (not just the
ViewModel/UseCase layer), the Android-source-read budget is larger than a
typical "reference for inspiration" port would need — this is the main
reason chunks are scoped per-feature rather than per-layer. If a chunk's
combined spec-doc + full-UI-source read alone exceeds ~50k tokens (check
line counts before starting — `wc -l` the target Compose files), split it
into `9a`/`9b` by sub-screen rather than let one session run long, same rule
the Android build already follows implicitly for its lettered chunks
(Chunk F, etc.).

---

## Cross-cutting technical decisions (settled once, apply to every chunk)

- **UI**: SwiftUI (iOS 16 minimum — matches current App Store adoption curve;
  revisit only if a required API needs iOS 17+), used purely as a rendering
  layer to reproduce Android's exact Compose layouts — see "Parity
  requirement" above. Custom `ButtonStyle`/`ViewModifier`s replicate
  Android's exact card/chip/badge visuals rather than using stock SwiftUI
  component styling (`.buttonStyle(.bordered)`-type defaults look
  iOS-native, not LocalBuzz-native).
- **Maps**: Google Maps SDK for iOS (`GoogleMaps` SPM package), not MapKit —
  see "Parity requirement" above.
- **Architecture**: MVVM, mirroring the Android `ViewModel` → `UseCase` →
  `Repository` layering already established in `app/src/main/java/.../domain`
  and `.../data`. `ObservableObject` view models, `async/await` instead of
  Kotlin coroutines/Flow (use `AsyncStream`/`AsyncSequence` where Android uses
  `Flow`).
- **DI**: constructor injection + a lightweight composition root (no DI
  framework needed at this scale — matches the dependency graph size, avoids
  a Hilt-equivalent dependency for a single-target app). Revisit only if the
  graph grows unmanageable.
- **Backend SDKs**: Firebase iOS SDK (Auth, Firestore, Functions, Storage,
  Messaging, Analytics/Crashlytics if Android has them — confirm against
  `FIREBASE_SETUP.md`), RevenueCat iOS SDK, Google Sign-In iOS SDK, plus
  Sign in with Apple (see "Parity requirement" above — the one pre-approved
  addition).
- **Package manager**: Swift Package Manager (not CocoaPods) for all of the
  above.
- **Testing**: XCTest for unit tests (ViewModels, mappers, use cases);
  snapshot/UI tests only where a chunk's spec calls for verifying visual
  state machines (e.g. availability banners) rather than for everything.
- **Module ownership discipline**: same rule as Android's parallel chunk-agent
  model — each chunk's "You may create or modify only: ..." list is the real
  boundary. If iOS chunks run concurrently in the same working tree, expect
  `xcodebuild` to fail for reasons outside the current chunk's ownership;
  verify the failures are all in out-of-ownership files, document them, don't
  fix them.
- **Naming**: bundle ID `com.localbuzz.app` (iOS convention, matches Android
  applicationId so both platforms register cleanly against one Firebase iOS
  app / one App Store Connect + Play Console pairing).

---

## Chunk plan

| # | Title | Reads (spec docs) | Reads (Android source — full `Screen.kt` UI + ViewModel/UseCase/mapper, required for parity) | Ships |
|---|---|---|---|---|
| 1 | Xcode project foundation | This plan §"Cross-cutting"/"Parity requirement", `SETUP.md`, `FIREBASE_SETUP.md` | `app/build.gradle.kts`, `MainScreen.kt` (exact nav shell: tab order, icons, badges) | Xcode project, SPM deps pinned, `GoogleService-Info.plist` wired, tab-bar shell replicating `MainScreen.kt` exactly (5 tabs per `APP_SPEC.md` §3.1), CI-runnable `xcodebuild build` |
| 2 | Design system & tokens | `APP_SPEC.md` §1 (Brand/tokens) | `core/designsystem/` in full — `Color.kt`, `Type.kt`, `Shape.kt`, `AsyncImageCard.kt`, and every other component in that package (every downstream chunk depends on these matching exactly) | SwiftUI `Color`/`Font`/corner-radius tokens copied 1:1 from Android's values, dark mode, reusable `AsyncImageCard` pixel-matched to Android's, Dynamic Type support (iOS equivalent of the Android 200%-scale requirement) |
| 3 | Data model & Firestore client layer | `DATA_MODEL.md`, `SECURITY.md` | `domain/model/`, `data/mapper/*.kt`, `data/repository/*Impl.kt` in full — including query construction (`.whereEqualTo`, `.orderBy`, pagination cursors) so iOS issues identical Firestore queries | Swift `Codable` domain models, Firestore document mappers, repository protocols + implementations producing byte-identical queries to Android, no UI yet |
| 4 | Authentication & onboarding | `AUTH_SETUP.md`, `APP_SPEC.md` §2–3 (roles, nav graph) | `feature/auth/` and onboarding package in full (every screen + ViewModel) | Sign in with Apple (pre-approved addition), Google Sign-In, email/password, email verification, password reset, full onboarding flow (name/photo, location, radius, interests, personal details, notifications, completion) — every screen matching Android layout exactly |
| 5 | Home feed | `HOME_FEED.md` | `feature/home/` in full (`HomeScreen.kt` + `HomeViewModel.kt` + card/rail components) | Home screen pixel-matched to Android: location selector, greeting, category chips, horizontal rails, notification bell |
| 6 | Explore | `EXPLORE.md` | `feature/explore/` in full, including `ExploreCardSupport.toMapMarkers()` | Search, filters, list results, map results via Google Maps SDK for iOS (see "Parity requirement") matched to Android's marker/clustering behavior |
| 7 | Detail screens & saved items | `DETAIL_SCREENS.md`, `DEEP_LINKS.md` | `feature/details/` and `feature/saved/` in full | Event/Special/Business detail screens, availability-state banners, verification badges, saved-items tabs, Universal Links (iOS equivalent of Android App Links) |
| 8 | Business management | `BUSINESS_MANAGEMENT.md` | `feature/business/` in full | Business registration, content management (events/specials), manager access |
| 9 | Trips | `TRIPS.md`, `GEMINI_ITINERARY_OPTIMIZATION.md` | `feature/trips/` in full (excluding `discovery/`, see Chunk 10) | Trip list/create/detail, find-events flow, map, Gemini itinerary optimization UI |
| 10 | Gemini event discovery | `GEMINI_EVENT_DISCOVERY.md` | `feature/trips/discovery/` in full | External event discovery flow (may fold into Chunk 9 if combined UI-source line count is small — check with `wc -l` before splitting) |
| 11 | Buzz | `BUZZ.md` | `feature/buzz/` in full (if present under that path — confirm exact location first) | Channel, threads/replies, report flow, subscription gate UI |
| 12 | Billing (RevenueCat + Pro gating) | `REVENUECAT_ANDROID.md` (the exact contract to replicate — entitlement checks, product IDs, gating logic), `REVENUECAT_WEB_SETUP.md`, `STRIPE_SETUP.md` | `core/billing/revenuecat/*` in full, plus every subscription-gate UI usage site | RevenueCat iOS SDK integration, App Store product configuration, entitlement-gated UI identical to Android's client-only entitlement model |
| 13 | Notifications | `NOTIFICATIONS.md` | notification repositories/ViewModels + the notification list screen in full | APNs registration, FCM-over-APNs wiring, notification list screen pixel-matched to Android, deep-link-on-tap into Main |
| 14 | Account, privacy & admin-adjacent user screens | `ACCOUNT_PRIVACY.md`, relevant parts of `ADMIN_OPERATIONS.md` (only if the app has any in-app admin/moderator surface, not the backend console) | `feature/account/` in full | Profile, privacy/security settings, delete account, help — matched screen-for-screen |
| 15 | Analytics & engagement wiring | `ANALYTICS_AND_CONFIG.md`, `ENGAGEMENT_ANALYTICS.md` | `EngagementRepository` and every call site | `recordEngagement` fire-and-forget calls wired through every save/share/directions action, matching Android's Chunk 6 pattern exactly |
| 16 | Polish, accessibility, App Store submission prep | `APP_SPEC.md` §1 (accessibility row) | n/a (this chunk is iOS-only surface: App Store Connect, not a screen port) | VoiceOver pass, Dynamic Type edge sizes, launch screen, App Store Connect metadata/screenshots, privacy nutrition label (maps to `ACCOUNT_PRIVACY.md`/`SECRETS.md` data-collection facts), TestFlight build |

Chunks 1–4 are strictly sequential (foundation → design tokens → data layer →
auth, each depends on the prior). Chunks 5–15 can run as parallel chunk-agent
sessions once Chunk 4 lands, same as Android's model — but note real
cross-chunk dependencies: Chunk 7 (detail screens) needs Chunk 3's models and
Chunk 5/6's navigation destinations to link into; Chunk 12 (billing) gates UI
that Chunks 9/11 build, so land billing's *entitlement-check protocol* (not
full RevenueCat wiring) as part of Chunk 3 or 4 so downstream chunks have
something to call against without a hard ordering dependency.

---

## Per-chunk deliverable checklist (apply to every chunk)

1. Xcode project builds clean: `xcodebuild -scheme LocalBuzz build`.
2. Unit tests pass: `xcodebuild -scheme LocalBuzz test` (or `swift test` if
   pure-Swift packages are split out).
3. SwiftLint clean (or documented pre-existing violations outside this
   chunk's ownership).
4. No changes outside the chunk's declared file-ownership list.
5. A dated entry appended to this file's "Chunk log" section below, in the
   same style as `PROJECT_STATE.md`: what shipped, exact pass/fail counts,
   known issues, `NEXT_CHUNK_HANDOFF:` text for the next session.

---

## Chunk log

### Chunk 1 — Xcode project foundation (2026-08-11)

**Status: source written, build verification NOT run.** This session ran on
Windows, where neither Xcode nor `xcodebuild` exist — see `ios/README.md`
for the full explanation and the exact macOS steps to finish verification.

What shipped:
- `ios/project.yml` — an XcodeGen spec (the `.xcodeproj` itself is generated
  from this, not committed) pinning SPM dependencies: Firebase iOS SDK 11.15.0
  (Auth, Firestore, Storage, Functions, Messaging, Analytics, Crashlytics,
  RemoteConfig, AppCheck), GoogleSignIn-iOS 8.0.0, Google Maps iOS SDK 9.4.0,
  RevenueCat (purchases-ios) 5.24.0. Deployment target iOS 16, bundle ID
  `com.localbuzz.app`.
- `ios/LocalBuzz/App/LocalBuzzApp.swift` — SwiftUI `App` entry point, calls
  `FirebaseApp.configure()`.
- `ios/LocalBuzz/Core/Navigation/TopLevelDestination.swift` +
  `MainTabView.swift` — 5-tab shell (Home, Explore, Buzz, Trips, Account),
  exact order/tab-set from Android's `TopLevelDestination.kt` and
  `MainScreen.kt`. Each tab is a placeholder `Text` view with its own
  `NavigationStack` — a deliberate deviation from Android's single shared
  `NavHostController` flagged in a code comment for a later chunk to
  reconcile once cross-tab destinations (business management, subscription,
  saved items) need porting.
- Folder skeleton: `App/`, `Core/DesignSystem/`, `Core/Navigation/`, `Data/`,
  `Domain/`, `Feature/{Home,Explore,Buzz,Trips,Account}/` (empty except
  Navigation, ready for Chunks 2–14).
- `ios/LocalBuzzTests/TopLevelDestinationTests.swift` — unit tests for tab
  order/titles.
- Minimal `Assets.xcassets` (empty `AppIcon`/`AccentColor` stubs — no real
  1024×1024 icon yet, that's Chunk 16), `.swiftlint.yml`, root `.gitignore`
  updated for `GoogleService-Info.plist` / generated Xcode project artifacts.
- `ios/README.md` — macOS setup/build/test instructions (`xcodegen generate`,
  Firebase config placement, `xcodebuild`/`swiftlint` commands).

**Known issues / unverified:**
1. `xcodebuild build` has never been run against this — no macOS available
   in the authoring session. Must be run on a Mac before Chunk 2 starts;
   fix whatever it surfaces first.
2. `swiftlint` has never been run against this for the same reason.
3. No real `GoogleService-Info.plist` exists — an iOS app hasn't been
   registered in the Firebase Console yet (see `ios/README.md` §Firebase
   config). The app will not actually launch against real Firebase until
   that's done, though it should still *compile* without it (Firebase SDKs
   are linked but `FirebaseApp.configure()` will only fail at runtime, not
   build time, if the plist is missing — this assumption itself needs
   confirming on first real build).
4. Package version pins (Firebase 11.15.0, GoogleSignIn 8.0.0, GoogleMaps
   9.4.0, RevenueCat 5.24.0) were chosen as reasonable current-as-of-writing
   versions, not verified against Xcode's actual SPM resolver — expect to
   bump them on first `xcodegen generate` + package resolution if a version
   is unavailable or has a transitive conflict.
5. No app icon or launch screen asset yet (placeholder catalog only) — fine
   for simulator debug builds, blocks Chunk 16 (App Store submission) until
   real assets exist.

**NEXT_CHUNK_HANDOFF:** Before starting Chunk 2 (Design system & tokens) —
or any other chunk — **run Chunk 1's verification on a real Mac first**:
`cd ios && xcodegen generate && xcodebuild -scheme LocalBuzz -destination
'generic/platform=iOS Simulator' build`, fix whatever surfaces, run
`swiftlint`, launch in Simulator to confirm the 5 tabs render/switch, then
update this log entry's status to verified with the real pass/fail result
before treating Chunk 1 as done. Only then proceed to Chunk 2 per
`IOS_CHUNK_STEPS.md`.

### Chunk 2 — Design system & tokens (2026-08-11)

**Status: source written, build verification NOT run — same constraint as
Chunk 1.** This session also ran on Windows (no Xcode/`xcodebuild`
available). Per an explicit decision this session, Chunk 2 proceeded without
waiting for Chunk 1's still-outstanding Mac verification; **both chunks now
need to be verified together on a real Mac** before Chunk 3 starts.

What shipped (all under `ios/LocalBuzz/Core/DesignSystem/`):
- `Color/Color+LocalBuzz.swift` — every token from Android's `Color.kt`
  transcribed as exact hex values, plus the semantic light/dark pairings from
  `Theme.kt`'s `LocalBuzzLightColorScheme`/`LocalBuzzDarkColorScheme`, using
  a `Color(light:dark:)` initializer backed by a `UIColor` dynamic provider
  (resolves via `UITraitCollection.userInterfaceStyle`, the SwiftUI/UIKit
  equivalent of Compose's light/dark `ColorScheme` selection).
- `Typography/Font+LocalBuzz.swift` — every named role from `Typography.kt`'s
  `LocalBuzzTextStyles`, with identical base point sizes/weights (sp and pt
  are both density-independent, so this is a direct numeric copy per
  `IOS_CHUNK_STEPS.md`'s note). Each style scales for Dynamic Type via
  `UIFontMetrics(forTextStyle:).scaledFont(for:)` against the closest
  matching `UIFont.TextStyle`, plus M3-role-named aliases
  (`titleMedium`, `bodyLarge`, etc.) so ports that think in Kotlin's M3 terms
  can cross-reference directly.
- `Theme/Shape+LocalBuzz.swift` — corner-radius scale from `Shape.kt`
  (8/16/24pt, 1:1 numeric copy) plus `RoundedRectangle` static members
  (`.localBuzzSmall/Medium/Large`) and the pill/stadium shape as `Capsule()`.
- `Theme/Dimens+LocalBuzz.swift` — spacing scale and the 48pt minimum touch
  target from `Dimens.kt`.
- `Icon/LocalBuzzIcons.swift` — every icon from `LocalBuzzIcons.kt` mapped to
  its closest SF Symbol by meaning (not shape) — SF Symbols is the built-in
  iOS equivalent of Android's locally-bundled Material icon set, so no new
  bundled asset dependency was introduced.
- Every component in `core/designsystem/component/`: `AsyncImageCard`,
  `ConfirmationDialog` (ported as a `View` extension —
  `.localBuzzConfirmationDialog(...)` — since SwiftUI alerts are presented
  via a modifier, not a freestanding view), `EmptyState`, `ErrorState`
  (debug details gated behind `#if DEBUG`), `FilterChipRow`, `LoadingScreen`,
  `LocalBuzzTextField` (with password-visibility toggle), `LocalBuzzTopBar`,
  `OfflineBanner`, `PrimaryButton`, `SecondaryButton`, `SectionHeader`,
  `SkeletonCard` (plain alpha-pulse animation, no shimmer library — same
  choice Android made).
- `DesignSystemCatalog.swift` — dev-only catalog screen showing every color
  swatch, type-scale sample, shape sample, and component side by side (light
  + dark `#Preview`s), for the visual QA step against Android.
- Updated Chunk 1's `TopLevelDestination.swift`/`MainTabView.swift` to
  replace their placeholder SF Symbols with `LocalBuzzIcons`
  filled/outlined pairs (Chunk 1 explicitly flagged this as deferred to
  Chunk 2) and tinted the tab bar with `LocalBuzzColors.primary`.
- `LocalBuzzTests/DesignSystemTests.swift` — spacing/corner-radius/
  touch-target numeric-parity tests, a hex-color round-trip test, and a
  tab-icon distinctness test.

**Known issues / unverified:**
1. Neither `xcodebuild build` nor `xcodebuild test` nor `swiftlint` has been
   run against this (or against Chunk 1) — no macOS available in this
   session either. Both chunks' verification is now a single combined task
   for the first Mac session.
2. `primaryContainer`/`secondaryContainer`/`tertiaryContainer` (and their
   `on*Container` pairs) are **approximated**, not ported — Android never
   hand-specifies these three Material 3 roles in `Color.kt`/`Theme.kt`;
   Compose fills them in from its own algorithmically-derived (HCT) baseline
   tonal palette, which isn't reproduced here. They're only used for
   `AsyncImageCard`'s placeholder backdrop tinting (not pixel-critical brand
   color) but should be visually compared against a running Android build
   per this chunk's verify step and adjusted if they read as off.
3. `LocalBuzzTopBar` is a plain SwiftUI view dropped into a screen's layout,
   not a native `.toolbar`/navigation-bar customization — matches how
   Android's `TopAppBar` composable is used inside a `Scaffold`, but means
   it won't get native large-title collapse behavior; revisit if a later
   chunk's screen needs that.
4. SF Symbol choices in `LocalBuzzIcons.swift` are best-effort semantic
   matches to Android's Material icons, not shape-matched — expect some
   visual drift per icon; flag any that read wrong during the visual QA
   step.
5. Accessibility verify steps (Dynamic Type to 200%+, dark mode resolution)
   were built to spec (`UIFontMetrics`-based scaling, trait-based dynamic
   colors) but **not actually exercised in Simulator** — needs real
   Accessibility Inspector / Larger Text settings testing on Mac.

**NEXT_CHUNK_HANDOFF:** Before starting Chunk 3 (Data model & Firestore
client layer) — **run both Chunk 1's and Chunk 2's verification on a real
Mac first**: `cd ios && xcodegen generate && xcodebuild -scheme LocalBuzz
-destination 'generic/platform=iOS Simulator' build`, then `xcodebuild
-scheme LocalBuzz -destination 'platform=iOS Simulator,name=iPhone 15' test`,
then `swiftlint`, then manually exercise `DesignSystemCatalog` in Simulator
(light + dark, Larger Text accessibility setting) side by side with an
Android screenshot or running emulator per token/component. Fix whatever
surfaces, update this log entry's status to verified with the real
pass/fail result, and only then start Chunk 3.

### Chunk 3a — Data model & Firestore client layer: foundational + Auth/User/Profile (2026-08-11)

**Status: source written, build verification NOT run — same constraint as Chunks 1–2 (this session also ran on Windows, no Xcode).** Additionally, **Chunk 3's own scope turned out far larger than the original per-chunk budget**: the full `domain/model/` + `data/mapper/*.kt` + `data/repository/*Impl.kt` read is 34 domain models, 22 mappers, and 27 repository implementations (~7,300 Kotlin lines) — several times this plan's own ~50k-token single-chunk guidance (§0). Per that guidance's own instruction ("split it into `9a`/`9b` by sub-screen rather than let one session run long"), Chunk 3 is split by domain area into lettered sub-chunks, the same pattern Android's build used for its own oversized chunks:

- **3a (this session)** — shared foundational types (`DomainResult`/`DomainError`, `GeoLocation`/`Address`, `CachedValue`, `NearbyMatch`/`NearbyQueryPage`), cross-cutting mapper/error-mapping/Firestore-support plumbing, and the Auth/User/Profile/Onboarding/AppConfig/Entitlement domain — the direct dependency of Chunk 4 (Authentication & onboarding).
- **3b (not started)** — Business/Event/Special/Explore geo-tagged content domain (`GeoQueryExecutor`, radius queries) — blocks Chunks 5, 6, 8.
- **3c (not started)** — Trips/Buzz/Engagement/Reports/Blocks domain — blocks Chunks 9, 10, 11, 15.
- **3d (not started)** — SavedItems/Notifications/FcmToken/Privacy/DataExport/AccountDeletion/Admin/ProfileImage domain — blocks Chunks 7, 13, 14.

What shipped (3a only), under `ios/LocalBuzz/`:
- `Domain/Error/DomainError.swift`, `DomainResult.swift` — Swift `enum` mirrors of Android's sealed `DomainError`/`DomainResult` (a plain `enum` with associated values instead of Swift's own `Result<T, Error>`, so call sites read identically to the Android source: `.success`/`.failure` cases, `.map`/`.onSuccess`/`.onFailure` helpers).
- `Domain/Model/`: `GeoLocation.swift` (+ `Address`), `CachedValue.swift`, `NearbyMatch.swift` (+ `NearbyQueryPage`/`NearbyQueryDefaults`), `AuthUser.swift` (+ `SignInMethod`, with a pre-approved `.apple` case), `AuthState.swift`, `EmailVerificationState.swift`, `UserAccount.swift` (+ `UserRole`/`AccountStatus`), `PublicProfile.swift`, `PrivateProfile.swift` (+ `NotificationPreferences`), `AccountSummary.swift`, `OnboardingProgress.swift` (+ `GenderOption`), `Entitlement.swift`, `AppConfig.swift`, `InterestCategory.swift`, `LocationSelection.swift` (+ `LocationSource`/`LocationAccuracyCategory`), `LocationPermissionState.swift` (+ `LocationFetchResult`) — field-for-field parity with the Android Kotlin sources.
- `Domain/Repository/`: `AuthRepository.swift`, `UserRepository.swift`, `AccountRepository.swift`, `AppConfigRepository.swift`, `EntitlementMirrorRepository.swift`, `PublicProfileRepository.swift` — Swift `protocol`s with `async`/`await` + `AsyncStream` in place of Kotlin's `suspend fun`/`Flow`. `AuthRepository` additionally declares `signInWithApple(...)` (no Android equivalent — the pre-approved parity deviation).
- `Data/Dto/`: `AddressDto.swift`, `UserAccountDto.swift`, `PublicProfileDto.swift`, `PrivateProfileDto.swift` (+ `NotificationPreferencesDto`), `EntitlementDto.swift` — `Codable` structs (using `@DocumentID`, `Timestamp`, `GeoPoint` from `FirebaseFirestore`'s built-in Codable support) matching Android's Firestore POJOs field-for-field, so both clients read/write byte-identical documents.
- `Data/Mapper/`: `CommonMappers.swift`, `FirebaseErrorMapper.swift`, `AuthUserMapper.swift`, `UserAccountMapper.swift`, `PublicProfileMapper.swift`, `PrivateProfileMapper.swift`, `EntitlementMapper.swift`, `AppConfigMapper.swift` — DTO↔domain conversions and write-map builders (`userAccountCreateMap`, `privateProfileUpdateMap`, etc.), preserving every null-handling/default-value/validation decision (radius bounds, interests cap, bio/display-name length caps, `supporterBadge` pinned `false`, `bio` omitted-not-nulled on onboarding completion) from the Kotlin source exactly.
- `Data/Firebase/FirestorePaths.swift`, `FirestoreSupport.swift`, `AuthSupport.swift` — path constants matching `FirestorePaths.kt` exactly, plus `firestoreCall`/`firestoreObserve`/`authCall` guards and `DocumentReference`/`Query.snapshotStream()` (an `AsyncThrowingStream` wrapping `addSnapshotListener`, the async/await equivalent of Android's `snapshotFlow()`).
- `Core/Firebase/FirebaseAvailability.swift` — not built in Chunks 1–2; added here since Chunk 3 is the first chunk that actually touches Firestore/Auth. See known issue #3 below for how this deviates from Android's build-time-flag version.
- `Data/Repository/`: `FirebaseAuthRepositoryImpl.swift` (incl. Sign in with Apple), `UserRepositoryImpl.swift` (incl. the `provisionUserIfMissing`/`completeOnboarding` Firestore transactions), `AccountRepositoryImpl.swift`, `PublicProfileRepositoryImpl.swift`, `AppConfigRepositoryImpl.swift`, `EntitlementMirrorRepositoryImpl.swift`.
- `LocalBuzzTests/Chunk3aDataModelTests.swift` — mapper round-trip tests (DTO→domain for `UserAccount`/`PublicProfile`/`PrivateProfile`/`Entitlement`/`AppConfig`), write-map field-presence/validation tests, `FirestorePaths` path-shape tests, `FirebaseErrorMapper` code-mapping tests, `DomainResult.map` tests.

**Known issues / unverified:**
1. **Nothing in this chunk (or Chunks 1–2) has been run through `xcodebuild build`/`test`/`swiftlint`** — no macOS available in any session so far. All three chunks' verification is now one combined task for the first real Mac session (see handoff below) — this is now a 3-chunk backlog, not 2.
2. **Firestore's Swift SDK transaction API has no confirmed `async`/`await`-native overload** at the pinned 11.15.0 version — `UserRepositoryImpl.runTransaction` bridges the completion-handler API via `withCheckedThrowingContinuation`. Verify on first build whether a newer async-native `runTransaction` exists and simplify if so.
3. **`FirebaseAvailability` collapses Android's two-state model (`isConfigured` = build-time flag, `isInitialized()` = runtime check) into one runtime check** (`FirebaseApp.app() != nil` for both) — Xcode/SPM has no direct equivalent of Gradle's `BuildConfig.FIREBASE_CONFIGURED` constant generation. Acceptable for now (both android states already collapse to the same practical answer for every current call site) but flagged for revisit if a later chunk needs a build-time-only signal (e.g. a debug scheme deliberately shipped without a plist).
4. **Firebase Auth `AuthErrorCode`/`FirestoreErrorCode.Code`/`FunctionsErrorCode`/`StorageErrorCode` case names in `FirebaseErrorMapper.swift` are written from documented SDK shape, not confirmed against the actual 11.15.0 headers** (no Xcode available to autocomplete/typecheck) — expect some case-name corrections on first build, same caveat Chunk 1 logged for its SPM version pins.
5. **Provider-ID strings in `AuthUserMapper.swift`** (`"password"`, `"google.com"`, `"apple.com"`) are matched as raw literals rather than SDK symbolic constants, to sidestep uncertainty about which constants (`EmailAuthProviderID`, etc.) the pinned SDK version actually exports — these string values themselves are stable, documented Firebase Auth provider identifiers, so this should not need correction even if the symbolic-constant approach would have compiled too.
6. **`XCTExpectFailure` is used in `Chunk3aDataModelTests.swift` to document (not verify) `precondition`-based validation** (oversized bio, out-of-range search radius) — Swift's `precondition` traps the process rather than throwing, and XCTest cannot catch a trap without a separate crash-test harness this chunk doesn't build. This differs from Android's `assertThrows<IllegalArgumentException>`, which can catch a Kotlin `require()` directly. Revisit with a real crash-test harness (or convert these validations to `throws` instead of `precondition`) if precise coverage of the failure path is needed later.
7. **3b/3c/3d are unwritten** — no Business/Event/Special/Trip/Buzz/Notification/SavedItem/Report/Block Swift source exists yet. Chunk 4 (Authentication & onboarding) can start once 3a is Mac-verified; Chunks 5+ that depend on 3b/3c/3d cannot start until those land.

**NEXT_CHUNK_HANDOFF:** Two things need to happen, in this order, before Chunk 4 starts:
1. **Mac-verify Chunks 1, 2, and 3a together**: `cd ios && xcodegen generate && xcodebuild -scheme LocalBuzz -destination 'generic/platform=iOS Simulator' build`, then `xcodebuild -scheme LocalBuzz -destination 'platform=iOS Simulator,name=iPhone 15' test`, then `swiftlint`. Fix whatever surfaces (expect real fixes needed per known issues #2 and #4 above), then update this log entry's status to verified with the real pass/fail result.
2. Chunk 4 (Authentication & onboarding) can then proceed using 3a's `AuthRepository`/`UserRepository`/`PublicProfileRepository` — it does not need 3b/3c/3d. **A separate future session should pick up Chunk 3b** (Business/Event/Special/Explore) per the split above, following the same `IOS_CHUNK_STEPS.md` Chunk 3 steps but scoped to that domain slice, before Chunks 5/6/8 can start; 3c and 3d likewise before Chunks 9–11/15 and 7/13/14 respectively.

### Chunk 4 — Authentication & onboarding (2026-08-11)

**Status: source written, build verification NOT run.** Same Windows/no-macOS
constraint as Chunks 1, 2, and 3a — this session also had no Xcode/`xcodebuild`
available. **This is now a 4-chunk verification backlog (1, 2, 3a, 4)** that
needs one combined Mac session before Chunk 5 (or any of 6–15) starts.

What shipped, under `ios/LocalBuzz/`:

- `Feature/Auth/`:
  - `AuthValidation.swift`, `AuthErrorMessages.swift` — pure validation rules
    and `DomainError -> String` mapping, 1:1 ports of `AuthValidation.kt`/
    `AuthErrorMessages.kt`. Kept chunk-local (not promoted to `Domain/Validation/`)
    per this chunk's file-ownership boundary — see "Known issues" #7.
  - `SessionCoordinator.swift` — sign-out wrapper, ported from
    `core/auth/SessionCoordinator.kt` minus the `OnboardingDraftStore` clear
    call (no iOS draft store exists yet — see #8).
  - `GoogleSignInController.swift` + `GoogleSignInButton.swift` — Google
    Sign-In iOS SDK wrapper reading the OAuth client ID off
    `FirebaseApp.app()?.options.clientID` (no Android-style runtime resource
    lookup needed on iOS), surfaced as `GoogleSignInResult` mirroring
    Android's `GoogleSignInResult` sealed interface.
  - `AppleSignInController.swift` + `AppleSignInButton.swift` — new, iOS-only
    (the one pre-approved parity deviation): nonce generation/SHA-256 hashing,
    `ASAuthorizationController` delegate wrapper, wired against Chunk 3a's
    already-declared `AuthRepository.signInWithApple(...)`. Placed only on
    `SignInView` (see below for the Welcome-screen placement decision).
  - `WelcomeView.swift` (+ `AuthPlaceholderView` for Terms/Privacy stand-ins),
    `SignInView.swift`/`SignInViewModel.swift`, `CreateAccountView.swift`/
    `CreateAccountViewModel.swift`, `ResetPasswordView.swift`/
    `ResetPasswordViewModel.swift`, `VerifyEmailView.swift`/
    `VerifyEmailViewModel.swift`, `AccountStatusView.swift`/
    `AccountStatusViewModel.swift` — 1:1 ports of every Kotlin screen in
    `feature/auth/`, same fields, same validation copy, same button/loading
    states, using Chunk 2's `LocalBuzzTopBar`/`LocalBuzzTextField`/
    `PrimaryButton`/`SecondaryButton` (not native `.navigationTitle`, to match
    Android's `Scaffold(topBar = LocalBuzzTopBar(...))` exactly) and an
    `.alert` in place of Android's `Snackbar` for transient errors.
  - `AuthFlowView.swift` — `NavigationStack`/`NavigationPath` coordinator
    mirroring `authGraph()` (`feature/auth/AuthNavigation.kt`): Welcome ->
    {CreateAccount, SignIn}; SignIn -> {ResetPassword, CreateAccount};
    CreateAccount -> {SignIn}.
- `Feature/Onboarding/`:
  - `OnboardingValidation.swift`, `OnboardingStep.swift` (+ chunk-local
    `NotificationPermissionState`) — 1:1 ports of `OnboardingValidation.kt`/
    `OnboardingStep.kt`, including the exact skip matrix (Name/Photo and
    Location non-skippable; Search Radius/Interests/Optional
    Details/Notifications skippable; Review/Completion non-skippable).
  - `OnboardingLocationService.swift` — new (not part of Chunk 3a): a
    `CoreLocation`/`CLGeocoder`-backed equivalent of Android's
    `LocationRepository`, plus a real (not stubbed) geohash encoder. See
    "Known issues" #7 for why this was kept chunk-local instead of promoted
    to `Domain/Repository/`.
  - `OnboardingProfileImageUploader.swift` — new, `FirebaseStorage`-backed
    equivalent of Android's `ProfileImageRepository` (`users/{uid}/profile/{uuid}.jpg`,
    matching `DATA_MODEL.md` §10). Same chunk-local reasoning as above.
  - `OnboardingViewModel.swift` — single shared view model for all 8 steps
    (the SwiftUI equivalent of Android's nav-graph-scoped Hilt `ViewModel`),
    1:1 port of `OnboardingUiState.kt`/`OnboardingViewModel.kt`'s state shape,
    `canContinue` per-step logic, location search debounce, and the
    `completeOnboarding()` write sequence (photo upload if needed, then
    `UserRepository.completeOnboarding(...)`). **Known simplification**: no
    persisted draft store — see "Known issues" #8.
  - `OnboardingStepScaffold.swift` — 1:1 port of `OnboardingStepScaffold.kt`
    (progress bar, title/subtitle, content, Back/Continue-or-Skip row).
  - `NamePhotoView.swift` (uses `PhotosPicker`, iOS's Photo Picker
    equivalent — no broad photo-library permission, matching Android's
    `PickVisualMedia` contract), `LocationView.swift`, `SearchRadiusView.swift`
    (+ a small local `FilterChip` control), `InterestsView.swift`,
    `OptionalDetailsView.swift` (native `DatePicker` sheet for date of
    birth), `NotificationsView.swift` (`UNUserNotificationCenter` permission
    request), `ReviewView.swift`, `CompletionView.swift` — 1:1 ports of every
    Kotlin onboarding screen, same copy, same field sets, same skip
    affordances.
  - `OnboardingFlowView.swift` — `NavigationStack` coordinator mirroring
    `onboardingGraph()` (`feature/onboarding/OnboardingNavigation.kt`),
    owning the single shared `OnboardingViewModel`.
- `Core/Navigation/` (extended, not redesigned, per this chunk's allowed
  scope):
  - `AppStartDestination.swift` — 1:1 port of the Kotlin enum
    (`core/navigation/AppStartDestination.kt`).
  - `AppStartResolver.swift` — 1:1 port of `AuthAppStartStateRepository.kt`'s
    resolution logic: composes `AuthRepository.observeAuthState()` with
    `UserRepository.observeUserAccount(uid:)` into one `AppStartDestination`,
    same routing table (suspended/disabled -> account status, deletion
    pending -> deletion pending, onboarding-incomplete -> onboarding,
    otherwise -> main; auth errors fail open to Authentication rather than
    hang on Loading). This **is** the "fresh custom claims" resolution
    `APP_SPEC.md` §3.2 describes — it re-resolves on every live
    `observeUserAccount` emission, not just once at cold start.
  - `SplashView.swift` — 1:1 visual port of `SplashScreen.kt`.
  - `RootView.swift` — new top-level switcher (Splash -> Auth/Onboarding/
    Main/AccountStatus), replacing Chunk 1's direct `MainTabView()` root.
  - `AppDependencies.swift` — new, minimal composition root (no chunk before
    this one had wired the Chunk 3a repository *implementations* to anything)
    constructing `AuthRepository`/`UserRepository` and handing them down via
    `.environmentObject`.
  - `App/LocalBuzzApp.swift` — **one-line change**, `MainTabView()` ->
    `RootView()`. Technically outside this chunk's literal file-ownership
    list (`App/` isn't `Feature/Auth`, `Feature/Onboarding`, or
    `Core/Navigation`), but without it none of this chunk's routing logic is
    ever reached — treated the same way Chunk 3a treated a narrow,
    documented, necessary boundary extension.
- `LocalBuzzTests/Chunk4AuthOnboardingTests.swift` — hand-written
  `AuthRepository`/`UserRepository`/`OnboardingLocationService`/
  `OnboardingProfileImageUploader` fakes (matching `Chunk3aDataModelTests`'s
  plain-Swift-fakes convention, no mocking library), covering:
  `AuthValidation`/`OnboardingValidation` rules, `DomainError.toAuthErrorMessage()`
  samples, `SignInViewModel`/`CreateAccountViewModel`/`ResetPasswordViewModel`/
  `VerifyEmailViewModel` state transitions and error mapping (including
  Google-cancellation-is-never-an-error), and `OnboardingViewModel` skip
  logic (Name/Location block Continue even though skippable steps don't),
  interest toggling, step clamping, and completion success/failure paths.

**Key porting decisions:**

1. **Apple Sign-In button placement**: added only to `SignInView`, not
   `WelcomeView` or `CreateAccountView`. Android's Welcome screen has no
   third-party sign-in button at all (Google only appears on Sign In/Create
   Account); "placed consistently with where Google's button sits" therefore
   reads as Sign In only, since Create Account is explicitly excluded by
   `IOS_CHUNK_STEPS.md` step 4's "Welcome/Sign-in screen only" wording and
   Welcome has no Google button to sit consistently beside.
2. **Errors as `.alert` instead of `Snackbar`**: Android's transient-error
   pattern (`SnackbarHost`) has no direct SwiftUI equivalent that isn't
   either a third-party dependency or a bespoke toast view; `.alert` is the
   built-in primitive closest to "surface an error, dismiss on
   acknowledgment" without inventing new chrome. Field layouts themselves are
   unchanged.
3. **`LocalBuzzTopBar` over `.navigationTitle`**: every auth screen with an
   Android `Scaffold(topBar = LocalBuzzTopBar(...))` uses the ported
   `LocalBuzzTopBar` component (with `.navigationBarBackButtonHidden(true)`
   to suppress the native bar), not SwiftUI's native title bar — matches
   Chunk 2's documented intent for that component exactly.

**Known issues / unverified:**

1. **No `xcodebuild build`/`test`/`swiftlint` run** — no macOS available in
   this session, same as every prior chunk. This chunk's code has not been
   compile-checked at all.
2. **Sign in with Apple's Firebase Console + Xcode Signing & Capabilities
   steps are NOT done** — enabling the Apple provider in Firebase Auth
   (`Authentication -> Sign-in method -> Apple`) and adding the "Sign in with
   Apple" capability in Xcode's Signing & Capabilities tab both require
   Xcode/Console access this session doesn't have. The Swift code path
   (`AppleSignInController`, `FirebaseAuthRepositoryImpl.signInWithApple`
   from Chunk 3a) is real and complete, but Sign in with Apple will not
   actually work at runtime until both Console/Xcode steps are done — same
   pattern Chunk 1 logged for `GoogleService-Info.plist`.
3. **Google Sign-In is not live-tested** — same caveat `AUTH_SETUP.md` §8
   documents for Android: no real Firebase project, no registered iOS OAuth
   client, and Google's real identity flow can't be simulated. Treat as
   "code-complete, blocked on Console access," not "tested."
4. **`GIDSignIn.sharedInstance.signIn(withPresenting:)`'s exact async
   signature is unconfirmed** — `GoogleSignInController.swift` calls it with
   `try await`, written from the GoogleSignIn-iOS SDK's documented shape, but
   this hasn't been compile-checked against the pinned 8.0.0 version (same
   category of uncertainty Chunk 3a flagged for `AuthErrorCode` case names).
   Likewise `kGIDSignInErrorDomain`/`GIDSignInError.canceled` are
   best-effort symbol names, not confirmed. Verify and fix on first real
   build.
5. **`AppStartResolver`/`AppDependencies` Swift concurrency isolation is
   unverified** — `AppStartResolver` is `@MainActor`; `RootView.init()`
   constructs it synchronously in a plain (non-`@MainActor`-annotated) `init`.
   This is expected to work in practice (SwiftUI `View` initializers run on
   the main thread), but the exact actor-isolation diagnostics Swift 5.9+'s
   strict concurrency checking would produce here are unconfirmed without a
   real compiler. Fix whatever `-strict-concurrency` (if enabled by
   `project.yml`) surfaces first.
6. **`OnboardingLocationService`'s geohash encoder is a real, from-scratch
   implementation**, not ported from a specific Android file — Android's
   `Geohash.kt` is Chunk 3b's domain (geo-tagged content, not Auth/
   Onboarding), so it wasn't part of this chunk's mandatory reads. Standard
   base32 geohash algorithm, but not cross-checked bit-for-bit against
   Android's implementation; the Chunk 3b session should verify the two
   produce identical geohash strings for the same coordinates (both clients
   write geohash fields Firestore queries depend on, per `DATA_MODEL.md`).
7. **`AuthValidation`/`OnboardingValidation`/`OnboardingLocationService`/
   `OnboardingProfileImageUploader` were kept chunk-local under `Feature/Auth/`
   and `Feature/Onboarding/`** rather than promoted to `Domain/Validation/`,
   `Domain/Repository/`, and `Data/Repository/` — this chunk's file-ownership
   boundary excludes `Domain/`/`Data/` except for narrow, genuinely-missing
   `AuthRepository` additions, and these are net-new pure-logic/repository
   types Chunk 3a never shipped (3a's scope was Auth/User/Profile/Onboarding/
   AppConfig/Entitlement, not Location or Profile-Image-Upload). A later
   chunk (Chunk 14's location/radius settings and profile-photo edit, which
   need the same capabilities outside onboarding) should promote these to
   `Domain/Repository/`+`Data/Repository/` rather than re-implementing them.
8. **No persisted onboarding draft store** — Android's `OnboardingDraftStore`
   (DataStore-backed) survives process death/app restart mid-onboarding; this
   chunk's `OnboardingViewModel` holds state in memory only for the lifetime
   of `OnboardingFlowView`. A force-quit mid-onboarding loses progress (no
   data corruption, just a restart-from-Name/Photo UX regression). Flagged
   rather than silently accepted; add a persisted draft store in a later
   pass if this gap needs closing.
9. **`App/LocalBuzzApp.swift` was modified** (one line: `MainTabView()` ->
   `RootView()`) despite being outside this chunk's literal file-ownership
   list — necessary for any of this chunk's routing to actually run; see "Key
   porting decisions" section.
10. **Manual QA run-through (sign-up, sign-in, sign-out, password reset,
    full onboarding) was NOT performed** — no Simulator available on
    Windows. Required before this chunk can be marked verified, per
    `IOS_CHUNK_STEPS.md`'s Chunk 4 "Verify" step.

**NEXT_CHUNK_HANDOFF:** Before starting Chunk 5 (Home feed) — or any of
Chunks 6–15 — **run all four outstanding chunks' verification on a real Mac
first, together**: `cd ios && xcodegen generate && xcodebuild -scheme
LocalBuzz -destination 'generic/platform=iOS Simulator' build`, then
`xcodebuild -scheme LocalBuzz -destination 'platform=iOS Simulator,name=iPhone 15'
test`, then `swiftlint`, then manually run through sign-up, sign-in, sign-out,
password reset, and the full onboarding flow in Simulator, comparing each
screen against the Android app/screenshots per `IOS_CHUNK_STEPS.md`'s Chunk 4
verify step. Fix whatever surfaces (expect real fixes per "Known issues" #2–5
above), then update Chunks 1, 2, 3a, and this entry's status to verified with
the real pass/fail results. Only then:
- Chunk 5 (Home feed), Chunk 6 (Explore), Chunk 8 (Business management),
  Chunk 9 (Trips, needs Chunk 6's map), Chunk 11 (Buzz), Chunk 12 (Billing)
  can run as parallel chunk-agent sessions per `IOS_BUILD_PLAN.md`'s
  Chunks 5–15 note — but note Chunk 3b (Business/Event/Special/Explore
  domain) is still unwritten and blocks 5/6/8; Chunk 3c blocks 9–11/15; 3d
  blocks 7/13/14. Pick up 3b/3c/3d before their dependent chunks per Chunk
  3a's own handoff note.
- Chunk 7 (Detail screens & saved items) additionally needs Chunk 5 or 6 for
  a real navigation entry point.
- Chunk 15 (Analytics/engagement wiring) needs Chunks 5–14's call sites and
  should run last.

### Chunk 3b — Data model & Firestore client layer: Business/Event/Special geo-tagged content (2026-08-11)

**Status: source written, build verification NOT run — same Windows/no-Xcode constraint as every prior chunk.** This is now a **5-chunk verification backlog (1, 2, 3a, 4, 3b)** that needs one combined Mac session before Chunk 5 (or 6/8) starts.

**Scope narrowed from the original 3b split**: `IOS_CHUNK_STEPS.md`'s Chunk 3 steps listed 3b as covering `Business`/`Event`/`Special` + `BusinessRepository`/`EventRepository`/`SpecialRepository`/`ExploreRepository`/`BusinessManagementRepository`/`ExternalBusinessDiscoveryRepository`/`ExternalEventDiscoveryRepository` + the geo query machinery. A `wc -l` check on the four repository-impl files beyond Business/Event/Special/Explore (`BusinessManagementRepositoryImpl.kt` 427 lines, `ExternalBusinessDiscoveryRepositoryImpl.kt` 356 lines, `ExternalEventDiscoveryRepositoryImpl.kt` 281 lines, plus their protocol files — 1,447 Kotlin lines total) showed the same per-chunk budget problem Chunk 3a hit, and per `IOS_BUILD_PLAN.md` §0's own instruction, that slice is split out rather than crammed in:

- **3b (this session)** — `Business`/`Event`/`Special`/`BusinessVerificationRequest` domain models, DTOs, mappers; `Geohash`/`GeoDistance`/`GeoQueryExecutor`; `BusinessRepository`/`EventRepository`/`SpecialRepository` (protocols + impls) — the direct dependency of Chunk 6 (Explore) and Chunk 7/9's content reads.
- **3b-2 (not started)** — `BusinessManagementRepository`, `ExternalBusinessDiscoveryRepository`, `ExternalEventDiscoveryRepository` — blocks Chunk 8 (business management) and Chunk 10 (Gemini event discovery) specifically, not Chunk 6.
- `ExploreRepository`/`ExploreSearchDataSource`/`ExploreSearchQuery`/`ExploreFilters`/`ExploreSortOption` were **not** ported here either — `ExploreFilters`/`ExploreSortOption` depend on UI-facing enums (`ExploreResultType`, `ExploreDateFilter`, `ExplorePriceFilter`) that are part of the Explore *feature* state, not the data-model layer, and `IOS_CHUNK_STEPS.md`'s own Chunk 6 steps ("port filters and sort options exactly," full `feature/explore` package read) already assign that port to Chunk 6. Chunk 6 should port `ExploreRepository`'s thin orchestration (`ExploreRepositoryImpl.kt` is 67 lines — trivial once `BusinessRepository`/`EventRepository`/`SpecialRepository` exist) alongside its own filter/sort UI state, not as a separate data-layer chunk.

What shipped (3b only), under `ios/LocalBuzz/`:
- `Domain/Model/Business.swift` — `BusinessVerificationStatus`, `BusinessVerificationMethod`, `BusinessStatus`, `SocialLinks`, `OpeningInterval`, `DayHours`, `SpecialHoursOverride`, `BusinessHours`, `Business`, `BusinessVerificationRequestMethod`, `BusinessVerificationRequestStatus`, `BusinessVerificationRequest` — field-for-field parity with the Kotlin sources, every enum with a `.unknown` fallback via `fromValue(_:)` matching Android's `fromValue()` convention.
- `Domain/Model/Event.swift` — `EventCategory`, `CostType`, `Cost`, `SourceType`, `EventVerificationStatus`, `EventStatus`, `Event`.
- `Domain/Model/Special.swift` — `SpecialStatus`, `Special`.
- `Core/Location/Geohash.swift`, `GeoDistance.swift` — direct algorithmic ports of the base32 geohash encode/decode, 3x3-neighborhood `queryBounds`, and Haversine distance math (same precision-selection table, same prefix-range sentinel `"~"`, same epsilon-clamped pole handling).
- `Data/Firebase/GeoQueryExecutor.swift` — the concurrent bounded-query flow (`withThrowingTaskGroup` in place of Kotlin's `coroutineScope { async }`), preserving index-ordering of results (Swift task groups complete out of order, so each task tags its bound index and results are re-sorted before merging — a deliberate addition with no Android equivalent, since Kotlin's `map { async }.map { it.await() }` preserves order for free), same merge-by-ID/exact-distance-filter/sort/truncate pipeline, same "any bound cached => whole page reported cached" rule.
- `Data/Dto/BusinessDto.swift`, `EventDto.swift`, `SpecialDto.swift`, `BusinessVerificationRequestDto.swift` — `Codable` structs using `@DocumentID`/`Timestamp`/`GeoPoint`, matching Android's Firestore POJOs field-for-field.
- `Data/Mapper/BusinessMapper.swift`, `EventMapper.swift`, `SpecialMapper.swift`, `BusinessVerificationRequestMapper.swift` — DTO<->domain conversions and write-map builders (`businessCreateMap`, `businessDiscoveryCreateMap`, `eventCreateMap`, `eventDiscoveryCreateMap`, `specialCreateMap`, etc.), preserving every validation/default-forcing decision from the Kotlin source exactly (server-controlled fields forced to safe defaults, `require()` -> Swift `precondition()`, matching Chunk 3a's established convention for that translation).
- `Domain/Repository/BusinessRepository.swift`, `EventRepository.swift`, `SpecialRepository.swift` — protocols with `async`/`await` + `AsyncStream<DomainResult<CachedValue<T>>>` for the `observe*` methods (reusing Chunk 3a's `CachedValue`/`NearbyMatch`/`NearbyQueryPage`/`firestoreCall`/`firestoreObserve` plumbing unchanged).
- `Data/Repository/BusinessRepositoryImpl.swift`, `EventRepositoryImpl.swift`, `SpecialRepositoryImpl.swift` — Firestore-backed implementations issuing the same query shapes as Android (`whereField("status", ...)`, optional `category` equality filter, `GeoQueryExecutor` for radius queries, `.order(by:)`/`.limit(to:)` for business-scoped lists) — no filter/order clause added or dropped, so no new composite index is implied beyond what `firestore.indexes.json` already has.
- `Core/Navigation/AppDependencies.swift` — extended (per Chunk 4's own note that "Chunks 5+ are expected to extend this same object") with `eventRepository`/`specialRepository`/`businessRepository`, wired with `BusinessRepositoryImpl`'s `EventRepository`/`SpecialRepository` dependency.
- `LocalBuzzTests/Chunk3bDataModelTests.swift` — `Geohash` encode/decode/queryBounds tests, `GeoDistance` Haversine/radius-boundary/merge-dedup tests, mapper round-trip tests for `BusinessDto`/`EventDto`/`SpecialDto`/`BusinessVerificationRequestDto` (including unknown-enum-value fallback), and create-map tests (safe-default forcing, `XCTExpectFailure`-wrapped precondition-validation tests matching `Chunk3aDataModelTests`'s established convention for untestable Swift traps).

**Known issues / unverified:**
1. **Nothing in this chunk (or Chunks 1, 2, 3a, 4) has been run through `xcodebuild build`/`test`/`swiftlint`** — no macOS available in any session so far. This is now a 5-chunk verification backlog for the first real Mac session.
2. **`GeoQueryExecutor.swift`'s task-group index-tagging is a real behavioral addition, not just a syntax translation** — flagged explicitly since it's the one place this chunk's Swift concurrency model diverges structurally from a literal Kotlin translation (order-preservation is implicit in Kotlin's `List<Deferred<T>>.map { it.await() }`, explicit here). Low risk (final merge is by document ID + distance sort, not bound order) but worth a second look during Mac verification.
3. **3b-2 (BusinessManagementRepository/ExternalBusinessDiscoveryRepository/ExternalEventDiscoveryRepository) is unwritten** — Chunk 8 and Chunk 10 cannot start until a future session picks it up, following the same `IOS_CHUNK_STEPS.md` Chunk 3 steps scoped to that domain slice. Chunks 5, 6, 7, 9, 11, 12 do **not** depend on 3b-2.
4. **`ExploreRepository` and its filter/sort types are still unwritten**, deliberately deferred to Chunk 6 itself (see "Scope narrowed" above) rather than built here against not-yet-ported UI-state enums.
5. **DTO->domain mapping for required-but-possibly-absent Firestore fields (`Event.startAt`, `Special.startsAt`/`expiresAt`) uses `preconditionFailure`** on a missing value, matching Android's `requireNotNull(...) { "... is missing required ..." }` — same category of "traps rather than throws" divergence Chunk 3a flagged for `PrivateProfile`'s radius validation; not separately re-flagged per field here.
6. **`BusinessHours.toWriteMap()` is a new addition with no direct 3a precedent** (3a's mappers didn't need a nested-map write-encoder for a `Map<String, DayHours>`-shaped field) — written to match `businessDiscoveryCreateMap`'s Kotlin `hours?.toWriteMap()` call exactly; worth a close read during Mac verification since it's the most structurally complex write-map in this chunk.

**NEXT_CHUNK_HANDOFF:** Two things need to happen, in this order, before Chunk 6 (or 5/7/8/9) starts:
1. **Mac-verify Chunks 1, 2, 3a, 4, and 3b together**: `cd ios && xcodegen generate && xcodebuild -scheme LocalBuzz -destination 'generic/platform=iOS Simulator' build`, then `xcodebuild -scheme LocalBuzz -destination 'platform=iOS Simulator,name=iPhone 15' test`, then `swiftlint`. Fix whatever surfaces (expect real fixes per known issues #2 and #6 above, plus the whole backlog's prior known issues), then update all five chunk-log entries to verified with the real pass/fail results.
2. Chunk 6 (Explore) can then proceed using 3b's `BusinessRepository`/`EventRepository`/`SpecialRepository` — it does not need 3b-2. Chunk 6 additionally owns porting `ExploreRepository`/`ExploreSearchDataSource`/`ExploreFilters`/`ExploreSortOption` itself, per its own `feature/explore` package read (see "Scope narrowed" above). **A separate future session should pick up 3b-2** before Chunk 8 or Chunk 10 start.

### Chunk 6 — Explore (2026-08-11)

**Status: source written, build verification NOT run — same Windows/no-Xcode constraint as every prior chunk.** This is now a **6-chunk verification backlog (1, 2, 3a, 4, 3b, 6)** that needs one combined Mac session before Chunk 5/7/8/9 start. This session proceeded without waiting for that Mac session, per the same explicit precedent Chunk 2 set.

**Scope grew beyond the literal `feature/explore/` file-ownership list — a necessary boundary extension, not scope creep for its own sake**: Explore's Android source (`ExploreResultsScreen.kt`, `ExploreCardSupport.kt`, `ExploreViewModel.kt`) has a hard, load-bearing dependency on `feature.home.model.FeedItem` and `feature.home.component.{EventCard,SpecialCard,BusinessCard,FeedItemCard}` — none of which exist on iOS yet because **Chunk 5 (Home) has not run**. Rather than block Chunk 6 entirely on a Chunk 5 session that isn't scheduled, this session ported the specific Home pieces Explore's own Android source reads (`EXPLORE.md` §2: "Explore's result list/trending rail/map selected-card render the exact same `FeedItem` sealed model and `EventCard`/`SpecialCard`/`BusinessCard`/`FeedItemCard` Home already built"), following the same "narrow, documented, necessary boundary extension" precedent Chunk 3a set for `AppDependencies` and Chunk 4 set for `App/LocalBuzzApp.swift`. **A future Chunk 5 session should treat every file listed under "Home pieces" below as already shipped — read them, don't re-port them** — and only needs to build `HomeScreen`/`HomeViewModel`/`HomeSeeAllScreen`/the ranking usecases/the location controller that this chunk didn't touch.

What shipped, under `ios/LocalBuzz/`:

- **Home pieces** (boundary extension, see above) — `Feature/Home/Model/FeedItem.swift`; `Feature/Home/Format/{DistanceFormatter,PriceFormatter,EventCostFormatter,SpecialPriceFormatter,HomeDateTimeFormatter,BusinessHoursCalculator,HomeShareTextBuilder,CategoryDisplay,DisplayLabels}.swift`; `Feature/Home/Component/{DiscoveryCardParts,EventCard,SpecialCard,BusinessCard,FeedItemCard}.swift`; `Core/Common/{SafeUrl,ExternalIntents}.swift`. `CategoryDisplay.swift` is a **deliberately self-contained, distinctly-named** subset (icon+accent mapping only) of Android's `feature.trips.discovery.CategoryDisplay.kt`/`feature.business.discovery.CategoryDisplay.kt` — named `HomeCategoryIcon`, not `CategoryDisplay`, specifically so Chunk 8/9 porting those full Kotlin files later don't collide on a symbol name; they should call into `HomeCategoryIcon` rather than redefine it.
- **Location/SavedItems/Analytics plumbing** (also boundary extensions — Explore's `ExploreDestinationController`/`ExploreViewModel` need them and none existed yet):
  - `Domain/Repository/LocationRepository.swift` — promotes Chunk 4's chunk-local `OnboardingLocationService` protocol to `Domain/Repository/`, exactly per Chunk 4's own known-issue #7 ("a later chunk... should promote this... if it needs the same capability outside onboarding"). `DefaultOnboardingLocationService` (unchanged implementation) now conforms to both protocols.
  - `Domain/Model/SavedItem.swift`, `Domain/Repository/SavedItemRepository.swift`, `Data/Dto/SavedItemDto.swift`, `Data/Repository/SavedItemRepositoryImpl.swift` — save/unsave/observe, ported since Explore's result cards need working save buttons; no Chunk 3d session has shipped this yet.
  - `Core/Firebase/AnalyticsLogger.swift` — thin `Analytics.logEvent` wrapper, inert when Firebase isn't configured.
  - `Domain/Repository/LocationDiscoveryTrigger.swift` — a **stub protocol + `NoOpLocationDiscoveryTrigger`**, not a real port. Android's `ExploreViewModel` fire-and-forgets a weekly Gemini discovery trigger through `LocationDiscoveryTrigger`, which belongs to Chunk 10's domain and isn't written yet. Tracked here, not silently dropped — same "stub against a hardcoded false, tracked in the chunk log" pattern `IOS_BUILD_PLAN.md` already prescribes for Chunk 11's forward dependency on Chunk 12. Chunk 10 should replace `NoOpLocationDiscoveryTrigger` in `AppDependencies` with a real implementation.
  - `Core/Navigation/AppDependencies.swift` — extended with all of the above plus `exploreRepository`/`exploreDestinationController`/`recentSearchesStore`, per Chunk 4's "Chunks 5+ are expected to extend this same object" note.
- **Explore domain/usecase layer**, under `Domain/UseCase/Explore/` (mirroring Android's `domain.usecase.explore` package 1:1, a new top-level folder — no prior chunk needed one): `ExploreResultType`, `ExploreDateFilter` (+ `ExploreDateRanges`, a self-contained DST-safe day-range implementation since `HomeDateRanges` isn't ported yet — flagged for Chunk 5 to reconcile if it needs identical Today/Weekend math), `ExplorePriceFilter`, `ExploreSortOption`, `ExploreFilters`, `ExploreSearchQuery`, `QueryNormalizer`, `RecentSearchEntry`, `ExploreMapMarker`, `ExploreResultFilter`, `ExploreRelevanceScorer`, `ExploreResultSorter`, `ExploreResultsOutcome`, `ExploreRepository` (+ `ExploreSearchBundle`), `ExploreResultsBuilder`, `SearchAndFilterExploreResultsUseCase`, `ExploreDestinationController`.
- `Core/Search/ExploreSearchDataSource.swift` — protocol + `FirestoreExploreSearchDataSource`, composing 3b's `BusinessRepository`/`EventRepository`/`SpecialRepository` nearby-query methods rather than re-implementing geo queries, per `EXPLORE.md` §3.
- `Data/Repository/ExploreRepositoryImpl.swift` — concurrent per-collection fetch via Swift's `async let` (the structured-concurrency equivalent of Kotlin's `coroutineScope { async { } }`), only querying result types the filter actually asks for. Deliberately resolves an unmatched `category` id to `nil` (no filter), not `EventCategory.fromValue`'s `.unknown` fallback — matches Android's `entries.firstOrNull { ... }` exactly; using `.fromValue` here would have silently filtered every result out on a category-id mismatch instead of ignoring the filter.
- `Data/DataSource/Explore/{ExploreDestinationStore,RecentSearchesStore}.swift` — `UserDefaults`+`Codable`-backed (this codebase's local-only-state convention on iOS, standing in for Jetpack DataStore), same dedup/cap/never-store-exact-coordinates rules as Android.
- **Explore UI layer**, under `Feature/Explore/`: `ExploreUiState.swift`, `ExploreUiAction.swift`, `ExploreViewModel.swift` (`@MainActor` `ObservableObject`, one instance shared across every sub-screen via `@StateObject` at the flow root — the SwiftUI/`NavigationStack` equivalent of Android's back-stack-scoped `hiltViewModel`), `ExploreStateHandleStore.swift` (`UserDefaults`-backed — see Known Issues #4 for why this is a *stronger* restoration guarantee than Android's), `ExploreErrorMapping.swift`, `MapsAvailability.swift` (see Known Issues #2), `ExploreCardSupport.swift` (`toMapMarkers()`, `buildExploreFeedItemCallbacks`), `ExploreDiscoverBusinessesPrompt.swift`, `ExploreScreen.swift` (landing), `ExploreResultsScreen.swift`, `ExploreFiltersScreen.swift`, `ExploreDestinationScreen.swift`, `ExploreMapScreen.swift` + `ExploreGoogleMapView.swift` (a real `UIViewRepresentable`/`GMSMapView` wrapper — see Known Issues #2/#3), `ExploreNavigation.swift` (`ExploreFlowView`: `NavigationStack` + `NavigationPath` coordinator, same pattern Chunk 4's `AuthFlowView`/`OnboardingFlowView` established).
- `Core/Navigation/MainTabView.swift` — the Explore tab now renders `ExploreFlowView` instead of the Chunk 1 placeholder; Home/Buzz/Trips/Account tabs are untouched.
- `LocalBuzzTests/Chunk6ExploreTests.swift` — `QueryNormalizer` prefix-match tests, `ExploreFilters.activeCount` relevance-gating tests, `ExploreSortOption.availableFor` tests, `ExploreResultFilter` predicate tests (price/family/source-backed), `ExploreResultSorter`/`ExploreRelevanceScorer` ordering tests (recommended/nearest/price), `toMapMarkers` coordinate-exclusion and cap tests, `ExploreResultsBuilder` text-filter + per-collection-independent-failure tests (via a fake `ExploreSearchBundle`, no live Firestore), and `ExploreStateHandleStore` round-trip tests.

**Key porting decisions:**

1. **"Search this area" is button-gated, not auto-fired on every camera idle** — Android's `ExploreUiAction.SearchThisArea` also only fires on an explicit button tap (`hasMovedFromInitial` shows a button; the tap itself calls the action), and this port matches that exactly: `ExploreGoogleMapView`'s `onCameraMoved` closure only *reports* the settled center, `ExploreMapScreen` decides whether/when to actually call `.searchThisArea(...)`.
2. **Map markers use `UIColor.systemBlue/.systemOrange/.systemPurple`** as the closest stock equivalents to Android's `BitmapDescriptorFactory.HUE_AZURE/HUE_ORANGE/HUE_VIOLET` — `GMSMarker`'s `icon` API takes a `UIColor`-tinted default pin image, not Android Maps' HSV-hue float, so an exact hue match isn't directly expressible; visually closest stock color chosen instead.
3. **`ExploreDateRanges`/`HomeDateTimeFormatter`-adjacent date math was written directly** rather than blocked on a not-yet-ported `HomeDateRanges`/full `java.time`-equivalent utility — every function takes an explicit `TimeZone` and follows the same DST-safe "day boundary via `Calendar.startOfDay`, not raw arithmetic" approach Android's `ZonedDateTime`-based version uses.

**Known issues / unverified:**

1. **No `xcodebuild build`/`test`/`swiftlint` run** — no macOS available in this session, same as every prior chunk. This chunk's code (and the Home/Location/SavedItems/Analytics pieces it pulled forward) has not been compile-checked at all. This is now a 6-chunk verification backlog (1, 2, 3a, 4, 3b, 6).
2. **`GMSServices.provideAPIKey(_:)` is never called anywhere in this codebase** — Chunk 1 pinned the `GoogleMaps` SPM package but no chunk since has wired the actual API key call, which must happen once at app launch (in `LocalBuzzApp.swift`, alongside `FirebaseApp.configure()`) before any `GMSMapView` is instantiated or the map silently fails to render tiles. `MapsAvailability.isConfigured()` checks for a `GoogleMapsAPIKey` Info.plist entry as a stand-in signal, but **nothing currently reads that entry and calls `provideAPIKey`** — this chunk built the `GMSMapView` wrapper (`ExploreGoogleMapView.swift`) and the availability check, but not the launch-time wiring between them. A future session (or this chunk's own Mac-verification pass) must add that call plus the actual Info.plist entry per `ios/README.md`'s Firebase-config-style setup instructions, or map mode will show "Map setup required" indefinitely even with a valid key elsewhere.
3. **`ExploreGoogleMapView`'s exact `GMSMapView`/`GMSMarker`/`GMSCameraPosition` API shape is unconfirmed against the pinned 9.4.0 SDK** — written from documented API shape with no Xcode autocomplete/typecheck available, same category of uncertainty every prior chunk has flagged for its own SDK surface (Chunk 3a's `AuthErrorCode` case names, Chunk 4's `GIDSignIn` async signature). Verify and fix on first real build.
4. **`ExploreStateHandleStore` persists to `UserDefaults`, not a `SavedStateHandle`-equivalent scoped to a single navigation entry** — this is actually a *stronger* guarantee than Android's (survives a full app relaunch, not just process recreation while the OS still remembers the task), but it also means Explore's search/filter/sort state now persists indefinitely across sessions until the next save, which Android's `SavedStateHandle` also does in practice (it's `Bundle`-persisted too) — no behavioral gap, just flagged since the persistence *mechanism* differs from a literal Kotlin-to-Swift transliteration.
5. **Business discovery ("Can't find it?" prompt) and all cross-tab detail navigation (Event/Special/Business detail, Report) are stubbed with a "Coming soon" alert**, not real navigation — Chunk 7 (detail screens) and Chunk 8 (business management/discovery) haven't run yet. `ExploreUiAction.openEvent/.openSpecial/.openBusiness` still fire their analytics events correctly; only the navigation itself is a placeholder. Replace `ExploreFlowView`'s `openEvent`/`openSpecial`/`openBusiness`/`openReport`/`discoverBusinesses` closures with real navigation once those chunks land.
6. **`ExploreResultsBuilder`'s per-collection tests use a fake `ExploreSearchBundle` built by hand**, not a live/emulated Firestore query — matches this codebase's established "pure-logic unit tests don't spin up an emulator" convention, but means the actual Firestore query shapes (`GeoQueryExecutor` composition via `FirestoreExploreSearchDataSource`) are only exercised by Chunk 3b's own tests, not re-verified here.
7. **`HomeCategoryIcon`'s SF Symbol choices are best-effort semantic matches**, not shape-matched to Android's Material icons — same caveat Chunk 2 logged for `LocalBuzzIcons.swift` generally; flag any that read wrong during visual QA against a running Android build.
8. **`Core/Navigation/MainTabView.swift` was modified** (Explore tab now renders `ExploreFlowView`) — outside this chunk's literal `feature/explore/` file-ownership list in the strictest reading, but required for any of this chunk's screens to actually be reachable; same category of narrow, necessary, documented boundary extension Chunk 4 logged for `App/LocalBuzzApp.swift`.

**NEXT_CHUNK_HANDOFF:** Two things need to happen, in this order, before Chunk 5, 7, 8, or 9 starts:
1. **Mac-verify Chunks 1, 2, 3a, 4, 3b, and 6 together**: `cd ios && xcodegen generate && xcodebuild -scheme LocalBuzz -destination 'generic/platform=iOS Simulator' build`, then `xcodebuild -scheme LocalBuzz -destination 'platform=iOS Simulator,name=iPhone 15' test`, then `swiftlint`. Fix whatever surfaces (expect real fixes per Known Issues #2 and #3 above — the Google Maps API key wiring is very likely to block a real device/simulator map render even after the code compiles — plus the whole backlog's prior known issues), then manually run through search, filter, sort, list↔map toggle, marker tap, and "search this area" in Simulator per `IOS_CHUNK_STEPS.md`'s Chunk 6 verify step, comparing against the Android app. Update all six chunk-log entries to verified with the real pass/fail results.
2. **A future Chunk 5 (Home) session should read, not re-port,** everything listed under "Home pieces" above (`Feature/Home/Model/FeedItem.swift`, `Feature/Home/Format/*.swift`, `Feature/Home/Component/*.swift`, `Core/Common/{SafeUrl,ExternalIntents}.swift`) — it only needs to build `HomeScreen`/`HomeViewModel`/`HomeSeeAllScreen`/the ranking use cases/`HomeLocationController`/`HomeDateRanges` (and should reconcile that last one against this chunk's own `ExploreDateRanges`, see Known Issues #4's sibling note in "Key porting decisions" #3). Chunk 7 (detail screens) and Chunk 8 (business management/discovery) should replace `ExploreFlowView`'s placeholder navigation closures (Known Issues #5) with real navigation once they land. Chunk 10 (Gemini event discovery) should replace `NoOpLocationDiscoveryTrigger` in `AppDependencies` with a real implementation. **3b-2 is still unwritten** and still blocks Chunk 8/10 independently of this chunk.

### Chunk 5 — Home feed (2026-09-13)

**Status: source written, build verification NOT run — same Windows/no-Xcode constraint as every prior chunk.** This is now a **7-chunk verification backlog (1, 2, 3a, 4, 3b, 6, 5)** that needs one combined Mac session before Chunk 7, 8, or 9 start. This session proceeded without waiting for that Mac session, per the same explicit precedent Chunks 2 and 6 set.

**Built only what Chunk 6 hadn't already pulled forward**, per that chunk's own handoff note: `Feature/Home/Model/FeedItem.swift`, `Feature/Home/Format/*.swift`, `Feature/Home/Component/{DiscoveryCardParts,EventCard,SpecialCard,BusinessCard,FeedItemCard}.swift`, and `Core/Common/{SafeUrl,ExternalIntents}.swift` were read, not re-shipped.

What shipped, under `ios/LocalBuzz/`:

- `Domain/Time/HomeDateRanges.swift` — `next5DaysRange`/`weekendRange`/`overlaps`/`effectiveEndInstant`/`zoneForEvent`, a 1:1 port of Android's `domain.time.HomeDateRanges` using `Calendar`/`Date` instead of `java.time`. **Deliberately kept separate from Chunk 6's `ExploreDateRanges`**, not reconciled into it — Home's "This Weekend" (Friday 17:00 through Sunday 23:59:59, staying on the *current* weekend once started) is a different definition from Explore's plain Saturday–Sunday date filter, and Android itself keeps these as two separate types answering two different questions. Chunk 6's handoff note asking for reconciliation is resolved as "intentionally not reconciled," not silently skipped.
- `Feature/Home/Model/{SectionUiState,HomeCategoryChip,HomeOfflineState}.swift` — 1:1 ports of the three Android model files.
- `Feature/Home/Ranking/{HomeFeedRanker,RankHomeContentUseCase,SponsoredPlacementPolicy}.swift` — the full ranking formula, sponsored/organic partition-and-place, and the interest-category mapping, unit-testable with no Firestore/view-model in the loop (`Chunk5HomeTests.swift`).
- `Feature/Home/UseCase/{HomeLocationController,LoadHomeFeedUseCase}.swift` — the location/radius/recents orchestrator and the three-collection concurrent fetch (Swift `async let` in place of Kotlin's `coroutineScope { async }`).
- `Data/DataSource/Home/HomeLocationStore.swift` — `UserDefaults`-backed (this codebase's established local-only-state convention, replacing Android's DataStore-backed `AndroidHomeLocationStore`): active discovery location, radius, recents (capped at 5), selected category chip, last-successful-refresh timestamp.
- `Feature/Home/{HomeErrorMapping,HomeUiState,HomeViewModel,HomeScreen,HomeSeeAllScreen,HomeNavigation}.swift` + `Feature/Home/Component/{HomeLocationSheet,ReportDialog}.swift` — the coordinator `@MainActor ObservableObject` (mirroring Chunk 6's `ExploreViewModel` shape: one instance shared between `HomeScreen` and `HomeSeeAllScreen` via `HomeFlowView`'s `NavigationStack`/`NavigationPath`, the same per-tab coordinator pattern every prior chunk established), the full state shape, and the location-selector/report sheets — 1:1 ports of Android's `HomeViewModel`/`HomeUiState`/`HomeScreen`/`HomeSeeAllScreen`/`HomeNavigation`/`HomeLocationSheetContent`/`ReportDialog`.
- **`Domain/Model/Report.swift`, `Domain/Repository/ReportRepository.swift`, `Data/Dto/ReportDto.swift`, `Data/Repository/ReportRepositoryImpl.swift`** — Chunk 3c's territory (not yet run), ported here because Home's report sheet needs a real submit path — the same "necessary boundary extension" precedent Chunk 6 set for `SavedItem`. A future Chunk 3c session should treat these as already shipped, not re-port them.
- **`Core/Billing/EntitlementRepository.swift`** (`EntitlementRepository` protocol + `NoOpEntitlementRepository`) — Chunk 12's territory (not yet run), stubbed here because sponsored-content ranking needs an "is Pro active" signal — same stub pattern as Chunk 6's `NoOpLocationDiscoveryTrigger`. A future Chunk 12 session should replace `NoOpEntitlementRepository` in `AppDependencies` with the real RevenueCat-backed implementation.
- `Core/Navigation/AppDependencies.swift` — extended with `reportRepository`/`entitlementRepository`/`homeLocationStore`, per Chunk 4's "Chunks 5+ are expected to extend this same object" note.
- `Core/Navigation/MainTabView.swift` — the Home tab now renders `HomeFlowView` instead of the Chunk 1 placeholder; Explore/Buzz/Trips/Account tabs are untouched.
- `LocalBuzzTests/Chunk5HomeTests.swift` — `HomeFeedRanker` score-component tests (distance decay, neutral business time score, freshness floor, a maximal-score case), `SponsoredPlacementPolicy` placement/no-organic-displacement/ineligible tests, `HomeCategoryChip` section-visibility-rule tests, `HomeDateRanges` weekend/next-5-days/overlap/event-zone tests (including the Tuesday-vs-Saturday weekend-anchor cases), and `SectionUiState.fromItems` tests.

**Key porting decisions:**

1. **Report submission and "is Pro active" are real, not stubbed with a `// TODO`-equivalent** — unlike Chunk 6's `NoOpLocationDiscoveryTrigger` (a fire-and-forget side effect that's safe to no-op), Home's report flow is a user-facing feature this chunk's own spec (`IOS_CHUNK_STEPS.md` Chunk 5) doesn't mention but `HomeViewModel`'s Android source requires end-to-end, and ranking's Pro-eligibility check needs *some* answer, not an absence. Building the real (if currently always-false/always-no-op-backed) types was judged closer to parity than skipping the feature.
2. **`RefreshableScrollView` uses SwiftUI's native `.refreshable` modifier**, not a custom pull gesture — `PullToRefreshBox`'s Compose-specific `isRefreshing`-driven visual state has no direct SwiftUI equivalent; the system spinner manages its own visibility around the async closure instead.
3. **`HomeSection`'s five cases carry no associated data** (unlike Android's `enum class HomeSection`, which is identical in shape) — used directly as `Hashable` `NavigationPath` route data in `HomeRoute.seeAll(HomeSection)`.

**Known issues / unverified:**

1. **No `xcodebuild build`/`test`/`swiftlint` run** — no macOS available in this session, same as every prior chunk. This is now a 7-chunk verification backlog (1, 2, 3a, 4, 3b, 6, 5).
2. **Cross-tab navigation to Event/Special/Business detail (Chunk 7) and Notifications (Chunk 13) is stubbed with a "Coming soon" alert** — same placeholder pattern `ExploreFlowView` already established. Replace `HomeFlowView`'s `openEvent`/`openSpecial`/`openBusiness`/`openNotifications` closures with real navigation once those chunks land.
3. **`HomeViewModel` reads `Date()` directly rather than an injected clock** — Android's `HomeViewModel` takes a `Clock` constructor parameter specifically so tests can pin "now"; this port follows Chunk 6's `ExploreViewModel` precedent of not threading a clock abstraction through the view model (only the pure `HomeDateRanges`/`HomeFeedRanker` functions take an explicit `now`, which is what `Chunk5HomeTests.swift` actually exercises). A future pass could add an injectable clock to `HomeViewModel` itself if view-model-level time-dependent tests are needed later.
4. **`GMSServices.provideAPIKey`/Google Maps launch-time wiring gap from Chunk 6 (Known Issue #2) is unrelated to and unresolved by this chunk** — Home doesn't use Maps, so this chunk neither touches nor fixes it; still needs a future session or the Mac-verification pass.
5. **Manual QA run-through (location selector, category chips, all five rails, load-more, report flow, offline/stale banners) was NOT performed** — no Simulator available on Windows. Required before this chunk can be marked verified, per `IOS_CHUNK_STEPS.md`'s Chunk 5 verify step.
6. **`ReportDialog`'s reason list uses a plain `Button`+SF-Symbol radio-button look**, not a native `Picker`/`List` selection style — matches Android's custom `RadioButton` row rendering rather than an iOS-native list-selection control, per the parity requirement's "no native `Picker`/`List` styling where Android uses a custom Compose component" rule.

**NEXT_CHUNK_HANDOFF:** Before starting Chunk 7, 8, or 9 — **run all seven outstanding chunks' verification on a real Mac first, together**: `cd ios && xcodegen generate && xcodebuild -scheme LocalBuzz -destination 'generic/platform=iOS Simulator' build`, then `xcodebuild -scheme LocalBuzz -destination 'platform=iOS Simulator,name=iPhone 15' test`, then `swiftlint`, then manually run through Home's location selector, category chips, all five rails (including load-more and "See all"), report flow, and offline/stale banners in Simulator, comparing against the Android app per `IOS_CHUNK_STEPS.md`'s Chunk 5 verify step. Fix whatever surfaces, then update all seven chunk-log entries to verified with the real pass/fail results. Only then:
- Chunk 7 (Detail screens & saved items) can replace `HomeFlowView`'s and `ExploreFlowView`'s placeholder card-tap navigation with real destinations.
- Chunk 13 (Notifications) can replace `HomeFlowView`'s notifications-bell placeholder.
- Chunk 12 (Billing) should replace `Core/Billing/EntitlementRepository.swift`'s `NoOpEntitlementRepository` with the real RevenueCat-backed implementation, and resolve Chunk 11's own forward stub at the same time.
- A future Chunk 3c session should treat `Domain/Model/Report.swift`/`Domain/Repository/ReportRepository.swift`/`Data/Dto/ReportDto.swift`/`Data/Repository/ReportRepositoryImpl.swift` as already shipped.
- Chunk 8 (Business management), Chunk 9 (Trips, needs Chunk 6's map), Chunk 11 (Buzz) remain blocked on 3b-2/3c respectively, independent of this chunk.

### Chunk 8a — Business management: data layer (2026-09-22)

**Status: source written, build verification NOT run — same Windows/no-Xcode constraint as every prior chunk.** This is now an **8-chunk verification backlog (1, 2, 3a, 4, 3b, 6, 5, 8a)** that needs one combined Mac session before Chunk 7, 9, or 8b start.

**Scope narrowed on arrival, same reasoning Chunk 3 applied to itself.** Asked to start Chunk 8 (Business management), recon found the real Android feature (`BUSINESS_MANAGEMENT.md`) is far larger than this plan's original one-line Chunk 8 summary assumed: `feature/business/` alone is ~4,900 Kotlin lines across registration, a 6-step stepper, a dashboard, edit, verification, event/special editors, and analytics screens — before counting the write layer, and *separate* from a whole second feature (Gemini-powered Business Discovery, `feature/business/discovery/` + `data/datasource/businessdiscovery/`) that didn't exist when this plan was written and was never one of Chunk 8's original responsibilities. Per `IOS_BUILD_PLAN.md` §0's own splitting rule, this session scoped itself to just the data layer — the direct, mandatory dependency every Chunk 8 UI screen needs and the exact `3b-2` slice Chunk 3b's own handoff flagged as still unwritten (minus the two Gemini-discovery repositories, which belong with a future Chunk 10-adjacent session, not Chunk 8):

- **8a (this session)** — `BusinessManagementRepository` (protocol + impl): "my businesses" listing, business hours/location/status/profile-completeness writes, event/special edit-after-create/publish/unpublish/duplicate/soft-delete (client-generated deterministic IDs for idempotency, see `BUSINESS_MANAGEMENT.md` §2), media uploads, and analytics reads. This is `3b-2` narrowed to its business-management half only.
- **8b (not started)** — the actual Chunk 8 UI: registration stepper, My Businesses list, dashboard, edit business, verification request flow, event/special editors, analytics screen — everything `IOS_CHUNK_STEPS.md`'s Chunk 8 steps describe. Blocked on nothing further now that 8a exists.
- **3b-2 remainder (not started, not part of Chunk 8 at all)** — `ExternalBusinessDiscoveryRepository`/`ExternalEventDiscoveryRepository` (the Gemini-grounded discovery data layer) plus the `feature/business/discovery/` UI — this is genuinely Chunk-10-adjacent work (a new business-discovery counterpart to Gemini event discovery), not business management. Should become its own future chunk (a "Chunk 10b" or a renumbered addition to this plan), not folded into 8b.

What shipped, under `ios/LocalBuzz/`:

- `Domain/UseCase/Business/{EventFormValidation,SpecialFormValidation}.swift` — 1:1 ports of the Kotlin pure validators (title/description length, date ordering, cost/price sanity, ticket/redemption URL scheme, capacity/quantity-cap positivity, redemption-channel requirement), a new `Domain/UseCase/Business/` folder mirroring the `Domain/UseCase/Explore/` convention Chunk 6 established.
- `Data/DataSource/Business/BusinessManagementWriteMaps.swift` — every write-map builder `BusinessRepository`/`EventRepository`/`SpecialRepository` don't already cover (business location/status/profile-completeness updates, event/special edit-after-create/unpublish/soft-delete). Reuses `BusinessHours.toWriteMap()` from `BusinessMapper.swift` unchanged rather than duplicating it (that extension already existed there, needed for `businessDiscoveryCreateMap` back in Chunk 3b) — one fewer duplicate encoder than Android's own version, which kept a private copy since its file-ownership boundary didn't include `data/mapper/`.
- `Data/DataSource/Business/MyBusinessesDataSource.swift` — the owned-OR-managed merge-by-document-ID query (no Firestore cross-field `OR`), using `async let` for the two concurrent queries in place of Android's implicit-order `Deferred.await()` pair.
- `Data/DataSource/Business/BusinessAnalyticsDataSource.swift` — `analyticsDaily` document-ID-range read (`{entityType}_{entityId}_{startDate}` through `..._{endDateExclusive}`, the same prefix-range trick `Geohash.swift` uses) via `FieldPath.documentID()` + `.start(at:)`/`.end(before:)`, summing 14 counter fields client-side.
- `Data/DataSource/Business/BusinessMediaDataSource.swift` — logo/cover/event-image/special-image/verification-document uploads to the exact `storage.rules` paths, UUID filenames, client-side MIME/size pre-validation. Image downsampling uses `CGImageSourceCreateThumbnailAtIndex` (the iOS equivalent of Android's two-pass sampled `BitmapFactory` decode — both avoid fully decoding a large source image before shrinking it), then iterative JPEG-quality reduction (85% down to 50% in 10-point steps, same thresholds as Android). Upload progress bridges `StorageUploadTask`'s closure-based `.observe(.progress)` API into `async`/`await` via `withCheckedThrowingContinuation` — the same completion-handler-bridging pattern Chunk 3a's `UserRepositoryImpl.runTransaction` established.
- `Domain/Repository/BusinessManagementRepository.swift` + `Data/Repository/BusinessManagementRepositoryImpl.swift` — composes `BusinessRepository` (already fully ported in Chunk 3b/6 — `createBusiness`, `updateBusinessProfile`, `submitVerificationRequest`, `queryActiveBusinessesNear`, `getActive{Events,Specials}ForBusiness` all already existed, needing zero changes) with the four data sources above.
- `Core/Navigation/AppDependencies.swift` — extended with `businessManagementRepository`, per the established "Chunks 5+ extend this same object" convention.
- `LocalBuzzTests/Chunk8aBusinessManagementTests.swift` — `EventFormValidation`/`SpecialFormValidation` full coverage (title/description/date/cost/price/URL/capacity/quantity-cap/redemption-channel, both per-field and full-form), and `BusinessManagementWriteMaps` field-presence tests (partial-update maps only set provided fields, lifecycle maps set the right status string, `businessStatusTransitionMap` sets `publishedAt` only for the `active` transition). Matches this codebase's established convention of unit-testing pure logic only — the Firestore/Storage-calling data sources are exercised by manual QA + the Mac verification pass, not a live/emulated test here.

**Key porting decisions:**

1. **`getEventsForBusiness`/`getSpecialsForBusiness` take `[EventStatus]`/`[SpecialStatus]` (an array), not Android's `Set<EventStatus>`.** Order is irrelevant to the underlying `whereField(in:)` query either way; a `Set` would require adding `Hashable` conformance to Chunk 5's already-shipped `EventStatus`/`SpecialStatus` enums for this one call site, which read as a larger, less obviously-justified edit to a previous chunk's file than picking a collection type that needs no such edit. Flagged explicitly since it's the one place this chunk's Swift signature isn't a literal type-for-type mirror of the Kotlin source.
2. **`removeLogo`/`removeCover` use `NSNull()` as the map value**, matching Android's `mapOf("logoUrl" to null, ...)` passed to `.update(map)` exactly — this sets the field to a JSON `null`, not `FieldValue.delete()` (which would remove the field entirely). Same observable effect for every current reader (`Business.logoUrl: String?` decodes either a `null` value or a missing key to `nil`), but worth flagging since the two are different Firestore operations.

**Known issues / unverified:**

1. **No `xcodebuild build`/`test`/`swiftlint` run** — no macOS available in this session, same as every prior chunk. This is now an 8-chunk verification backlog (1, 2, 3a, 4, 3b, 6, 5, 8a).
2. **Every upload in `BusinessMediaDataSource` will fail with `.permissionDenied` for a real (non-admin) owner today** — not a bug in this chunk; `storage.rules`' business-asset paths are admin-only writes, an unresolved platform-level blocker from three Android chunks ago (`BUSINESS_MANAGEMENT.md` §5). Code is correct and ready for the moment the rule changes.
3. **`getContentAnalytics` will return `.permissionDenied` for a real (non-admin) owner today** — `firestore.rules` gates all `analyticsDaily` reads to `isAdmin()` only (`BUSINESS_MANAGEMENT.md` §6). Same "correct, blocked on a rules change this chunk can't make" situation, not a code defect.
4. **`setBusinessStatus` will fail with `.permissionDenied` today** — `firestore.rules` doesn't include `status` in the owner/manager update allowlist for `businesses/{businessId}` yet (`BUSINESS_MANAGEMENT.md` §5). Same category as #2/#3.
5. **`CGImageSourceCreateThumbnailAtIndex`'s exact behavior with `kCGImageSourceThumbnailMaxPixelSize`/`kCGImageSourceCreateThumbnailWithTransform` is unconfirmed against a real device/simulator** — written from documented ImageIO API shape with no Xcode available to test against a real photo library asset. Verify on first build with a real image pick.
6. **8b (the actual Chunk 8 UI — registration, list, dashboard, edit, verification, event/special editors, analytics screen) is unwritten.** A future session should build it against this chunk's `BusinessManagementRepository`, reading `BUSINESS_MANAGEMENT.md` in full plus every file under `feature/business/` *except* `feature/business/discovery/` (that's the 3b-2-remainder chunk, see "Scope narrowed" above).

**NEXT_CHUNK_HANDOFF:** Two things can now proceed independently:
1. **8b (Business management UI)** can start immediately against this chunk's `BusinessManagementRepository` — it does not need a Mac-verified 8a first, per the same "proceed without waiting, log it" precedent Chunks 2/6/5 already set for this backlog. Read `BUSINESS_MANAGEMENT.md` in full and every file under `feature/business/` (excluding `discovery/`) before writing any screen — registration stepper (`RegisterBusinessScreen.kt`/`RegisterBusinessViewModel.kt`/`RegisterBusinessPrefill.kt`), My Businesses list, dashboard, edit business, verification request flow, event editor, special editor, analytics screen.
2. **Whenever a real Mac session becomes available**, Mac-verify all eight outstanding chunks together (1, 2, 3a, 4, 3b, 6, 5, 8a): `cd ios && xcodegen generate && xcodebuild -scheme LocalBuzz -destination 'generic/platform=iOS Simulator' build`, then `xcodebuild -scheme LocalBuzz -destination 'platform=iOS Simulator,name=iPhone 15' test`, then `swiftlint`. Fix whatever surfaces (Known Issues #5 above plus the whole backlog's prior known issues — the Google Maps API key wiring from Chunk 6 is still the most likely early blocker), then update all eight chunk-log entries to verified with the real pass/fail results. This does not block starting 8b in the meantime.
3. **3b-2's remainder** (`ExternalBusinessDiscoveryRepository`/`ExternalEventDiscoveryRepository` + `feature/business/discovery/` UI) is still unwritten and should become its own future chunk, independent of 8b.

### Chunk 9a — Trips Core: domain & data layer (2026-09-22)

**Status: source written, build verification NOT run — same Windows/no-Xcode constraint as every prior chunk.** This is now a **9-chunk verification backlog (1, 2, 3a, 4, 3b, 6, 5, 8a, 9a)** that needs one combined Mac session before Chunk 7, 8b, or 9b start.

**Scope narrowed on arrival, same reasoning Chunk 3 and Chunk 8 applied to themselves.** Asked to start Chunk 9 (Trips), recon found `feature/trips/` (excluding `discovery/`, which is Chunk 10's) is ~3,860 Kotlin lines of UI alone, on top of a domain/data layer that — unlike Chunk 8's business-management data layer, which had `BusinessRepository` already ported in Chunk 3b/6 to build on — **doesn't exist on iOS at all yet**. `Trip`/`TripItem` domain models, DTOs, mappers, and `TripRepository` are squarely Chunk 3c's territory (`IOS_BUILD_PLAN.md`'s own dependency table: "Chunk 3c blocks 9–11/15"), and 3c has never run except for the `Report`-only slice Chunk 5 pulled forward. Per §0's splitting rule, this session scoped itself to the data/domain layer only — `3c` narrowed to just the Trips-scoped slice a UI chunk needs, mirroring exactly how Chunk 8a narrowed itself to business management's data layer:

- **9a (this session)** — `Trip`/`TripItem` domain models, DTOs, mappers (create + update maps), `TripRepository` (protocol + impl), the pure `core/itinerary` algorithms (day grouping, conflict detection, distance, share text, calendar-field computation), trip/item form validation, the deterministic Basic Optimization engine, its reorder/apply/undo use cases, and the stable Gemini-contract types a future optimizer/discovery chunk will produce output in the shape of. This is `3c` narrowed to its Trips half only (Buzz/Engagement/Blocks remain unwritten, still blocking Chunks 11/15).
- **9b (not started)** — the actual Chunk 9 UI: trip list, create/edit, day-by-day itinerary detail, item editor, "Find Events"/add-event flow, map screen, Basic Optimization preview/apply screen. Blocked on nothing further now that 9a exists.
- **Gemini Itinerary Optimization** (`GEMINI_ITINERARY_OPTIMIZATION.md`) — genuinely separate, Chunk-10-adjacent work (its own preferences/proposal UI, its own `GeminiTripOptimizationModels` mirror of the backend response shape, its own `TripOptimizationRepository` wrapping the `optimizeTrip` callable) layered on top of 9a/9b, not part of either. `IOS_CHUNK_STEPS.md`'s Chunk 9 steps 8–9 mention it, but the Android feature itself shipped as a separate chunk (Chunk F) building on Trips Core (Chunk D) unchanged — this plan should track it as its own future chunk rather than folding ~1,600 more Kotlin lines into 9b.

What shipped, under `ios/LocalBuzz/`:

- `Domain/Model/CalendarDate.swift` — a date-only value type (year/month/day, `Comparable`/`Hashable`, ISO `yyyy-MM-dd` parse/format, `adding(days:)`/`daysUntil(_:)`) standing in for `java.time.LocalDate`, which nothing on iOS has needed until now (Chunk 6's `ExploreDateFilter` used ad hoc `DateComponents` for transient filter state, but a stored domain-model field — `Trip.startDate`/`endDate`, `TripItem.date` — needs real `Comparable` ordering and ISO-string round-tripping, which `DateComponents` doesn't provide on its own). All arithmetic runs through a fixed UTC calendar internally so day math never shifts across a DST boundary. A future chunk touching `HomeDateRanges`/`ExploreDateRanges` may reconcile onto this type if it turns out to need identical date-only semantics — not done here since neither of those was in this chunk's file ownership.
- `Domain/Model/Trip.swift`, `Domain/Model/TripItem.swift` — `TripStatus`/`TripPace`/`TransportMode`/`TripItemType` enums + `Trip`/`ExternalEventSnapshot`/`TripItem` structs, field-for-field parity with the Kotlin sources.
- `Data/Dto/TripDto.swift`, `Data/Dto/TripItemDto.swift` — `Codable` mirrors; `startDate`/`endDate`/`date` stored as plain ISO strings (not `Timestamp`), exactly matching Android's DTO shape.
- `Data/Mapper/TripMapper.swift`, `Data/Mapper/TripItemMapper.swift` — DTO↔domain conversions and `tripCreateMap`/`tripUpdateMap`/`tripItemCreateMap`/`tripItemUpdateMap`, preserving every validation and server-forced-default decision from the Kotlin source (`verificationStatus` always forced to unverified on item creation, the same name/date-range/interests-count/title/notes-length/sort-order-range/URL-scheme preconditions).
- `Domain/Repository/TripRepository.swift` + `Data/Repository/TripRepositoryImpl.swift` — real-time single-trip/user-trips/trip-items observation via `AsyncStream<DomainResult<CachedValue<T>>>`, one-shot fetches, full CRUD for trips and items, and `batchUpdateSortOrders` as a single Firestore `WriteBatch` (the direct dependency of manual reorder and of applying/undoing an optimization proposal — never one write per item).
- `Core/Itinerary/DayGrouper.swift`, `ConflictDetector.swift`, `ItineraryDistanceCalculator.swift`, `TripShareTextBuilder.swift`, `ItineraryCalendarFields.swift` — direct ports of Android's `core/itinerary/` package. `ItineraryCalendarFields` is deliberately just the pure `CalendarIntentFields`/`buildFields` computation (mirroring Android's own split between that pure function and the `Context.startActivity` side effect) — the actual `EKEventEditViewController` presentation is a SwiftUI-layer concern left to 9b, since it needs a `UIViewControllerRepresentable` wrapper that has no meaning in a data-layer chunk.
- `Domain/UseCase/Trips/TripValidation.swift` — `TripValidation`/`TripItemValidation`, a new `Domain/UseCase/Trips/` folder mirroring the `Domain/UseCase/{Explore,Business}/` convention Chunks 6/8a established.
- `Domain/UseCase/Trips/TripGeminiContracts.swift` — `ExternalEventDiscoveryRequest/Result/Candidate`, `TripOptimizationRequest/Change/Warning/Proposal`, `OptimizationSource` — the stable shapes Basic Optimization produces today and a future Gemini optimizer will produce later, so no UI/apply/undo code needs to change when that lands.
- `Domain/UseCase/Trips/BasicItineraryOptimizer.swift` — the full deterministic per-day reorder algorithm (fixed items keep their slot; nearest-neighbor walk when every flexible item that day has coordinates, else sort-by-start-time with a `.lowConfidence` warning; only `sortOrder` ever proposed as changed).
- `Domain/UseCase/Trips/{ReorderTripItemsUseCase,ApplyOptimizationProposalUseCase,ExternalEventDiscoveryService}.swift` — the batched-reorder use case, Basic Optimization's apply/undo (re-applying `previousSortOrder`), and the `.notConfigured` external-discovery stub Trips Core itself ships (Gemini event discovery is Chunk 10's territory).
- `Core/Navigation/AppDependencies.swift` — extended with `tripRepository`, per the established "Chunks 5+ extend this same object" convention.
- `LocalBuzzTests/Chunk9aTripsTests.swift` — `CalendarDate` parse/compare/arithmetic, `DayGrouper` day-bucketing and within-day ordering, `ConflictDetector` all six conflict types (including per-day overlap scoping), `ItineraryDistanceCalculator` nil-on-missing-geo, `TripShareTextBuilder` no-Firestore-path invariant, `ItineraryCalendarFields` default-time/duration behavior, `TripValidation`/`TripItemValidation` field-level errors, `BasicItineraryOptimizer` (fixed items never change, low-confidence/unscheduled warnings, no-op case), `ReorderTripItemsUseCase`/`ApplyOptimizationProposalUseCase` apply/undo against a hand-written `FakeTripRepository` (matching `Chunk4AuthOnboardingTests.swift`'s fake-repository convention), and mapper round-trip/write-map tests (including `XCTExpectFailure`-wrapped precondition tests for the untestable Swift traps, matching `Chunk3aDataModelTests`'s established convention).

**Key porting decisions:**

1. **A new `CalendarDate` value type was introduced** rather than reusing `DateComponents` directly (Chunk 6's `ExploreDateFilter` precedent) — justified above under "What shipped." Flagged since it's a new piece of shared vocabulary a future Home/Explore date-reconciliation pass should be aware of.
2. **`batchUpdateSortOrders` takes `[(itemId: String, sortOrder: Int)]`** (a labeled-tuple array) rather than introducing a one-off `struct SortOrderUpdate` — matches Android's `List<Pair<String, Int>>` shape with no new type, consistent with this codebase's "no gratuitous abstraction" convention.
3. **`ItineraryCalendarFields` stops at pure computation, not a working "Add to Calendar" action** — see "What shipped" above. Flagged explicitly as a known gap for 9b, not silently deferred.

**Known issues / unverified:**

1. **No `xcodebuild build`/`test`/`swiftlint` run** — no macOS available in this session, same as every prior chunk. This is now a 9-chunk verification backlog (1, 2, 3a, 4, 3b, 6, 5, 8a, 9a).
2. **`CalendarDate`'s day-arithmetic correctness (`adding(days:)`, `daysUntil(_:)`) is unconfirmed against a real `Foundation`/ICU calendar implementation** — written from documented `Calendar`/`DateComponents` API shape with no Xcode available to test edge cases (leap years, year boundaries) beyond what `Chunk9aTripsTests.swift`'s own hand-computed assertions cover. Verify during Mac verification.
3. **9b (the actual Chunk 9 UI) is unwritten.** A future session should build it against this chunk's `TripRepository`/`BasicItineraryOptimizer`/use cases, reading `TRIPS.md` in full plus every file under `feature/trips/` *except* `feature/trips/discovery/` (Chunk 10) and `feature/trips/optimization/` (the separate Gemini Itinerary Optimization chunk) — trip list/create/detail/edit/item-editor/add-event/map/optimize screens, plus wiring `ItineraryCalendarFields.buildFields` into a real `EKEventEditViewController` presentation.
4. **Gemini Itinerary Optimization (`GEMINI_ITINERARY_OPTIMIZATION.md`) is entirely unwritten** — its own domain contracts, `TripOptimizationRepository`, callable data source, and preferences/proposal UI. Should become its own future chunk once 9b lands (its "Use Basic Optimization" action navigates into 9b's own optimize screen, per the Android source's own cross-feature import).

**NEXT_CHUNK_HANDOFF:** Two things can now proceed independently:
1. **9b (Trips Core UI)** can start immediately against this chunk's `TripRepository`/`BasicItineraryOptimizer`/validation/use cases — it does not need a Mac-verified 9a first, per the same "proceed without waiting, log it" precedent Chunks 2/6/5/8a already set for this backlog. Read `TRIPS.md` in full and every file under `feature/trips/` (excluding `discovery/` and `optimization/`) before writing any screen.
2. **Whenever a real Mac session becomes available**, Mac-verify all nine outstanding chunks together (1, 2, 3a, 4, 3b, 6, 5, 8a, 9a): `cd ios && xcodegen generate && xcodebuild -scheme LocalBuzz -destination 'generic/platform=iOS Simulator' build`, then `xcodebuild -scheme LocalBuzz -destination 'platform=iOS Simulator,name=iPhone 15' test`, then `swiftlint`. Fix whatever surfaces (Known Issue #2 above plus the whole backlog's prior known issues — the Google Maps API key wiring from Chunk 6 is still the most likely early blocker), then update all nine chunk-log entries to verified with the real pass/fail results. This does not block starting 9b or 8b in the meantime.
3. **Gemini Itinerary Optimization** (`GEMINI_ITINERARY_OPTIMIZATION.md`) should become its own future chunk once 9b exists to navigate into — read that doc plus `domain/usecase/trips/optimization/`, `feature/trips/optimization/`, and `data/repository/TripOptimizationRepository*` in full.
4. **3c's remainder** (Buzz/Engagement/Blocks domain) is still unwritten and still blocks Chunks 11/15, independent of this chunk.

### Chunk 10a — Gemini event discovery: domain & data layer (2026-09-22)

**Status: source written, build verification NOT run — same Windows/no-Xcode constraint as every prior chunk.** This is now a **10-chunk verification backlog (1, 2, 3a, 4, 3b, 6, 5, 8a, 9a, 10a)** that needs one combined Mac session before Chunk 7, 8b, 9b, or 10b start.

**Scope narrowed on arrival, same reasoning Chunks 3/8/9 applied to themselves — and for an extra reason specific to this chunk.** Asked to start Chunk 10 (Gemini event discovery), recon found two things that changed the shape of the work `IOS_BUILD_PLAN.md`'s original one-line summary assumed:

1. **Android's actual shipped `ExternalEventDiscoveryRepositoryImpl.kt` doesn't call the `discoverExternalEvents` Cloud Function `GEMINI_EVENT_DISCOVERY.md` designs around at all.** It calls Gemini's REST API **directly from the client** (same trade-off as the Chunk-10-adjacent `ExternalBusinessDiscoveryRepositoryImpl`'s own doc comment: this project stays on the free Firebase Spark plan, which cannot host any Cloud Function) — grounded search, a second structured-extraction call, client-side factuality validation/dedup, a client-enforced `aiUsage` quota doc, and an auto-publish-then-reconcile-by-geohash-query step straight into `events/{eventId}`. `data/datasource/eventdiscovery/EventDiscoveryFunctionsMapper.kt` (the callable-payload mapper `GEMINI_EVENT_DISCOVERY.md`'s layering section describes) is dead code on Android — grepped for every call site, found none; not ported here for the same reason.
2. **`feature/trips/discovery/`'s four UI screens (Setup/Filters/Results/Detail) have no reachable entry point to port them onto yet.** Trips Core's own UI (Chunk 9b) is unwritten on iOS — there is no `TripDetailScreen`/"Find Events" button to wire a discovery flow into regardless of whether this chunk ports the screens. Per `IOS_BUILD_PLAN.md` §0's splitting rule, this session scoped itself to the domain/data layer only, the same "10a/10b" split Chunks 8/9 already established for themselves:

- **10a (this session)** — `EventDiscoverySearchRequest`/`DiscoveredEventCandidate`/`EventDiscoverySearchResult` contracts, the shared Gemini REST client (new to iOS — first chunk to call Gemini directly from an iOS client), the grounded-search/extraction providers, `EventDiscoveryCandidateValidator` (the factuality backstop, `GEMINI_EVENT_DISCOVERY.md` §3), `EventDiscoveryQuotaClient`, `EventDiscoveryRegisteredExclusion`, `ExternalEventDiscoveryRepository`(`Impl`) (publish + geohash-reconcile), `GeminiExternalEventDiscoveryService` (closes Trips Core's own forward-declared gap — see below), and a real `LocationDiscoveryTrigger` wired into `AppDependencies`.
- **10b (not started)** — the actual Chunk 10 UI: Setup/Filters/Results/Detail screens, `DiscoveredEventCandidate` category display, the shared `TripEventDiscoveryViewModel`. Blocked on 9b existing first (needs a real trip-detail screen to navigate from), independent of 10a.

What shipped, under `ios/LocalBuzz/`:

- `Domain/UseCase/Trips/EventDiscoveryContracts.swift` — 1:1 port of `EventDiscoveryContracts.kt`'s request/candidate/result shapes, deliberately kept separate from Chunk 9a's simpler `TripGeminiContracts.swift` shapes (no categories/quota/pagination there), matching Android's own reasoning for keeping the two apart.
- `Data/DataSource/EventDiscovery/GeminiApiModels.swift` — the plain Gemini Developer API REST wire DTOs (`Codable`, snake_case `google_search` tool via explicit `CodingKeys`), `executeGeminiRequestWithRetry` (one retry on a network error or `429`/`5xx`, mirrors Android's `executeWithRetry`), and `GeminiAvailability` (an Info.plist-keyed API-key lookup — empty string when unconfigured, never a placeholder — same convention `MapsAvailability` already established for the Google Maps key, and the same known "not actually wired to a real Info.plist entry yet" gap that chunk flagged for itself). **New, reusable infrastructure**: Android happened to ship business discovery before event discovery and built this shared Gemini plumbing under `businessdiscovery/gemini/`, reused by `eventdiscovery/gemini/`; this iOS port ships event discovery first, so the reuse direction is inverted — a future iOS business-discovery chunk should reuse this file rather than duplicating it.
- `Data/DataSource/EventDiscovery/EventDiscoveryGeminiProviders.swift` — `GroundedEventSearchProvider`/`EventExtractionProvider` protocols + their real Gemini-backed implementations (`URLSession` in place of Android's OkHttp), including the same all-or-nothing extraction-batch validation (`ISO8601DateFormatter`-based instant parsing, per-field bounds checks, any one malformed item drops the whole batch).
- `Data/DataSource/EventDiscovery/EventDiscoveryCandidateValidator.swift` — direct port of the factuality table (source-URL scheme/host check, end-after-start, ≤150-mile plausibility, title+venue+start-time dedup, confidence-derived verification status, category re-filtering).
- `Data/DataSource/EventDiscovery/EventDiscoveryQuotaClient.swift` — `aiUsage/{uid}/days/{yyyyMMdd}` soft client-enforced quota (5 free / 25 Pro), a Firestore transaction bridged to `async`/`await` via `withCheckedThrowingContinuation` (same completion-handler-bridging pattern Chunk 3a's `UserRepositoryImpl.runTransaction` established) — fails closed (quota denied) rather than silently granted if the transaction itself errors.
- `Data/DataSource/EventDiscovery/EventDiscoveryRegisteredExclusion.swift` — drops any candidate matching an already-published LocalBuzz event by normalized-title + 12-hour start-time window + (when both sides have coordinates) ≤0.25-mile proximity.
- `Data/Repository/ExternalEventDiscoveryRepository.swift` + `ExternalEventDiscoveryRepositoryImpl.swift` — orchestrates the above exactly in Android's order (not-configured check → quota peek/consume → grounded search → extraction → validation → registered exclusion → auto-publish via `EventRepository.createDiscoveredEvent` (already shipped, unmodified, by an earlier chunk) → geohash-readback reconciliation by `sourceUrl`), with a `CLGeocoder`-backed (`OnboardingLocationService.searchByQuery`, reused in place rather than moved/promoted) fallback for candidates Gemini didn't supply raw coordinates for.
- `Domain/UseCase/Trips/GeminiExternalEventDiscoveryService.swift` — the real `ExternalEventDiscoveryService` `ExternalEventDiscoveryService.swift`'s own doc comment asked a future Chunk 10 session to supply, replacing `NotConfiguredExternalEventDiscoveryService`. **Not wired into any Trips UI yet** — 9b doesn't exist, so there is no `AddEventViewModel`-equivalent call site; available for that future chunk.
- `Data/DataSource/EventDiscovery/DefaultLocationDiscoveryTrigger.swift` — the real `LocationDiscoveryTrigger` implementation `Domain/Repository/LocationDiscoveryTrigger.swift`'s own doc comment explicitly asked this chunk to supply (a geohash-bucketed, transaction-claimed, once-per-week-per-area auto-discovery trigger already called from `HomeViewModel`/`ExploreViewModel`). Wired into `AppDependencies` in place of `NoOpLocationDiscoveryTrigger` — **no changes to `HomeViewModel.swift`/`ExploreViewModel.swift` were needed**, since both already call the protocol Chunk 6 forward-declared for exactly this chunk to implement.
- `Core/Navigation/AppDependencies.swift` — extended with `externalEventDiscoveryRepository`; `locationDiscoveryTrigger`'s default swapped from `NoOpLocationDiscoveryTrigger()` to the real implementation above.
- `LocalBuzzTests/Chunk10EventDiscoveryTests.swift` — full `EventDiscoveryCandidateValidator` coverage (URL scheme/host validation, end-before-start rejection, distance-plausibility rejection, no-coordinates pass-through, dedup, category filtering, verification-status derivation, candidate-ID determinism), `GeminiExternalEventDiscoveryService` adapter coverage (not-configured short-circuit, interest→category mapping + dedup, success/failure result mapping including the always-lossy `imageUrl`/`address` fields), and a Gemini wire-model JSON shape round-trip test (`google_search` snake-case key, grounding-chunk decode) — this codebase's established convention of unit-testing pure logic only; the Firestore/Storage/Gemini-network-calling pieces (`EventDiscoveryQuotaClient`, `EventDiscoveryRegisteredExclusion`, `ExternalEventDiscoveryRepositoryImpl`, `DefaultLocationDiscoveryTrigger`) are exercised by manual QA + the Mac verification pass, matching Chunk 8a's own precedent for its data sources.

**Key porting decisions:**

1. **`EventDiscoveryFunctionsMapper.kt` was not ported** — confirmed dead code on Android (only self-referencing file in the whole `app/src/main/java` tree; `ExternalEventDiscoveryRepositoryImpl.kt` never calls it). Porting an unused Cloud-Function-callable mapper for a Function this project can never deploy (Spark plan) would just be more code to maintain with zero call sites.
2. **The shared Gemini REST infrastructure lives under `Data/DataSource/EventDiscovery/`, not a new top-level `Data/DataSource/Discovery/`** — kept the footprint to exactly this chunk's own package rather than inventing a shared location nothing yet needs; the doc comment on `GeminiApiModels.swift` flags it for reuse when a business-discovery chunk actually arrives, matching this codebase's "don't build for a future need speculatively, but do leave a clear note" convention (same one `OnboardingLocationService.swift`'s own doc comment uses).
3. **`OnboardingLocationService` was reused in place as a constructor dependency, not moved to `Domain/Repository/`** — its own doc comment explicitly invited a future chunk needing geocoding outside onboarding to promote it; this chunk needs exactly one method (`searchByQuery`) from exactly one new call site, so injecting the existing protocol type is the smaller, equally-correct change. `AppDependencies` reuses the same live instance already held for `locationRepository` when its concrete type matches, falling back to a fresh instance otherwise (e.g. a test double).
4. **`DiscoveredEventCandidate.address` stays a single free-text line, never split into `Address`** — same factuality reasoning `GeminiExternalEventDiscoveryService`'s own doc comment gives for its own lossy mapping: guessing a line1/city/state/postalCode split point from unstructured text is exactly the kind of invented fact this feature's validation rules forbid.

**Known issues / unverified:**

1. **No `xcodebuild build`/`test`/`swiftlint` run** — no macOS available in this session, same as every prior chunk. This is now a 10-chunk verification backlog (1, 2, 3a, 4, 3b, 6, 5, 8a, 9a, 10a).
2. **No real Gemini API key configured or exercised in this environment** — `GeminiAvailability` reads an Info.plist entry (`GeminiAPIKey`) that doesn't exist yet in this project (same category of gap as `MapsAvailability`'s Google Maps key, flagged by Chunk 6 and still unresolved). Until a key is wired in, `GroundedEventSearchProvider.isConfigured` is `false` and every search returns `.serviceNotConfigured` honestly — never a crash, never fabricated data — but the real HTTP call path is unexercised end-to-end here.
3. **`CalendarDate`-driven request construction (`EventDiscoveryQuotaClient`'s UTC "today," `DefaultLocationDiscoveryTrigger`'s 30-day search window) is unconfirmed against a real device clock/timezone** — written from the same `Calendar`/`TimeZone` API shape Chunk 9a's `CalendarDate` already uses, no Xcode available to exercise edge cases beyond this chunk's own unit tests.
4. **`ISO8601DateFormatter`'s handling of the exact offset formats Gemini's extraction prompt asks for (e.g. `-06:00`) is unconfirmed against a real API response** — written from documented `Foundation` API shape; verify on first real Gemini call once a key is configured.
5. **10b (the actual Chunk 10 UI) is unwritten** — blocked on Chunk 9b (Trips Core UI) existing first, per "Scope narrowed on arrival" above.
6. **`FirestorePaths.externalSearchCache` remains unused** — matches Android's own shipped implementation, which also never implements the cache-hit path in its direct-Gemini-call architecture (`fromCache`/`nextCacheCursor` are always `false`/`nil`); the field exists in the contract for a future chunk that might add real caching, not a gap this chunk introduced.

**NEXT_CHUNK_HANDOFF:**
1. **10b (Gemini event discovery UI)** is blocked until **9b (Trips Core UI)** lands — there is no trip-detail screen to launch a discovery flow from yet. Once 9b exists, read `GEMINI_EVENT_DISCOVERY.md` in full plus every file under `feature/trips/discovery/` before writing any screen, and resolve `feature/trips/discovery/INTEGRATION_REQUIREMENTS.md` §1's "two Find Events experiences" decision for iOS too (Android's own integration doc recommends pointing the trip detail screen's "Find Events" button at this chunk's flow, keeping 9b's simpler LocalBuzz-events list reachable separately).
2. **Whenever a real Mac session becomes available**, Mac-verify all ten outstanding chunks together (1, 2, 3a, 4, 3b, 6, 5, 8a, 9a, 10a): `cd ios && xcodegen generate && xcodebuild -scheme LocalBuzz -destination 'generic/platform=iOS Simulator' build`, then `xcodebuild -scheme LocalBuzz -destination 'platform=iOS Simulator,name=iPhone 15' test`, then `swiftlint`. Fix whatever surfaces (Known Issues #2–4 above plus the whole backlog's prior known issues — the Google Maps API key wiring from Chunk 6 is still the most likely early blocker), then update all ten chunk-log entries to verified with the real pass/fail results. This does not block starting 9b/10b/8b in the meantime.
3. **A real `GeminiAPIKey` Info.plist entry** (and the equivalent `xcconfig`/build-setting plumbing to keep it out of source control, mirroring `SECRETS.md`'s convention) still needs to be wired up before this chunk's search path does anything beyond honestly reporting `.serviceNotConfigured` — same unresolved category as the Google Maps key.
4. **3c's remainder** (Buzz/Engagement/Blocks domain) is still unwritten and still blocks Chunks 11/15, independent of this chunk.

### Chunk 9b — Trips Core: UI (2026-09-22)

**Status: source written, build verification NOT run — same Windows/no-Xcode constraint as every prior chunk.** This is now an **11-chunk verification backlog (1, 2, 3a, 4, 3b, 6, 5, 8a, 9a, 10a, 9b)** that needs one combined Mac session before Chunk 7, 8b, or 10b start.

Read `TRIPS.md` in full and every file under `feature/trips/` (excluding `discovery/` and `optimization/`) per 9a's own handoff. Gemini Itinerary Optimization (preferences/proposal UI) remains out of scope — 9a's own scoping call — this chunk only ships the "Basic Optimization" preview/apply screen (`OptimizeScreen`) that already existed in 9a's domain layer.

What shipped, under `ios/LocalBuzz/Feature/Trips/`:

- `TripsUiState.swift`/`TripsViewModel.swift`/`TripsScreen.swift`/`TripsNavigation.swift` — trip list (Upcoming/Past/Archived segmented tabs), create-trip FAB, per-trip-card conflict/progress indicators via a bounded `withTaskGroup` fan-out over one-shot `getTripItems` calls (never one live listener per card), and the `NavigationPath`-based flow (`TripsRoute`, `TripsFlowView`) hosting every sub-screen below — mirrors `ExploreNavigation.swift`'s per-tab-stack pattern, including its "Coming soon" alert stub for Event Detail (Chunk 7, unwritten).
- `Component/TripCard.swift`, `Component/ItineraryItemCard.swift`, `Component/ConflictBadge.swift` — direct ports of Android's equivalents (deterministic destination-hash cover tile, Move Up/Down + Add-to-Calendar + Delete action column, severity-colored icon+text conflict rows).
- `Create/CreateTripUiState.swift`/`CreateTripViewModel.swift`/`CreateTripScreen.swift`/`TripStepScaffold.swift` — the 7-step stepper (Basics → Dates → Interests → Budget/Traveler → Pace → Transport → Review). Destination search reuses `AppDependencies.locationRepository.searchByQuery` (Chunk 4/6's `CLGeocoder`-backed service) rather than porting Android's separate `GeocodingRepository`/`TimezoneResolver` — see Key Porting Decision #1.
- `Detail/TripDetailUiState.swift`/`TripDetailViewModel.swift`/`TripDetailScreen.swift` — day-by-day itinerary (live-combined `observeTrip`+`observeTripItems` via a `withTaskGroup` of two `for await` loops), Move Up/Down reorder through 9a's `ReorderTripItemsUseCase`, delete-item confirmation, Share (via `TripShareTextBuilder`+`ExternalIntents.launchShare`), and Add-to-Calendar wired into a real presentation (see next bullet) — the one piece 9a's own handoff explicitly left to this chunk.
- `CalendarEventEditView.swift` — `UIViewControllerRepresentable` wrapping `EKEventEditViewController`, presented via `.sheet(item:)` off 9a's pure `ItineraryCalendarFields.buildFields(...)` output. `CalendarIntentFields` (`Core/Itinerary/ItineraryCalendarFields.swift`) gained an `Identifiable` conformance for this.
- `Edit/EditTripUiState.swift`/`EditTripViewModel.swift`/`EditTripScreen.swift` — name/dates/interests/archive-toggle/delete, native-back-button pushed screen (`.navigationTitle`, no `LocalBuzzTopBar`, matching `ExploreFiltersScreen`'s established precedent for secondary pushed screens).
- `ItemEditor/ItemEditorUiState.swift`/`ItemEditorViewModel.swift`/`ItemEditorScreen.swift` — one screen backing both create and edit (`itemId: String?` constructor param takes the place of Android's `SavedStateHandle` route-arg read), fact-locked fields for `.localEvent`/`.externalEvent` items.
- `AddEvent/AddEventUiState.swift`/`AddEventViewModel.swift`/`AddEventScreen.swift` — saved + nearby-published-LocalBuzz-events list with timezone-aware `Event.startAt`→`CalendarDate`+`HH:mm` conversion at add-time. Wires the **real** `GeminiExternalEventDiscoveryService` (Chunk 10a) instead of Trips Core's own `.notConfigured` stub — that service's own doc comment asked exactly this call site to do so once it existed; see Key Porting Decision #2.
- `Map/TripMapUiState.swift`/`TripMapViewModel.swift`/`TripMapScreen.swift` — reuses Chunk 6's `ExploreGoogleMapView`/`MapsAvailability` wrapper directly (per this chunk's own brief: "reuse the wrapper, don't reimplement") rather than a second `GMSMapView` bridge; trip items map onto `ExploreMapMarker` with a fixed `.events` (blue) marker type since itinerary items have no Explore-style category.
- `Optimize/OptimizeUiState.swift`/`OptimizeViewModel.swift`/`OptimizeScreen.swift` — Basic Optimization diff-style preview (warnings + per-item change rows) with explicit Accept/Discard/Undo, built directly on 9a's `BasicItineraryOptimizer`/`ApplyOptimizationProposalUseCase` — no new domain logic.
- `Core/Navigation/MainTabView.swift` — `.trips` tab case now renders `TripsFlowView(dependencies:)` in place of the placeholder, matching Chunks 5/6's own precedent.
- `Domain/Model/Trip.swift`/`TripItem.swift` — `TripStatus`/`TripPace`/`TransportMode`/`TripItemType` gained explicit `Hashable` conformance (additive; nothing removed) — needed for `Picker`/`ForEach(id: \.self)` use in this chunk's screens, which requires a real synthesized `Hashable` rather than the `RawRepresentable`-provided `==` operator alone.
- `project.yml` — added `sdk: EventKit.framework`/`EventKitUI.framework` target dependencies (system frameworks, not SPM — same category of mechanical addition as Chunk 6's `GoogleMaps` SPM package entry, not the ownership boundary that keeps an actual secret value like the Maps API key itself unresolved).
- `LocalBuzzTests/Chunk9bTripsTests.swift` — pure-logic coverage only (`CreateTripStep.relevantValidationKeys`, `Cost.toLabel()`'s free/fixed/range/unknown/currency-formatting branches, the new `Hashable` conformances), matching Chunk 6's own "extract pure computation, unit-test that directly" precedent — every screen's `ViewModel` itself is thin glue over `AppDependencies`' Firebase-backed repositories, the same accepted "ViewModel/Compose test gap" Chunks 5/6 already carry, not a new one.

**Key porting decisions:**

1. **No `GeocodingRepository`/`TimezoneResolver` port** — Android needed both because `android.location.Geocoder.Address` has no timezone field, forcing a second `TimezoneResolver.resolve()` step (which itself only falls back to the device zone — a tracked Android limitation). iOS's `CLGeocoder`/`CLPlacemark.timeZone` already returns a real timezone on the same text-search call `AppDependencies.locationRepository.searchByQuery` makes, so `LocationSelection.timezone` comes back populated directly — reusing that existing Chunk 4/6 service is strictly simpler and more correct than porting Android's two-abstraction shape, not a corner cut.
2. **`AddEventViewModel` wires the real Gemini discovery service, diverging from Android's own current wiring.** Android's `AddEventViewModel.kt` still constructs `NotConfiguredExternalEventDiscoveryService` — its Gemini discovery chunk shipped later as an entirely separate screen family that was never wired back into Trips Core's own "Find Events" call site (see `feature/trips/discovery/INTEGRATION_REQUIREMENTS.md`'s still-open "two Find Events experiences" decision on the Android side). iOS's Chunk 10a shipped `GeminiExternalEventDiscoveryService` *before* this chunk existed specifically so this call site could use it from day one — its own doc comment asked for exactly this. The "Beyond LocalBuzz" status card now reflects real search status/results instead of a permanent "not configured" message.
3. **No injected `Clock`/date-provider abstraction** — matches this iOS codebase's current state (no `Clock` port exists anywhere yet, unlike Android's Hilt-provided `java.time.Clock`); `TripsViewModel`/`ItemEditorViewModel` compute "today" via `CalendarDate.from(date: Date(), zone: .current)` inline, same level of testability every other iOS ViewModel in this codebase currently has (none). Flagged, not silently accepted as equivalent to Android's testable seam.
4. **Snackbar-equivalent transient messages use a plain SwiftUI `.alert`**, not a dedicated toast/snackbar component — no such component exists in this design system port yet (`Core/DesignSystem/Component/` has no Snackbar port), and adding one was judged out of this chunk's scope; a future design-system pass could replace this with a real non-blocking toast.
5. **`TripMapScreen` maps every trip-item marker to `ExploreMapMarker.type = .events`** (a fixed blue pin) rather than extending `ExploreGoogleMapView` with a new marker-type case — the reuse instruction was "reuse the wrapper," and trip itinerary items have no Explore-style events/specials/businesses distinction to preserve.

**Known issues / unverified:**

1. **No `xcodebuild build`/`test`/`swiftlint` run** — no macOS available in this session, same as every prior chunk. This is now an 11-chunk verification backlog (1, 2, 3a, 4, 3b, 6, 5, 8a, 9a, 10a, 9b).
2. **`EKEventEditViewController` presentation is unexercised** — needs an `NSCalendarsUsageDescription`/`NSCalendarsWriteOnlyAccessUsageDescription` (iOS 17+) `Info.plist` entry that hasn't been added. Same situation as `NSLocationWhenInUseUsageDescription` (needed since Chunk 4, still absent from `project.yml`'s `info.properties`) — these usage-description strings appear to be intentionally deferred to Chunk 16 ("Polish & App Store submission") rather than added piecemeal per feature chunk, so this wasn't added here either, for consistency. `EventKit.framework`/`EventKitUI.framework` **were** added to `project.yml` (a mechanical dependency-linking edit, not a permission string).
3. **`ExploreGoogleMapView` reuse assumes `GMSServices.provideAPIKey(_:)` has already been called at launch** — still blocked on the same unresolved Google Maps API key gap Chunk 6 flagged for itself; unrelated to this chunk, not newly introduced.
4. **No ViewModel-level unit tests** — see "Key shipped" above; consistent with Chunks 5/6's own precedent, not a new gap.
5. ~~`TripDetailScreen`'s "Find Events" button still points at this chunk's own `AddEventScreen`~~ — **resolved in Chunk 10b** (same session): "Find Events" now opens the real discovery flow, and this screen is reachable separately as "Add LocalBuzz Event."

**NEXT_CHUNK_HANDOFF:**
1. **10b (Gemini event discovery UI)** can now proceed — `TripDetailScreen`/`TripsRoute` exist to navigate from. Per Known Issue #5, implement the "recommended" integration from `feature/trips/discovery/INTEGRATION_REQUIREMENTS.md` §1: add a new route/button for the real discovery flow and retitle/keep this chunk's `AddEventScreen` as the separate LocalBuzz-events list, rather than leaving both permanently as "Find Events."
2. **Whenever a real Mac session becomes available**, Mac-verify all eleven outstanding chunks together (1, 2, 3a, 4, 3b, 6, 5, 8a, 9a, 10a, 9b): `cd ios && xcodegen generate && xcodebuild -scheme LocalBuzz -destination 'generic/platform=iOS Simulator' build`, then `xcodebuild -scheme LocalBuzz -destination 'platform=iOS Simulator,name=iPhone 15' test`, then `swiftlint`. Fix whatever surfaces (the Google Maps API key from Chunk 6 is still the most likely early blocker, plus this chunk's own Known Issues), then update all eleven chunk-log entries to verified with the real pass/fail results. Does not block 10b/8b/7 starting in the meantime.
3. **8b (Business management UI) and 7 (Detail screens)** remain independent, still-unstarted future chunks.
4. **3c's remainder** (Buzz/Engagement/Blocks domain) is still unwritten and still blocks Chunks 11/15, independent of this chunk.

### Chunk 10b — Gemini event discovery: UI (2026-09-22)

**Status: source written, build verification NOT run — same Windows/no-Xcode constraint as every prior chunk.** This is now a **12-chunk verification backlog (1, 2, 3a, 4, 3b, 6, 5, 8a, 9a, 10a, 9b, 10b)** that needs one combined Mac session before Chunk 7 or 8b start (the last two independent, still-unwritten iOS chunks).

Read `GEMINI_EVENT_DISCOVERY.md` in full plus every file under `feature/trips/discovery/` per 10a's own handoff, with one substitution: iOS's actual `ExternalEventDiscoveryRepository` (Chunk 10a) calls Gemini directly from the client and has no server-side cache, unlike the Cloud-Function-callable architecture `GEMINI_EVENT_DISCOVERY.md` originally designs around and Android's own UI was built against — this chunk's screens/ViewModel follow 10a's actual shipped contract (`EventDiscoverySearchRequest`/`Result`, `EventDiscoveryQuotaState`), not the design doc's callable/cache-cursor details.

What shipped, under `ios/LocalBuzz/Feature/Trips/Discovery/`:

- `CategoryDisplay.swift` — `EventCategory` display name/SF-Symbol-icon/`PlaceholderAccent` mapping, `discoverySelectableCategories` (every category but `.unknown`), `discoveryRadiusOptionsMiles`. Direct port of Android's `CategoryDisplay.kt`.
- `TripEventDiscoveryUiState.swift`/`TripEventDiscoveryViewModel.swift`/`TripEventDiscoveryNavigation.swift` — one `TripEventDiscoveryViewModel` shared across all four screens via `@StateObject` on `TripEventDiscoveryFlowView` (mirrors Android's one-`ViewModel`-scoped-to-the-Setup-route's-back-stack-entry design, and this codebase's own `ExploreFlowView`/`TripsFlowView` precedent for a multi-screen shared-view-model flow), pushed as a single entry onto `TripsFlowView`'s own `NavigationPath` so this sub-flow's internal navigation never touches the outer one.
- `TripEventDiscoverySearchScreen.swift` (Setup) — read-only destination/dates summary, category chips, free-only/family-friendly toggles, radius chips, quota display, Search. **Navigates to Results imperatively from the Search button's own tap handler**, not by reactively watching `isSearching` the way Android's `LaunchedEffect(uiState.isSearching)` does — see Key Porting Decision #2.
- `TripEventDiscoveryFiltersScreen.swift` — the same controls as a focused full screen, reachable from Setup's "More filters" and Results' filter icon.
- `TripEventDiscoveryResultsScreen.swift` — phased loading copy (Checking cache → Searching sources → Structuring details → Validating results, elapsed-time-driven, never a fabricated percentage), `DomainError`-to-message mapping, quota-exhausted/service-not-configured/empty/partial states, one `DiscoveredEventCard` per candidate.
- `TripEventDiscoveryDetailScreen.swift` — full candidate detail (date/time in the candidate's own timezone, venue/address/organizer/price with honest "not available from this source" labeling, description, source name + retrieval date, safe-URL-gated "View Original Source"/"View Tickets," Save to Trip) — looked up from the shared ViewModel's `candidates` by `candidateId` (the iOS stand-in for Android's `SavedStateHandle` route-arg read).
- `Component/DiscoveredEventCard.swift` — the results-list card, plus `EventDiscoveryVerificationStatus.statusText` (plain-language wording, never a raw confidence score, never presented as "business verified" — `APP_SPEC.md` §6.5).
- `Data/Repository/ExternalEventDiscoveryRepository.swift`/`Impl.swift` — added `peekQuota()`, so the Setup screen can show "Searches today: X/Y" honestly *before* the first search — see Key Porting Decision #1. `LocalBuzzTests/Chunk10EventDiscoveryTests.swift`'s `FakeExternalEventDiscoveryRepository` updated to conform.
- `Domain/Model/Event.swift` — `EventCategory` gained explicit `Hashable` conformance (additive) for `Set<EventCategory>`/`ForEach(id: \.self)` use in this chunk's category chips.
- `Core/DesignSystem/Component/AsyncImageCard.swift` — `PlaceholderAccent` gained explicit `Equatable` conformance (additive), needed to assert on it in this chunk's own tests.
- **Integration decision resolved** (per `feature/trips/discovery/INTEGRATION_REQUIREMENTS.md` §1's own "Recommended" option, never executed on the Android side): `Feature/Trips/TripsNavigation.swift`'s `TripsRoute.findEvents` case was replaced with `.discoverEvents`/`.addLocalBuzzEvent`; `TripDetailScreen.swift` gained a second header button ("Add LocalBuzz Event") alongside the existing "Find Events," which now opens this chunk's real flow instead of 9b's saved/nearby-LocalBuzz-events screen (retitled "Add LocalBuzz Event" in its own nav title). See Key Porting Decision #3.
- `LocalBuzzTests/Chunk10bDiscoveryUITests.swift` — pure-logic coverage (`CategoryDisplay` mappings, `EventDiscoveryVerificationStatus.statusText`'s positive/negative split, `TripEventDiscoveryUiState.canSearch`/`isSearching`), same "extract pure computation, test that" precedent as `Chunk9bTripsTests`; the ViewModel itself carries the same accepted "thin glue over Firebase-backed repositories" test gap every UI chunk has, and `Chunk10EventDiscoveryTests` (10a) already covers the validator/service-adapter logic this chunk's screens call into.

**Key porting decisions:**

1. **Added `ExternalEventDiscoveryRepository.peekQuota()`, a method Android's own `ExternalEventDiscoveryRepository`/`ExternalEventDiscoveryRepositoryImpl` doesn't have.** Android's Setup screen reads `uiState.quota` too, but nothing in `TripEventDiscoveryViewModel.kt`'s `loadTrip()` ever populates it — it stays `null` until after a search actually runs, so Android's own "quota display" (`GEMINI_EVENT_DISCOVERY.md` §6's design intent) is a live but silently-never-triggered code path. iOS's `EventDiscoveryQuotaClient.peek(uid:)` already existed (10a) and is read-only (never consumes a unit), so exposing it through the repository protocol and calling it from `loadTrip()` closes this gap rather than reproducing it.
2. **Setup-to-Results navigation is imperative (fired from the Search button's tap handler), not a reactive effect watching `isSearching`.** SwiftUI's `NavigationStack` keeps every pushed screen's view (and any `.onChange`/effect on it) alive for the life of the stack entry, same as Compose's back stack — so a `.onChange(of: viewModel.uiState.isSearching)` living on the Setup screen would refire (and double-push Results) when a *retry* dispatched from the already-visible Results screen flips the same shared ViewModel's `isSearching` flag. Triggering the navigation directly at the one call site that should ever start it sidesteps that class of bug rather than guarding against it after the fact.
3. **Resolved the "two Find Events experiences" integration decision immediately, rather than leaving it as a `9b`/`10b` seam for a hypothetical future integrator.** Both chunks landed in the same session, so there was no reason to leave `feature/trips/discovery/INTEGRATION_REQUIREMENTS.md` §1's "Recommended" option unresolved the way it still is on the Android side.

**Known issues / unverified:**

1. **No `xcodebuild build`/`test`/`swiftlint` run** — no macOS available in this session, same as every prior chunk. This is now a 12-chunk verification backlog (1, 2, 3a, 4, 3b, 6, 5, 8a, 9a, 10a, 9b, 10b).
2. **No real Gemini API key configured** — same unresolved gap 10a flagged for itself (`GeminiAvailability`'s Info.plist entry). This chunk's screens render every "not configured"/quota/error state correctly against that honest default, but the real search→results→save path with live Gemini output is unexercised end-to-end.
3. **`ExploreGoogleMapView`/Google Maps API key gap (Chunk 6) and the `EKEventEditViewController`/Calendar usage-description gap (9b) are both unrelated to this chunk**, not newly introduced.
4. **No ViewModel-level unit tests** — see "What shipped" above; consistent with every prior UI chunk's precedent.
5. **The Setup screen's imperative Search→Results navigation (Key Porting Decision #2) is unverified against a real `NavigationStack`** — the reasoning is sound Swift/SwiftUI semantics, but has not been exercised in a Simulator.

**NEXT_CHUNK_HANDOFF:**
1. **Whenever a real Mac session becomes available**, Mac-verify all twelve outstanding chunks together (1, 2, 3a, 4, 3b, 6, 5, 8a, 9a, 10a, 9b, 10b): `cd ios && xcodegen generate && xcodebuild -scheme LocalBuzz -destination 'generic/platform=iOS Simulator' build`, then `xcodebuild -scheme LocalBuzz -destination 'platform=iOS Simulator,name=iPhone 15' test`, then `swiftlint`. Fix whatever surfaces (the Google Maps API key from Chunk 6 is still the most likely early blocker, plus every chunk's own Known Issues), then update all twelve chunk-log entries to verified with the real pass/fail results.
2. **8b (Business management UI) and 7 (Detail screens)** remain the only two independent, still-unstarted iOS feature chunks — both can proceed in any order, and neither blocks the other.
3. **A real `GeminiAPIKey`/Google Maps API key/Calendar usage-description Info.plist wiring** still needs to happen before this chunk's (and Chunk 6's, and 9b's) honestly-degraded default states can be replaced with the real experience — likely a single "Chunk 16: Polish & App Store submission" pass per the master plan's own dependency table, rather than three separate piecemeal fixes.
4. **3c's remainder** (Buzz/Engagement/Blocks domain) is still unwritten and still blocks Chunks 11/15, independent of this chunk.

See `IOS_CHUNK_STEPS.md` for the full numbered action list per chunk.

### Chunk 7 — Detail screens & saved items (2026-12-17)

**Status: source written, build verification NOT run — same Windows/no-Xcode constraint as every prior chunk** (this session ran in a Linux container with no Swift toolchain, so not even a syntax check was possible). This is now a **13-chunk verification backlog (1, 2, 3a, 4, 3b, 6, 5, 8a, 9a, 10a, 9b, 10b, 7)** that needs one combined Mac session before Chunk 8b starts.

Read in full: `DETAIL_SCREENS.md`, `DEEP_LINKS.md`, every file under Android's `feature/details/` and `feature/saved/`, `SafeUrl.kt`/`ExternalIntents.kt` (both already ported by Chunk 5 and reused, not re-ported).

What shipped, under `ios/LocalBuzz/`:

- `Feature/Details/Event|Special|Business/` — `*DetailUiState`/`*DetailViewModel`/`*DetailScreen` ×3. ViewModels observe the document via `observe*` (cache-aware → "Showing saved information" banner), resolve business/distance/similar items independently (partial content, similar-content failure collapses to `.unavailable` with no retry surface), mirror saved state, and record protected engagement counters fire-and-forget. Per-entity availability (event cancelled/expired/unpublished/source-backed; special expired/starts-soon/unpublished — time-aware, a still-published special past `expiresAt` reads expired) with Android's exact banner wording.
- `Feature/Details/Component/` — `DetailStatusBanner`, `DetailUnavailableState`, `VerificationBadge`, `EngagementActionBar`, `LocationInformationCard`, `OrganizerBusinessCard`, `SourceInformationCard`, `ReportContentSheet` (+ `ReportSheetState`, `DetailReportReasons`).
- `Feature/Details/Format/` — `EventTimeFormatter` (event-own-timezone `Calendar`/`DateFormatter` math, DST-correct zone label, "Your local time" note only when the UTC offsets differ at the event's instant), `SpecialExpirationFormatter` (calendar-day-relative), `BusinessOpenStatusFormatter` (+ `toWeeklyRows`), `DetailShareTextBuilder`.
- `Feature/Details/Report/` — standalone report route (`ReportViewModel`/`ReportScreen`). `DetailErrorMapping.swift` (`isPermanentlyUnavailable` → `DetailUnavailableState`, everything else → retryable `ErrorState`). `DetailSupport.swift` — the report-submit/cooldown/idempotency-key/distance logic Android duplicates in each ViewModel, factored once.
- `Feature/Details/DetailsNavigation.swift` — `DetailRoute` (event/special/business/report/saved) + `.detailDestinations(dependencies:path:)`; each tab's `NavigationStack` registers it, containers own their ViewModel via `@StateObject` (creates a fresh Saved view model per navigation).
- `Feature/Saved/` — three-tab saved list, per-tab sort menus, `TaskGroup` concurrent resolution (Android's `coroutineScope { async }`), unresolvable items → remove-only "no longer available" row.
- `Domain/Model/EngagementActionType.swift`, `Domain/Repository/EngagementRepository.swift`, `Data/Repository/EngagementRepositoryImpl.swift` (`recordEngagement` callable, same payload keys), `Domain/Repository/SavedItemRepository+Observe.swift` (`observeIsSaved`), `Core/Navigation/{LocalBuzzDeepLinks,DeepLinkCoordinator}.swift`.
- Wiring: `AppDependencies` gained `engagementRepository`/`deepLinkCoordinator`; `HomeFlowView`/`ExploreFlowView`/`TripsFlowView` replaced every "coming soon" detail/report placeholder with real `DetailRoute` navigation; `RootView.onOpenURL` → coordinator → `MainTabView` switches to Home → `HomeFlowView` pushes the route.
- `LocalBuzzTests/Chunk7DetailTests.swift` — formatters (incl. overnight/DST/zone-fallback cases), availability + wording, deep-link parsing (rejects foreign hosts/http/unknown paths), share text, engagement wire strings + idempotency key, report rules, saved sorts.

**Key porting decisions:**

1. **`EngagementRepository` landed here, not in Chunk 15.** The master table puts it in 15, but all three detail ViewModels call it on every action; shipping a stub would have meant rewriting them. Chunk 15 now only needs to wire the *remaining* call sites (Home/Explore cards, Buzz, Notifications, …).
2. **Shared `DetailSupport` instead of triplicated ViewModel code** (Android copies report/cooldown logic into each ViewModel). Behavior identical; unit-testable once.
3. **Per-tab stacks each register the same `DetailRoute` set** — the resolution of the "single shared `NavHost` vs per-tab `NavigationStack`" question Chunk 1 flagged, for detail screens at least. Cross-tab hops (e.g. Home → business → event) stay inside one tab's stack, so the back-stack matches Android's for every flow Android's detail screens support.
4. **Universal Links are code-complete but not active** — same state as Android's App Links (domain not hosted). See `ios/README.md` "Universal Links": AASA template at `ios/universal-links/apple-app-site-association`, entitlements file at `ios/LocalBuzz/App/LocalBuzz.entitlements`, **deliberately not wired into `project.yml`** (unsigned first Mac build would risk failing on an Associated Domains entitlement with no team).
5. Parity detail kept: Android's Special screen shows the original price with no strikethrough, and sorts/labels/section titles/empty-state copy are copied verbatim, rather than "improved".

**Known issues / unverified:**

1. **No `xcodebuild build`/`test`/`swiftlint` run** — and no Swift compiler at all this session; expect first-compile fixes (likely candidates: `@MainActor` isolation on `ExternalIntents.launchShare` call sites inside helper methods, non-Sendable captures in `SavedViewModel`'s `TaskGroup`, `[String: Any]` payload in `EngagementRepositoryImpl`).
2. **Saved Items has no entry point.** Android reaches it from the Account tab (Chunk 14, unwritten on iOS). `DetailRoute.saved` and the screen are done and registered; Chunk 14 just needs `path.append(DetailRoute.saved)` (Account must also call `.detailDestinations`).
3. **Event/Special/Business detail → Notifications deep-link handling** (Chunk 13) can reuse `DeepLinkCoordinator`/`LocalBuzzDeepLinks.resolve` as is.
4. `recordEngagement` is a no-op in practice until Cloud Functions are deployed (Spark plan) — failures are swallowed by design, matching Android.
5. Event "Add to Calendar" still depends on the `Info.plist` calendar usage-description gap already logged by 9b.
6. Similar-events/specials rails render as plain secondary buttons — matches Android's current UI, not a gap.

**NEXT_CHUNK_HANDOFF:**
1. Mac-verify all thirteen outstanding chunks together, then mark them verified.
2. **8b (Business management UI)** is the only remaining independent iOS feature chunk besides 3c's remainder; 11/15 stay blocked on 3c's Buzz/Engagement/Blocks domain.
3. Chunk 14 must add the Saved Items entry point (item 2 above).

### Chunk 8b — Business management: UI (2026-12-17)

**Status: source written, build verification NOT run — same Windows/no-Xcode constraint as every prior chunk** (Linux container, no Swift toolchain, so not even a syntax check was possible). This is now a **14-chunk verification backlog (1, 2, 3a, 4, 3b, 6, 5, 8a, 9a, 10a, 9b, 10b, 7, 8b)** that needs one combined Mac session.

Read in full: every file under Android's `feature/business/` except `discovery/` (routes, nav graph, list, dashboard, edit, verification, analytics, register, events, specials), `ContentLifecycle.kt`, `ProfileCompleteness.kt`, `BusinessProfileValidation.kt`, `BusinessHoursValidation.kt`, `BusinessCategory.kt`, `BusinessRegistrationPointerStore.kt`, `GeocodingRepository.kt`. Built against 8a's `BusinessManagementRepository`.

What shipped, under `ios/LocalBuzz/`:

- `Domain/UseCase/Business/` — `ContentLifecycle`, `ProfileCompleteness`, `BusinessCategory`, `BusinessProfileValidation`, `BusinessHoursValidation` (all 8a skipped; pure, ported 1:1 incl. error wording).
- `Feature/Business/List|Dashboard|Edit|Verification|Analytics|Register|Events|Specials/` — `*UiState` + `*ViewModel` + `*Screen` for My Businesses, dashboard (Draft/Published/Expired tabs + per-row lifecycle actions), edit business, verification request, analytics cards, the 6-step registration stepper (identity → contact → location → hours → images → review, write-through drafts, resume pointer), event editor and special editor (create/edit, preview, save draft, publish/unpublish/duplicate/delete, client-generated working id reused on retry).
- `Feature/Business/BusinessManagementNavigation.swift` — `BusinessManagementRoute` + `.businessManagementDestinations(dependencies:path:)`, containers own ViewModels via `@StateObject`. Android's `popUpTo` cases map to `removeLast()` + `append` (register→dashboard, duplicate→edit new copy).
- `Feature/Business/BusinessSupport.swift` — Kotlin-default-arg helpers on the repository (`patchBusinessProfile`/`patchBusinessLocation`, default `limit` 50), `PickImageButton` (PhotosPicker), `PickDocumentButton` (`fileImporter`), `UserDefaultsBusinessRegistrationPointerStore`, label formatters, checkbox/radio/menu primitives.
- `LocalBuzzTests/Chunk8bBusinessUITests.swift` — lifecycle rules, completeness weights, category vocabulary, all validators (incl. overnight/overlap hours), tab→status mapping, labels, per-screen validation helpers, cost/window fallbacks, pointer store round-trip, route hashing.

**Key porting decisions:**

1. **Geocoding reuses `LocationRepository.resolveManual`** (like 9b's create-trip) instead of porting Android's separate `GeocodingRepository`; it returns a label-only selection with `geo == nil` where Android returns `null`, so `resolved.geo ?? state.geo` is behaviorally identical.
2. **Parity kept even where Android is rough:** event/special start/end are raw **epoch-seconds** text fields (not date pickers), category/cost shown as raw wire values, "Closed" checkbox hours editor, edit screen has no category picker, no delete confirmation dialogs, dashboard doesn't reload when returning from an editor. Android's non-wrapping button rows scroll horizontally on iOS so nothing is clipped.
3. **Registration "claim" prefill (`RegisterBusinessPrefill`) is deferred** to the business-discovery chunk, which is the only caller.
4. **Resume-draft pointer** is `UserDefaults` (Android: Preferences DataStore), keyed per uid, same two fields.
5. The type scale has no `titleLarge`/`headlineSmall`; Android uses Material's un-overridden defaults, so `BusinessTextStyles` hard-codes 22/24pt.

**Known issues / unverified:**

1. **No build/test/lint run** (no Swift compiler). Likely first-compile fixes: non-Sendable captures in `MyBusinessesViewModel`/`BusinessAnalyticsViewModel` task groups, single-argument `onChange(of:)` deprecation warnings (kept so iOS 16 still builds), `@Published private(set)` mutation from `transition` closures.
2. **Backend rules blockers carry over from Android (`BUSINESS_MANAGEMENT.md` §5/§6):** logo/cover/event/special/verification uploads, `analyticsDaily` reads and `setBusinessStatus` fail with `.permissionDenied` for non-admin owners until `storage.rules`/`firestore.rules` change. Not an iOS bug.
3. **No entry point yet.** Android reaches this graph from Account → My Businesses (Chunk 14). Chunk 14 should do `path.append(BusinessManagementRoute.list)`; its stack must call both `.businessManagementDestinations(...)` and `.detailDestinations(...)` (the dashboard pushes `DetailRoute` for "View listing"/"View public page").
4. **Verification document/Photos pickers need Info.plist usage strings only if the photo library is accessed outside `PhotosPicker`** — it isn't, so none were added.
5. **Manager-access screens** the master plan's Chunk 8 list mentions do not exist in Android's `feature/business` (managers are only a read-side role), so none were invented.
6. Business-discovery UI (`feature/business/discovery/`) remains its own future chunk.

**NEXT_CHUNK_HANDOFF:**
1. Mac-verify all fourteen outstanding chunks together, then mark them verified.
2. Remaining iOS work: 3c's Buzz/Engagement/Blocks remainder (blocks 11/15), 11 Buzz, 12 Billing, 13 Notifications, 14 Account (must add the My Businesses and Saved Items entry points), 15 Analytics wiring, 16 Polish, and the separate business-discovery chunk.

### Chunk 14a — Account: home, profile, interests, location, static screens (2026-12-17)

**Status: source written, build verification NOT run — no Swift toolchain in this Linux container (not even a syntax check).** This is the **a-half** of Chunk 14: everything Android's `feature/account/` offers whose iOS dependencies already exist. The rest is deferred as **14b** (below).

Read in full: Android `AccountScreen/ViewModel/UiState/Navigation`, `editprofile/`, `interests/`, `location/`, `help/`, `about/`, `privacy/`. NOT read (deferred with their screens): `feedback/`, `export/`, `delete/`, `blockedusers/`, `subscription/`, `ACCOUNT_PRIVACY.md`, `ADMIN_OPERATIONS.md`.

What shipped, under `ios/LocalBuzz/`:

- `Feature/Account/AccountScreen|ViewModel|Navigation.swift` — the Account tab (`AccountFlowView`, own `NavigationStack`), profile header, all four sections with Android's row titles/order, sign-out confirmation (via `SessionCoordinator`, then `MainTabView(onSignedOut:)` → `RootView` re-runs `AppStartResolver`).
- `Feature/Account/EditProfile/`, `Interests/`, `Location/`, `Support/SupportScreens.swift` (Help, About, Privacy) — ported screen-for-screen with verbatim strings.
- `Feature/Account/AccountLogic.swift` — pure logic (plan badge, validation, gender mapping, ISO dates, interest toggling, radius clamp, recents).
- `Domain/Repository/ProfileImageRepository.swift` + `Data/Repository/ProfileImageRepositoryImpl.swift` — promoted from the onboarding uploader (upload delegates to it; delete via `Storage.reference(forURL:)`).
- `AppDependencies` gained `publicProfileRepository`, `accountRepository`, `profileImageRepository`. `MainTabView` `.account` now hosts `AccountFlowView`; "My trips" switches to the Trips tab.
- Entry points wired: Saved items → `DetailRoute.saved`; My businesses → `BusinessManagementRoute.list` (stack registers `.detailDestinations` + `.businessManagementDestinations`).
- `LocalBuzzTests/Chunk14AccountTests.swift`.

**Deferred to 14b (rows show a "Coming soon" alert):** Subscription (Chunk 12), Notifications (Chunk 13), Blocked users (needs 3c Blocks domain), Send feedback, Export my data, Delete account (need feedback/export/deletion repositories + reauth), Community Guidelines (Chunk 11), Debug info (debug-only, intentionally skipped).

**Known issues / unverified:**
1. No build/test/lint run. Likely first-compile fixes: `Binding(get:set:)` with method references, `onChange` single-argument form (iOS 16), main-actor isolation in VM tasks.
2. Plan line can't show "billing issue" yet: iOS `EntitlementStatus` has only `isProActive`/`configurationState` (Chunk 12). Unconfigured billing reads as blank (Android UNKNOWN).
3. Android's permission launcher has no iOS counterpart: "Use current location" calls `getCurrentDeviceLocation()` directly, which prompts. Moderator/admin flags aren't surfaced (Android uses them only for the debug menu).
4. Edit-profile photo upload has no progress fraction (indeterminate spinner).
5. Profile-photo writes depend on the same storage/firestore rules as Android; not verified against the emulator.

**NEXT_CHUNK_HANDOFF:**
1. Mac-verify all fifteen outstanding chunks together.
2. Remaining: 14b (above), 3c's Buzz/Engagement/Blocks remainder, 11 Buzz, 12 Billing, 13 Notifications, 15 Analytics wiring, 16 Polish, business discovery. As 12/13/3c land, replace the matching `comingSoon` rows in `AccountFlowView`.

### Chunk 14b — Account: feedback, data export, delete account (2026-12-17)

**Status: source written, build verification NOT run — no Swift toolchain in this Linux container.**

Read in full: Android `feedback/`, `export/`, `delete/`, `PrivacyRepository`, `DataExportRepository`, `AccountDeletionRepository` (+ impls, mappers, models), `InitiateAccountDeletionUseCase`, `OwnedBusinessesDataSource`. `ACCOUNT_PRIVACY.md`/`ADMIN_OPERATIONS.md` were NOT read; no in-app admin surface was ported.

What shipped, under `ios/LocalBuzz/`:
- Domain: `PrivacyRepository` (+`FeedbackCategory`), `DataExportRepository` + `DataExportRequest`/`DataExportStatus`, `AccountDeletionRepository` (+`BusinessDisposition[Choice]`), `UseCase/Account/InitiateAccountDeletion`.
- Data: `AccountPrivacyRepositoriesImpl.swift` (feedback → Firestore `feedback`, same combined `message` field as Android; export/deletion via callables `requestDataExport`/`deleteDataExport`/`createDataExportDownload`/`requestAccountDeletion`; export history via Firestore listener, sorted in memory; owned businesses = `ownerUid` query).
- Feature: `Feature/Account/Feedback|Export|Delete/` (UiState+ViewModel+Screen), rows and Help's feedback links now live.
- `AppDependencies`: `privacyRepository`, `dataExportRepository`, `accountDeletionRepository`.
- Tests added to `Chunk14AccountTests.swift` (`Chunk14bAccountTests`).

**Decisions / deviations:**
1. **Apple re-auth added** (`AuthRepository.reauthenticateWithApple`, protocol-extension default so test fakes still compile). Android has no Apple; without it Apple users could not complete deletion (App Store requires in-app deletion). Google/Apple re-auth reuse the Auth chunk's buttons.
2. Sign-in method choice: Android's `firstOrNull()` on a list; iOS `Set` is unordered, so priority is google > apple > email.
3. `observeLatestDeletionRequest`/`cancelDeletion` not ported (no screen uses them yet; belongs with a pending-deletion status UI).
4. After a successful deletion request the flow calls `onSignedOut` (re-runs `AppStartResolver`), same as Android's `onDeletionRequested = onSignedOut`.
5. Account destinations now own their ViewModels through `StateObjectHost` (@StateObject) so host re-renders don't reset forms (also applied to 14a screens).
6. Feedback "Details" uses `TextEditor` (design-system text field has no multiline).

**Known issues / unverified:**
1. No build/test/lint run. Possible first-compile fixes: `Sendable` capture of the `[String: Any]` payload in `AccountDeletionRepositoryImpl.requestDeletion`; `AsyncThrowingStream` wrapper in `DataExportRepositoryImpl.observeExportRequests`.
2. Export and deletion callables are not deployed (Spark plan, same as Android) — those screens fail gracefully with their error messages until the backend ships.
3. Feedback writes depend on the existing `feedback` Firestore rule.
4. The Subscription step's copy says "Account > Subscription", but that row is still a "Coming soon" alert until Chunk 12.

**Still "Coming soon" in Account:** Subscription (12), Notifications (13), Blocked users (3c Blocks), Community Guidelines (11), Debug info (skipped).

**NEXT_CHUNK_HANDOFF:**
1. Mac-verify all sixteen outstanding chunks together.
2. Remaining: 3c's Buzz/Engagement/Blocks remainder, 11 Buzz, 12 Billing, 13 Notifications, 15 Analytics wiring, 16 Polish, business discovery. Replace the remaining `comingSoon` rows in `AccountFlowView` as 12/13/3c/11 land.

### Chunk 12 — Billing: RevenueCat entitlements, paywall, subscription status (2026-12-17)

**Status: source written, build verification NOT run — no Swift toolchain in this Linux container.** No purchase, StoreKit or sandbox run was possible.

Read in full: Android `core/billing/` (models, `EntitlementRepository`, all of `revenuecat/`), `RevenueCatEntitlementRepository`, `feature/subscription/` (UiState, ViewModel, Screen, `strings_subscription.xml`), `feature/account/subscription/`, `SubscriptionFeatureGates`, and every gate usage site (`grep` for `isProUnlocked`/`isProActive`/`entitlementStatus`/`SubscriptionRoute`). NOT read: `REVENUECAT_ANDROID.md`, `REVENUECAT_WEB_SETUP.md`, `STRIPE_SETUP.md`, `BILLING_BACKEND.md` (manual store/dashboard steps below are therefore from the chunk plan, not those docs).

What shipped, under `ios/LocalBuzz/`:
- `Core/Billing/RevenueCat/` — `RevenueCatModels` (constants `pro`/`localbuzz_pro_monthly`/`localbuzz_pro_yearly`, 7-state `RevenueCatEntitlementState`, snapshots, outcomes, `GateState`/`GeminiQuotaTier`/`SubscriptionGates`, analytics event names, `RevenueCatAvailability`), `RevenueCatClient` protocol, `LiveRevenueCatClient` (**the only file importing the SDK**), `IntroOfferText`, `RevenueCatIdentityCoordinator` (Firebase UID = App User ID; configure on first sign-in, `logIn` on switch, `logOut` on sign-out), `RevenueCatEntitlementRepository` (thin `EntitlementRepository` conformance + full `state`/`observeState()`/offerings/purchase/restore).
- `Feature/Subscription/` — paywall (`SubscriptionViewModel`/`Screen`) and Account → Subscription status (`AccountSubscriptionViewModel`/`Screen`).
- `AppDependencies.revenueCatRepository`; `entitlementRepository` now defaults to it (replacing `NoOpEntitlementRepository`), so Home's sponsored ranking and the Gemini discovery quota client now read real entitlements with no further change. `start()` is called at launch when Firebase is configured.
- Account: Subscription row → status screen → "Upgrade to Pro" → paywall (same two-screen shape as Android); Account header's plan line now observes real state (BILLING_ISSUE now reachable).
- `LocalBuzzTests/Chunk12BillingTests.swift`.

**Decisions / deviations:**
1. **iOS copy adaptations** (store-specific only): recurring disclosure says "Settings > Apple ID > Subscriptions"; restore-not-found says "Apple ID"; manage URL for App Store = RevenueCat `managementURL`, falling back to `https://apps.apple.com/account/subscriptions` (Android hard-codes a Play deep link).
2. SDK key comes from Info.plist `RevenueCatPublicSDKKey` (same pattern as Maps/Gemini). Missing ⇒ `.notConfigured` (distinct state, never "free").
3. `isFromCache` is always false: the iOS SDK doesn't expose cache provenance, so the "Offline — last known status" banner won't appear.
4. Intro-offer text: only free trials are formatted ("7 days free"); paid intro prices return nil. (Android's own formatter is still a `null` stub.)
5. **Debug-menu entitlement override not ported** (belongs with the unported Debug screen). `SubscriptionFeatureGates`' per-feature flows are collapsed into the pure `SubscriptionGates.gateState/quotaTier(for:)` functions; call `revenueCatRepository.observeState()` and map.
6. The `RevenueCatUI` product listed in `project.yml` is unused (we use our own paywall, like Android).

**Manual steps still required (cannot be done in code):** add `RevenueCatPublicSDKKey` (the **public** iOS SDK key, never the secret) to Info.plist; add an iOS app to the same RevenueCat project; create App Store Connect subscriptions `localbuzz_pro_monthly` / `localbuzz_pro_yearly`, attach them to the `pro` entitlement and the `default` offering; add the In-App Purchase capability in Xcode; test with a StoreKit config/sandbox account.

**Known issues / unverified:**
1. No build/test/lint run. Highest-risk compile points: RevenueCat 5.x API names in `LiveRevenueCatClient` (`customerInfoStream`, `PurchaseResultData`, `introductoryDiscount.paymentMode`, `SubscriptionPeriod.Unit`, `Store` cases, `ErrorCode` cases), and `NSLock.withLock` usage.
2. Chunk 11 (Buzz) doesn't exist yet, so its gate stub does not exist to resolve; when 11 is written it must read `SubscriptionGates.gateState(for: revenueCatRepository.state)` and navigate to `AccountRoute.paywall`-equivalent (the paywall is currently only reachable from Account).
3. Server-side entitlement enforcement (webhook → `entitlements/{uid}`, Gemini quotas) is backend work not present on the Spark plan.

**NEXT_CHUNK_HANDOFF:**
1. Mac-verify all seventeen outstanding chunks together; first compile will surface the RevenueCat API mismatches above.
2. Remaining: 3c's Buzz/Engagement/Blocks remainder, 11 Buzz (use the gates above), 13 Notifications, 15 Analytics wiring, 16 Polish, business discovery. Account rows still "Coming soon": Notifications (13), Blocked users (3c), Community Guidelines (11).

### Chunk 13 — Notifications: push plumbing, feed, detail, settings (2026-12-17)

**Built (written blind — no Swift toolchain here; build verification NOT run):**
- Domain: `AppNotification`, `NotificationTypes`, `NotificationDestination` + `resolveNotificationDestination` (allowlist; raw `deepLink` is never opened), `NotificationTimeFormatter`; repositories `NotificationRepository`, `FcmTokenRepository` (platform `ios`), `NotificationPreferencesRepository` (merge write to `users/{uid}/private/profile`).
- Data: Firestore impls in `Data/Repository/NotificationRepositoriesImpl.swift`.
- Push plumbing (`Core/Notifications/`): `PushAppDelegate` via `@UIApplicationDelegateAdaptor` (APNs token → `Messaging.apnsToken`, FCM token refresh, foreground banner/sound/badge, tap → router), `PushBridge`, `PushTokenService` (register/touch-throttled-4h/remove; token id = SHA-256(per-install UUID) first 32 hex), `PendingNotificationDeepLinkStore`, `NotificationRouter`.
- Tap routing reuses Chunk 7's `DeepLinkCoordinator` (`open(_:)` added) for event/special/business; trips go to the Trips tab (`pendingTripId`); a tap while signed out is held and routed after Main appears.
- Sign-out removes the FCM token with the pre-sign-out uid (`SessionCoordinator.pushTokenService`).
- Screens (`Feature/Notifications/`): Notification Center (Home bell → `HomeRoute.notifications`), Detail, Settings (also Account → Notifications row via `AccountRoute.notificationSettings`).
- Config: `aps-environment` added to `LocalBuzz.entitlements`; `UIBackgroundModes: remote-notification` and `CODE_SIGN_ENTITLEMENTS` added to `project.yml` (the entitlements file was previously not referenced by the project, so Associated Domains was also not being applied — now it is).
- Tests: `Chunk13NotificationsTests.swift` (resolver, time formatter, token id vector, stores, toggles, overlay logic).

**Manual steps (cannot be done here):**
1. Apple Developer: enable Push Notifications for the App ID; create an APNs auth key (.p8).
2. Firebase Console → Project settings → Cloud Messaging → upload the APNs key.
3. In Xcode confirm the Push Notifications + Background Modes (Remote notifications) capabilities show after `xcodegen`. Use `aps-environment` = `production` for release builds.
4. Backend notification Cloud Functions are not deployed (Spark plan), same as Android — push delivery cannot be tested end to end.

**Known issues / deviations:**
1. No build/test run. Riskiest compile points: `UNUserNotificationCenterDelegate` async method signatures, `Messaging.messaging().token()` async throws, `StateObjectHost` autoclosure use in `HomeRoute` destinations.
2. Buzz-thread notification taps do nothing until Chunk 11 (no destination exists).
3. Data-export/account-deletion taps don't navigate (same as Android's `AccountArea`).
4. "Mark as unread" and "Dismiss" are client-side only (rules forbid client un-read/delete), as on Android.
5. iOS permission has no re-promptable "denied" state: a denial maps to Android's PERMANENTLY_DENIED copy ("Open settings"). Android notification channels have no iOS equivalent.
6. The center's per-row ⋯ and the toolbar overflow use SwiftUI `Menu`.

**NEXT_CHUNK_HANDOFF:**
1. Mac-verify all eighteen outstanding chunks together.
2. Remaining: 3c's Buzz/Engagement/Blocks remainder, 11 Buzz (wire `.buzzThread` in `NotificationRouter.route` and read the subscription gates), 15 Analytics wiring, 16 Polish, business discovery. Account rows still "Coming soon": Blocked users (3c), Community Guidelines (11).

### Chunk 3c-remainder — Buzz/Block data layer + Blocked Users (2026-12-17)

**Built (written blind — build verification NOT run):**
- Domain: `Domain/Model/Buzz.swift` (`Block`, `BuzzChannel`+status, `BuzzMessage`, `BuzzMessagePage`, `BuzzModerationCheckResult`, `ModerationStatus`, `BuzzReactionEmoji` (closed set of 6), `BuzzReaction`, `BuzzReactionSummary` + `summarize(myUid:)`); `Domain/Repository/BuzzRepository.swift` (`BuzzRepository`, `BlockRepository`).
- Data: `BuzzDto.swift`, `BuzzMapper.swift` (create/edit/soft-delete/reaction maps; create map forces `moderationStatus: approved`, empty labels/counts), `BuzzRepositoriesImpl.swift` (channels incl. geo `center` query, live tail + older page + replies, send with optional image upload to `buzz/{channel}/{uid}/{msgId}/{msgId}.jpg` before creating the doc, edit, soft delete, reactions, `moderateBuzzMessage` callable, moderator status/label writes, blocks).
- Use cases: `ObserveVisibleBuzzMessagesUseCase` (client-side block filtering), `ResolveNearestBuzzChannelUseCase` (50 mi default).
- UI: Account → "Blocked users" row now opens the real screen (`Feature/Account/BlockedUsers/`).
- `AppDependencies.buzzRepository` / `.blockRepository`. Engagement was already shipped in Chunk 7 — nothing further.
- Tests: `Chunk3cBuzzBlocksTests.swift`.

**Known issues / deviations:**
1. No build/test run. Riskiest: `@DocumentID` memberwise inits in the test, `putDataAsync` progress closure Sendable-ness, `mapStream` generic over non-Sendable snapshots.
2. Missing doc → `.notFound` (Android's `!!` would throw); image compression uses UIKit's renderer rather than Android's sampled decode, same limits (1600 px, JPEG 85→50, 8 MB cap).
3. Reaction writes and `moderateBuzzMessage` are expected to fail until the rules change/Blaze plan land (same as Android).
4. Block *action* (blocking a user from Buzz) belongs to Chunk 11's UI.

**NEXT_CHUNK_HANDOFF:**
1. Mac-verify all nineteen outstanding chunks together.
2. Remaining: 11 Buzz (UI; wire `.buzzThread` in `NotificationRouter.route`, subscription gates), 15 Analytics wiring, 16 Polish, business discovery. Account row still "Coming soon": Community Guidelines (11).

### Chunk 11 — Buzz: channel, thread, report, guidelines, Pro gate (2026-12-17)

**Built (written blind — build verification NOT run):**
- `Feature/Buzz/`: `BuzzViewModel` (entitlement-gated; resolves nearest channel from the private profile's `homeGeo`; live block-filtered message stream; slow-mode ticker; compose/edit/reply/send with optional image; moderation check; delete/block/report/reactions; older-page loading; moderator actions), `BuzzScreen` (gate / loading / no-channel / error / content, header with connection dot + slow-mode icon + guidelines button, dismissible guidelines banner, offline banner, message list), `BuzzMessageBubble` (menu + long-press context menu, per-message live reactions, deleted/hidden/removed states), `BuzzComposer` (PhotosPicker attach, counter at >900, slow-mode countdown), thread (`BuzzThreadViewModel`/`Screen`), report (`BuzzReportViewModel`/`Screen`, Buzz's 7 reasons, 1-min cooldown, reuses `ReportContentSheet`), `BuzzGuidelinesScreen`, `BuzzFlowView` (Buzz tab stack).
- `BuzzModeratorStatusDataSource` (ID-token `moderator` claim).
- Wiring: Buzz tab → `BuzzFlowView`; Account → Privacy → Community Guidelines → `AccountRoute.guidelines` (no more "Coming soon" rows except Debug info, intentionally skipped); `NotificationRouter` now publishes `pendingBuzzThread` and `MainTabView` switches to the Buzz tab → thread opens.
- **Entitlement gate: resolved against Chunk 12's real `RevenueCatEntitlementRepository`** (`SubscriptionGates.gateState`): loading → spinner, locked → "Join the conversation with LocalBuzz Pro" gate with "View Pro Plans" (pushes `SubscriptionScreen` on the Buzz stack) and "Restore access" (`refresh()`, same as Android — not a store restore), unlocked → channel. No stub remains.
- Tests: `Chunk11BuzzTests.swift`.

**Known issues / deviations:**
1. No build/test run. Riskiest: `BuzzViewModel` state mutations through `updateContent` inside nested Tasks, `ScrollViewReader` + `onAppear`-based older-page paging (Android uses first-visible-index ≤ 2), `PhotosPicker` + single-arg `onChange`.
2. Snackbars → a small bottom toast (`.buzzToast`); Android dropdown menus → SwiftUI `Menu` + long-press `contextMenu`.
3. As on Android, tapping a reaction always *sets* it (never removes); `removeReaction` exists but no UI calls it. Reaction writes fail with permissionDenied until the rules change — silently ignored.
4. M3 baseline tertiary colour is hard-coded in `BuzzColors` (the iOS design system has no tertiary token).
5. `newMessageIndicatorVisible`/`JumpToLatest` exist in state as on Android but neither platform renders an indicator; the list auto-scrolls to the newest message.
6. Moderation + reactions + push depend on undeployed backend/rules (Spark plan).

**NEXT_CHUNK_HANDOFF:**
1. Mac-verify all twenty outstanding chunks together.
2. Remaining: 15 Analytics wiring, 16 Polish, business discovery (Gemini).

### Chunk 15 — Analytics & config wiring (2026-12-17)

**Audit result (the main finding):** Android's *call sites* are already fully mirrored on iOS. A name-by-name diff of every `analyticsLogger.logEvent(...)` call across the Android tree vs `ios/LocalBuzz` matches 1:1 (content_card_opened ×10, content_saved ×5, directions_opened, content_shared, home_*, explore_*, *_detail_viewed, all RevenueCat paywall events). Every `recordEngagement` call site in Android's Event/Special/Business detail and Report view-models (save/unsave, share, directions, calendar/ticket/source/offer/coupon/phone/website/social, detail view, report submitted) has an iOS counterpart from Chunk 7; the callable name/payload is identical (`EngagementRepositoryImpl`). Nothing was missed.

**Built (written blind — build verification NOT run):**
- `Core/Analytics/AnalyticsEvents.swift`: the closed 19-event `AnalyticsEvent` enum (names identical to `ANALYTICS_EVENT_NAMES`), `SensitiveParamGuard` (same 18 key patterns), `ConsentState`/`ConsentStore` (`UserDefaults`; analytics on, crash reporting on, marketing off by default), `DefaultPrivacyAnalyticsLogger` (consent gate → key filter → raw logger).
- `Core/Config/AppConfig.swift`: `AppConfigContract` (24 specs + `searchRadiusOptions`, same defaults/clamp bounds), `AppConfigSnapshot`, `DefaultAppConfigRepository` over Firebase Remote Config (defaults applied once, synchronous reads, swallowed refresh failures, 0 s debug / 1 h release fetch interval), `MaintenanceGate`, `SemanticVersion`/`VersionGate`.
- `AppDependencies.privacyAnalyticsLogger` / `.appConfigRepository`; tests in `Chunk15AnalyticsConfigTests.swift`.

**Deviations / known issues:**
1. Parity with Android: `PrivacyAnalyticsLogger`, the gates and `AppConfigRepository` are **infrastructure only** — Android feature code doesn't call the 19-event logger, nothing calls `refresh()` except the (unported) admin Config screen, and no UI consumes `MaintenanceGate`/`VersionGate`/feature flags. iOS matches; wiring them in would be new behavior, not a port. If product wants them live, that's a cross-platform decision.
2. No consent-toggle UI exists on Android either, so none was added.
3. `AdminCrashReporter` is unused on Android (admin module isn't ported) — skipped. Crashlytics itself is not yet linked on iOS (not in `project.yml`).
4. The Firestore-`appConfig` vs Remote Config split documented in `ANALYTICS_AND_CONFIG.md` §3 (admin writes don't reach the read path) is inherited as-is.
5. No build/test run.

### Chunk 16 — Polish & App Store prep (2026-12-17) — PARTIAL (Mac/Apple-account items outstanding)
Done: tap-target/trait fixes on four tap-gesture rows; Info.plist usage strings; `LaunchBackground` colour + `UILaunchScreen` config; `PrivacyInfo.xcprivacy`; `IOS_APP_STORE_PREP.md` (metadata draft, privacy label, ATS finding, open gaps). Details and the honest list of what was NOT done (VoiceOver/Dynamic Type runs, screenshots, TestFlight, AppIcon art, Google Sign-In URL scheme, store copy) are in that file. Nothing built or run.

### Business discovery chunk — Gemini business discovery (2026-12-17)
Android reference: `data/repository/ExternalBusinessDiscoveryRepositoryImpl.kt`, `data/datasource/businessdiscovery/*`, `feature/business/discovery/*`, `RegisterBusinessPrefill`. **Written blind — build verification NOT run.**

**Built:**
- Domain: `Domain/UseCase/BusinessDiscovery/BusinessDiscoveryContracts.swift` (request/result/quota/candidate/hours types, `DiscoveryBusinessCategories`).
- Data: `Data/DataSource/BusinessDiscovery/` — provider contracts, `GeminiGroundedBusinessSearchProvider`, `GeminiBusinessExtractionProvider` (reuses `GeminiApiModels.swift`/`GeminiAvailability`/`executeGeminiRequestWithRetry` from Chunk 10 as flagged; all-or-nothing batch bounds check incl. weekday keys and `HH:mm`), `BusinessDiscoveryCandidateValidator` (same 150 mi / 50 cap / dedupe / confidence bands / candidate-id hash as Android), `BusinessDiscoveryQuotaClient` (own `businessDiscoverySearchCount`), `BusinessDiscoveryRegisteredExclusion` (geo query, 0.25 mi). `Data/Repository/ExternalBusinessDiscoveryRepository(+Impl)`: same pipeline as Android incl. auto-publish via `createDiscoveredBusiness`, best-effort event discovery for the same destination, Firestore read-back reconcile.
- `AppDependencies.externalBusinessDiscoveryRepository`.
- UI `Feature/Business/Discovery/`: Setup (inline category/radius chips, quota line), Results (loading phases, error/empty/quota/not-configured states, partial banner), Detail (status wording, hours, source, Visit Website/Original Source, Claim), card, `BusinessDiscoveryFlowView` (shared VM, same pattern as `TripEventDiscoveryFlowView`).
- Entry: Explore's "Can't find it?" prompt now pushes `ExploreRoute.discoverBusinesses` (replacing the "Coming soon" alert); only navigates when Explore's active location has coordinates (as Android). Claim → `BusinessManagementRoute.registerPrefilled(RegisterBusinessPrefill)` → same wizard, `RegisterBusinessViewModel(prefill:)` applies it only on a fresh wizard (no resumed draft). `ExploreFlowView` now also registers `.businessManagementDestinations`.
- Tests: `BusinessDiscoveryTests.swift`.

**Deviations / notes:**
1. Free-tier daily limit is 25 (not 5): Android's `BusinessDiscoveryQuotaClient` ships `FREE_DAILY_SEARCH_LIMIT = 25` with a `TEMP ... revert to 5` comment; mirrored as-is. iOS *event* quota still uses 5 (Chunk 10) — Android's event value not re-checked here.
2. Search/Results/Detail hide the system nav bar and use `LocalBuzzTopBar` (as Android's Scaffold top bar) inside the flow's nested `NavigationStack`; swipe-back inside the nested stack pops its own screens, outer back is the Setup top bar's button. Unverified on device.
3. The Setup/Results chip rows use a negative horizontal padding to cancel `FilterChipRow`'s own inset — cosmetic, check on a Mac.
4. Backend caveat unchanged: the Gemini key must be present (`GeminiAPIKey` Info.plist entry — still not wired, same known gap as Chunk 10), `firestore.rules` must allow the `aiUsage` increment and client `businesses` create; nothing exercised end to end.
5. Business-category icons use SF Symbols (`figure.run`, `bag.fill`, …) in place of Material icons.

**NEXT_CHUNK_HANDOFF:**
1. All planned chunks are now written. Next: Mac-verify all twenty-two outstanding chunks together (xcodegen, build, run tests/SwiftLint), then the Chunk 16 MAC items (`IOS_APP_STORE_PREP.md`).
2. Then fix whatever the first compile surfaces — expect a long tail (nothing has ever been compiled).

