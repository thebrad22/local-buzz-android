# LocalBuzz — Firebase Setup

This is the exact, manual, one-time setup needed to connect a real Firebase
project to this repository. Everything scriptable (rules deploy, Functions
build, emulator startup) is already automated in `scripts/` — this document
covers the parts that can only happen in the Firebase Console or via a
one-time CLI login, plus how the pieces fit together.

If you just want to develop locally without a real Firebase project at all,
skip to [Local development with the emulator suite](#local-development-with-the-emulator-suite) —
none of the Console steps below are required for that.

---

## 1. Create a Firebase project

1. Open the [Firebase Console](https://console.firebase.google.com/).
2. Click **Add project**.
3. Choose a project name (the project ID is auto-generated from it — you can
   edit the ID before creating the project; note it down, you'll need it for
   `scripts/set-firebase-project.sh`).
4. Choose whether to enable Google Analytics for the project (optional —
   LocalBuzz's own Firebase Analytics wiring in the app works either way, see
   `core/firebase/AnalyticsLogger.kt`).
5. **Record the project ID** — you'll use it everywhere below.
6. When you get to Firestore setup (§4), **choose the region carefully** —
   Firestore's location cannot be changed after the database is created
   without recreating the entire database.

## 2. Register the Android app

Package name: **`com.localbuzz.app`**

1. In the Firebase Console, go to **Project settings → General**.
2. Click **Add app → Android**.
3. Enter package name `com.localbuzz.app`.
4. Nickname/SHA-1 are optional at this step (SHA-1/SHA-256 are needed later
   for Google Sign-In and App Check Play Integrity — see §7).
5. Download the generated `google-services.json`.
6. Place it at:
   ```text
   app/google-services.json
   ```
   Do not edit the file's contents by hand — if anything about it looks
   wrong, re-download it from the Console instead.

Once that file exists, `app/build.gradle.kts` automatically applies the
Google Services and Crashlytics Gradle plugins (see the conditional block at
the top of that file) — no other Gradle change is needed.

### Authentication providers

Chunk 4 implements real sign-in — enable both providers in
**Build → Authentication → Sign-in method**:

- **Email/Password**
- **Google**

See [`AUTH_SETUP.md`](AUTH_SETUP.md) for the full walkthrough (enabling both
providers, registering signing fingerprints, the OAuth consent screen, and
exactly how the Google Sign-In Web client ID reaches the Android app without
ever being pasted into source code).

## 3. Firestore

1. Firebase Console → **Build → Firestore Database**.
2. Click **Create database**.
3. **Start in production mode** (not test mode — this repo's
   `firestore.rules` is deny-by-default already; test mode would just get
   overwritten on first deploy anyway).
4. Select the region you decided on in §1.6.

No collections need to be created manually — `firestore.rules` and
`firestore.indexes.json` in this repo are deployed via
`scripts/deploy-backend.sh`. The full collection-specific data model (every
collection, its security rules, and the composite indexes it needs) is
documented in [`DATA_MODEL.md`](DATA_MODEL.md) and [`SECURITY.md`](SECURITY.md).

**Chunk 5 (Home discovery feed) needs no new Console setup.** It added one
Firestore composite index (`businesses`: `status+geohash`, deployed the same
way as every other index) and no new Firebase product. Home's "current
location" uses the Android runtime location permission (not a Firebase/
Google Cloud Console item), and "Directions" uses a plain `geo:`/browser
map `Intent` rather than an embedded Maps SDK view — no Google Maps API key
is needed for anything built so far.

## 4. Storage

1. Firebase Console → **Build → Storage**.
2. Click **Get started**.
3. Accept the default bucket location (or match your Firestore region).
4. **Deploy this repo's `storage.rules` before storing anything real** —
   `scripts/deploy-backend.sh` does this; the default rules the Console
   shows you are not what this project ships with.

Business-asset paths (logo, cover, event/special images, verification
documents) are currently **admin-only writes** — see `DATA_MODEL.md` §10 for
why (a documented, deliberate interim restriction, not an oversight) and
what replaces it later.

## 5. Cloud Functions — Blaze plan

Cloud Functions, and everything that calls out to another Google API or an
external service (Gemini, Stripe/RevenueCat webhooks, scheduled jobs), require
the **Blaze (pay-as-you-go)** plan. The free **Spark** plan cannot run Cloud
Functions at all.

- This project's `healthCheck` function alone is cheap (near-zero invocations
  during development, emulator use is completely free).
- Do **not** assume the entire production backend stays free — Gemini calls,
  scheduled jobs, and webhook processing are real Blaze-plan usage. Budget
  and monitor accordingly once those chunks land.

You can develop entirely against the Firebase Emulator Suite without ever
touching the Blaze plan — only real deployment requires it.

## 6. Android signing fingerprints

Needed later for Google Sign-In and App Check's Play Integrity provider
(§7), and eventually Play Console setup:

```bash
./gradlew signingReport
```

Copy the **SHA-1** and **SHA-256** for the `debug` variant (and later,
`release`) into:

- Firebase Console → Project settings → your Android app → **Add
  fingerprint**
- (Later) Google Play Console, once you configure Play App Signing.

