# LocalBuzz — Setup

## Required Java version

**JDK 17 or newer.** Android Gradle Plugin 8.13 requires JDK 17 to run
(the app's own compiled code targets Java 11 — see `compileOptions` in
`app/build.gradle.kts` — but the *build tooling itself* needs 17+).

Recommended: [Eclipse Temurin 17](https://adoptium.net/) or the JDK bundled
with a recent Android Studio.

## Android Studio setup

1. Install **Android Studio** (Ladybug/2024.2 or newer recommended — anything
   that supports AGP 8.13 and Kotlin 2.1).
2. Open the project folder directly (`File > Open`, pick this directory).
3. Let Android Studio sync Gradle on first open — it will use the wrapper
   (`./gradlew`, pinned to Gradle 8.13) automatically.

## SDK requirements

| Component | Version |
|---|---|
| `compileSdk` | 36 (Android 16) |
| `targetSdk` | 36 (Android 16) |
| `minSdk` | 26 (Android 8.0) |
| Build-Tools | 36.0.0 |

Install via Android Studio's SDK Manager, or via command line:

```bash
sdkmanager "platform-tools" "platforms;android-36" "build-tools;36.0.0"
```

## How to build

```bash
cp local.properties.example local.properties
# edit local.properties and set sdk.dir to your Android SDK path

./gradlew test          # unit tests
./gradlew lint          # static analysis
./gradlew assembleDebug # debug APK -> app/build/outputs/apk/debug/app-debug.apk
```

Or use the bundled convenience script, which runs all three in order and
prints the final APK path:

```bash
./scripts/build-debug.sh
```

## How to run

- **Android Studio**: select the `app` run configuration and hit Run on an
  emulator or a connected device (minSdk 26+).
- **Command line**: `./gradlew installDebug` after starting an emulator or
  connecting a device with `adb devices` showing it attached.

### Switching the debug app-start destination

By default a debug build resolves its start destination for real, from
Firebase Auth session state + Firestore onboarding/account-status fields
(`AuthAppStartStateRepository`) — the same logic a release build uses. To
force a specific destination instead (Authentication, Verify Email,
Onboarding, Main, Account Status, or Deletion Pending) regardless of the
real session state:

- **Local override (persists across rebuilds, not committed):** set
  `DEBUG_START_DESTINATION=auth` (or `onboarding`, etc.) in `local.properties`.
- **In-app (session-only):** open **Account → Debug info** (debug builds
  only) and tap one of the six destination chips — this takes effect
  immediately (no restart needed) and reverts to real resolution if you
  tap the same chip again to deselect it.

This mechanism is compiled out of release builds — see
`BuildConfig.IS_DEBUG_MENU_ENABLED`, which is `false` for the `release`
build type, and `AccountScreen` hides the Debug info row entirely unless
it's `true`.

## Firebase backend setup

Full instructions — creating the Firebase project, registering the Android
app, Firestore/Storage setup, the Firebase CLI, and deploying — live in
[`FIREBASE_SETUP.md`](FIREBASE_SETUP.md). Short version: the downloaded
`google-services.json` goes at `app/google-services.json` (already listed in
`.gitignore` — never commit it). The Google Services and Crashlytics Gradle
plugins are already declared in the version catalog but are only *applied*
when that file exists (see the conditional block at the top of
`app/build.gradle.kts`), so the project keeps compiling for anyone who
hasn't set up Firebase yet.

You do not need a real Firebase project to develop locally — see
[`FIREBASE_SETUP.md`](FIREBASE_SETUP.md)'s emulator suite section
(`./scripts/run-emulators.sh`). To point a debug build at the emulators, set
`LOCALBUZZ_USE_FIREBASE_EMULATORS=true` in `local.properties` — release
builds can never enable this.

### Cloud Functions (Node.js)

```bash
cd functions
npm install
npm run lint
npm run build
npm test
```

Requires Node.js 22 (the pinned runtime — see `functions/package.json`
`engines` and `PROJECT_STATE.md`).

## How local uncommitted configuration should work

- `local.properties` — SDK path, plus non-secret dev conveniences
  (`DEBUG_START_DESTINATION`, `LOCALBUZZ_USE_FIREBASE_EMULATORS`, and
  eventually `REVENUECAT_PUBLIC_SDK_KEY` once RevenueCat is set up). Never
  committed (`.gitignore`'d). Copy `local.properties.example` to get
  started.
- `app/google-services.json` — real Firebase project config, never
  committed.
- `.firebaserc` — local Firebase CLI project selection, never committed
  (see `FIREBASE_SETUP.md`). `.firebaserc.example` (committed) has
  placeholders only.
- `functions/.env.local` / `functions/.secret.local` — local Functions dev
  overrides, never committed (see `SECRETS.md`).
- No secrets belong in `gradle.properties`, `BuildConfig`, or anywhere
  tracked by git. RevenueCat's key, when added, is a **public** SDK key only
  — secret keys never enter the Android app at all (see `APP_SPEC.md` §7–8,
  and `SECRETS.md` for the full breakdown).

## No secrets should be committed

Before committing, double check:

```bash
git status            # nothing named google-services.json, *.jks, *.keystore
git diff --cached      # no API keys, no service-account JSON
```

`.gitignore` already excludes the known-sensitive paths, but it's not a
substitute for looking.
