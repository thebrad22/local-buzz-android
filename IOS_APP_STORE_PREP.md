# iOS App Store prep (Chunk 16)

Everything here was prepared **without Xcode**. Items marked **MAC** cannot be done or verified in the Linux container.

## 1. Metadata (DRAFT — owner must review wording)
- **Name:** LocalBuzz (bundle `com.localbuzz.app`; availability on App Store Connect unchecked — MAC/ASC).
- **Category:** Primary Travel, secondary Lifestyle (suggestion; Android listing category not documented in repo).
- **Age rating:** user-generated content (Buzz chat) with reporting/blocking/moderation → answer "Unrestricted web access: No; UGC: Yes". Expect 12+/17+ depending on questionnaire; confirm in ASC.
- **Description / keywords / subtitle:** not written — the repo has no Android store copy to mirror (parity rule: don't invent product copy). Owner to supply; reuse the Play listing text.
- **Support / privacy URLs:** required by ASC; not in repo. Owner to supply.
- **Screenshots:** MAC — one golden-path run in Simulator for 6.9" and 6.5" iPhone (iPhone-only: `TARGETED_DEVICE_FAMILY: 1`).

## 2. Privacy "nutrition label" (derived from code, cross-check vs ACCOUNT_PRIVACY.md/SECRETS.md)
Mirrored in `ios/LocalBuzz/Resources/PrivacyInfo.xcprivacy`. Tracking: **No** (no ATT prompt, no tracking domains).
| Data type | Linked to user | Purpose |
|---|---|---|
| Email, Name, User ID | Yes | App functionality (account) |
| Precise/Coarse location | Yes | App functionality (nearby content, Buzz channel) |
| Photos | Yes | App functionality (profile photo, Buzz image) |
| Other user content | Yes | App functionality (Buzz messages, reports, feedback) |
| Purchase history | Yes | App functionality (RevenueCat entitlements) |
| Device ID (FCM token) | Yes | App functionality (push) |
| Product interaction, crash data, performance data | No | App functionality / analytics |
Caveats: the manifest only lists `AppFunctionality`; if the owner treats Firebase Analytics as "Analytics" purpose, add it in ASC. Third-party SDK manifests (Firebase, RevenueCat, GoogleMaps) ship their own. Required-reason API declared: UserDefaults `CA92.1`. Other required-reason APIs (file timestamps, disk space) were not audited — MAC (Xcode privacy report).

## 3. Info.plist / launch screen
- Added `NSLocationWhenInUseUsageDescription`, `NSCalendarsWriteOnlyAccessUsageDescription` (strings are new, not Android-derived — iOS-only copy). PhotosPicker needs no usage string.
- Launch screen: `UILaunchScreen` with `LaunchBackground` colour (#FAFAFA light / #121212 dark = Android `splash_background`). **No launch image / AppIcon artwork exists** in the repo (`AppIcon.appiconset` has no PNG; Android's icon is a vector drawable) — design asset needed. Brand splash itself is the in-app Splash screen (Chunk 4), as on Android.
- **ATS:** no `NSAppTransportSecurity` exceptions; no `http://` source in EXPLORE.md / GEMINI_EVENT_DISCOVERY.md. Nothing to change.
- **Open gap (not fixed):** Google Sign-In on iOS needs a `CFBundleURLTypes` entry with the `REVERSED_CLIENT_ID` from the real `GoogleService-Info.plist`, which isn't in the repo. Add after Firebase iOS app registration (MAC).

## 4. Accessibility audit (code review only — no VoiceOver/Accessibility Inspector run)
Fixed: four `.onTapGesture` rows (Saved row, Explore destination row, filter date options, recent-search chips) now carry button traits (+selected for radios) and ≥44pt height; destination/date rows combine children into one VoiceOver element. Top-bar location tap already had traits.
Not verifiable here: focus order, Dynamic Type at AX5 clipping, contrast in both themes, touch targets of every `Button` — **MAC** pass with Accessibility Inspector + Simulator at largest sizes.

## 5. Not done (needs Mac / Apple account)
TestFlight archive + upload; screenshots; AppIcon art; ASC listing; side-by-side Android/iOS drift pass; Mac build of all 21 earlier unverified chunks.