## 7. App Check setup (staged rollout)

App Check is prepared in code (`core/firebase/FirebaseInitializer.kt`
installs a provider on every configured build; `functions/src/config/environment.ts`
makes enforcement configurable per environment) but **enforcement is off by
default** until you deliberately turn it on. Recommended rollout, in order:

1. **Register the app for App Check** in the Firebase Console
   (**Build → App Check**), attaching the **Play Integrity** provider for
   the real app (uses the SHA-256 from §6) and enabling the **debug**
   provider for local development.
2. Run a debug build once; find the debug token it prints to Logcat
   (`DebugAppCheckProviderFactory` logs it) and register that exact token in
   the Console under your app's App Check debug tokens. **Never commit this
   token to git.**
3. Watch the Console's App Check **metrics** (unenforced) for a while to
   confirm real traffic is passing verification before flipping enforcement
   on for any product (Firestore/Storage/Functions).
4. Only then set `ENFORCE_APP_CHECK=true` for the deployed Functions
   environment (`functions/.env.local` locally is not read in production —
   see `functions/.env.example` and set the real value via
   `firebase functions:secrets:set` or your deployment environment instead).

Release builds never use the debug provider — see `app/src/release/`'s
`AppCheckProviderInstaller.kt`, which doesn't even have the debug provider
class on its compile classpath.

**Remaining task for this project:** actually registering the app in the
App Check console and deciding the enforcement date is a product decision,
not something this chunk does for you — see `PROJECT_STATE.md`'s open items.

## 8. Firebase CLI

```bash
npm install -g firebase-tools   # one-time, or use npx firebase-tools
firebase login                  # or: ./scripts/firebase-login.sh
./scripts/set-firebase-project.sh <your-project-id>
./scripts/firebase-init-project.sh
```

`scripts/firebase-init-project.sh` verifies your toolchain, confirms rules/
config files exist, installs and builds Functions, and prints exactly which
Console steps (if any) are still outstanding — safe to run repeatedly.

## Local development with the emulator suite

No real Firebase project is required for this:

```bash
./scripts/run-emulators.sh
```

This builds Functions and starts the emulators on the ports below (see
`firebase.json`; also recorded in `PROJECT_STATE.md`):

| Emulator | Port |
|---|---|
| Emulator UI | 4000 |
| Authentication | 9099 |
| Firestore | 8080 |
| Functions | 5001 |
| Storage | 9199 |
| Pub/Sub | 8085 |

Data persists across runs in `.firebase-emulator-data/` (gitignored) via
`--import`/`--export-on-exit`.

### Connecting the Android app to the emulators

1. Copy `local.properties.example` to `local.properties` if you haven't.
2. Set `LOCALBUZZ_USE_FIREBASE_EMULATORS=true` in `local.properties`.
3. Run a **debug** build. `core/firebase/FirebaseEnvironment.kt` /
   `FirebaseInitializer.kt` then point every Firebase SDK instance at the
   emulators automatically.

**From the Android Emulator**, the app connects to `10.0.2.2` (the Android
Emulator's alias for your host machine's `localhost`) — **not** `localhost`,
which would resolve to the emulated device itself. This is hard-coded as
`FirebaseEnvironment.ANDROID_EMULATOR_HOST` and is correct for every Android
Emulator instance, so it isn't something you configure per machine.

**From a physical device** on the same network, `10.0.2.2` will not work —
you'll instead need your computer's real LAN IP address (e.g.
`192.168.1.23`) or a secure tunnel (e.g. `adb reverse` port-forwarding, or a
tool like ngrok) pointed at each emulator port. This isn't wired up
automatically since it's specific to your network and device — when you get
to physical-device testing, adjust `FirebaseEnvironment` or add a build-time
override rather than hard-coding a personal IP into the repo.

Release builds can never enable emulator mode, regardless of
`local.properties` — see `IS_EMULATOR_MODE_AVAILABLE` in
`app/build.gradle.kts`, hard-coded `false` for the `release` build type.

### Seeding the emulator

```bash
./scripts/seed-emulator.sh
```

Writes a small, deterministic sample dataset (a couple of users/profiles,
two businesses, three events, two specials, a Buzz channel with one
message, one trip with two itinerary items, entitlement docs, and a public
`appConfig` doc) via the Admin SDK, plus a marker document
(`_emulatorSeed/marker`). Every seeded document uses a fixed ID (safe to
re-run) and every public-facing name/description says "Sample" or "Demo" —
see `functions/scripts/seed-emulator-data.js`. Refuses to run unless
`FIRESTORE_EMULATOR_HOST` is set, so there is no path from this script to a
real project.

## Deploying

```bash
./scripts/deploy-backend.sh          # asks for confirmation first
./scripts/deploy-backend.sh --yes    # non-interactive (CI, scripted use)
```

Runs Functions lint/test/build, runs the security rules test suite against
real emulators, then deploys Firestore rules + indexes, Storage rules, and
Functions — always to whatever project `scripts/set-firebase-project.sh`
last selected, printed before anything happens. Refuses to run if no project
is selected.

---

See [`SECRETS.md`](SECRETS.md) for what does and doesn't count as a secret,
and where real secrets belong (never in this repo).
