# LocalBuzz — iOS client

Companion to the root `IOS_BUILD_PLAN.md` (authoritative chunk plan) and
`IOS_CHUNK_STEPS.md` (per-chunk action list). Read those first.

## Why there's a `project.yml` and no `.xcodeproj`

This repo's source of truth is `project.yml`, an [XcodeGen](https://github.com/yonaskolb/XcodeGen)
spec — the actual `.xcodeproj` is generated from it, not committed (see
`.gitignore`). This keeps the Xcode project file (normally a merge-conflict-
prone binary-ish plist) fully reviewable as text, same spirit as Android's
Gradle Kotlin DSL files.

**Chunk 1 was authored on Windows, where neither Xcode nor `xcodebuild`
exist.** Everything below (project.yml, Swift sources, Info.plist, asset
catalog stubs, SwiftLint config) was written and reviewed for correctness,
but **the `xcodebuild build` verification step has not been run** — this
needs a macOS machine. Do that before trusting this chunk as done; update
`IOS_BUILD_PLAN.md`'s chunk log with the real result once verified.

## First-time setup (on macOS)

```bash
brew install xcodegen swiftlint
cd ios
xcodegen generate
open LocalBuzz.xcodeproj
```

Xcode resolves the Swift Package dependencies (Firebase, GoogleSignIn,
GoogleMaps, RevenueCat — pinned versions in `project.yml`) automatically on
first open; this can take a few minutes.

### Firebase config

1. Register an iOS app for `com.localbuzz.app` in the existing Firebase
   project (Firebase Console, or `firebase apps:create ios` — see root
   `FIREBASE_SETUP.md`).
2. Download `GoogleService-Info.plist` and place it at
   `ios/LocalBuzz/App/GoogleService-Info.plist` (gitignored, same convention
   as Android's `app/google-services.json` — never commit it).
3. Add it to the Xcode project (drag into the `App` group, "Copy items if
   needed," add to the `LocalBuzz` target) if XcodeGen doesn't already pick
   it up via the `resources` path — check `project.yml` before assuming.

## Building and testing

```bash
xcodebuild -scheme LocalBuzz -destination 'generic/platform=iOS Simulator' build
xcodebuild -scheme LocalBuzz -destination 'platform=iOS Simulator,name=iPhone 15' test
swiftlint
```

Regenerate the Xcode project any time `project.yml` changes:

```bash
xcodegen generate
```

## What exists after Chunk 1

- Xcode project scaffold (via XcodeGen) with SPM dependencies pinned.
- `FirebaseApp.configure()` wired in the app entry point.
- 5-tab `TabView` shell (Home, Explore, Buzz, Trips, Account — exact order
  from Android's `TopLevelDestination.kt`), each tab a placeholder view with
  its own `NavigationStack`.
- No design tokens, no real screens yet — see `IOS_BUILD_PLAN.md` Chunk 2+.

## What exists after Chunk 2

- Full design-token set under `LocalBuzz/Core/DesignSystem/` (colors,
  typography, corner-radius/spacing scale, SF Symbol icon mapping) and every
  reusable component from Android's `core/designsystem/component/` package.
- `DesignSystemCatalog.swift`, a dev-only screen showing every token/
  component side by side (light + dark) for visual QA against Android.
- **Neither Chunk 1 nor Chunk 2 has been build-verified on a real Mac yet**
  (both were authored on Windows) — see `IOS_BUILD_PLAN.md`'s chunk log for
  the exact combined verification steps required before Chunk 3 starts.

## Universal Links (Chunk 7) — not yet active

The app already resolves `https://localbuzz.app/{events|specials|businesses}/{id}`
when handed the URL (`onOpenURL` → `DeepLinkCoordinator` → Home tab →
`DetailRoute`; parser in `Core/Navigation/LocalBuzzDeepLinks.swift`). Making an
*external* tap open the app needs three things that don't exist yet — the same
state as Android's `assetlinks.json` (`DEEP_LINKS.md` §3):

1. Host `universal-links/apple-app-site-association` (replace `TEAMID`) at
   `https://localbuzz.app/.well-known/apple-app-site-association` — served as
   `application/json`, no redirect. `localbuzz.app` isn't a live domain yet.
2. Wire `LocalBuzz/App/LocalBuzz.entitlements` into `project.yml`
   (`CODE_SIGN_ENTITLEMENTS: LocalBuzz/App/LocalBuzz.entitlements` under the
   `LocalBuzz` target's `settings.base`) and enable the Associated Domains
   capability on the App ID. **Deliberately not wired yet:** with no
   `DEVELOPMENT_TEAM` configured, an entitlements file can break the first
   unsigned Simulator build.
3. Verify on a device: `xcrun simctl openurl booted https://localbuzz.app/events/<id>`.
