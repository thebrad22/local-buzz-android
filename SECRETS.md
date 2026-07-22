# LocalBuzz — Secret Management

## `google-services.json` is not a secret credential

`app/google-services.json` contains **Android app configuration** (project
ID, API key scoped to client-side use, app ID) — it's meant to identify your
app to Firebase, not to authenticate a privileged backend caller. It's still
kept out of git in this repo (`.gitignore`) because it's project-specific
and shouldn't be copy-pasted between environments by accident, but its
sensitivity is nowhere near a service-account key or a backend secret.

## What actually is a secret, and where it lives

| Secret | Where it belongs | Where it must never appear |
|---|---|---|
| Firebase service-account key (JSON) | **Nowhere** — not needed. Deployed Cloud Functions use Application Default Credentials automatically; the emulator uses its own local auth. See `functions/src/config/firebaseAdmin.ts`. | Never committed, never required for a deploy. |
| Gemini API key (future) | Firebase Secret Manager / `firebase functions:secrets:set` | Android app, `functions/.env*`, git, analytics logs, debug screens |
| Stripe secret key (future) | Firebase Secret Manager | Same as above |
| RevenueCat secret / webhook signing secret (future) | Firebase Secret Manager | Same as above |
| RevenueCat **public** Android SDK key | `local.properties` (`REVENUECAT_PUBLIC_SDK_KEY`, gitignored) — this key is meant to ship inside the compiled app, so "secret" doesn't really apply, but it still isn't hard-coded into tracked source | N/A — it's expected to be embedded client-side |

No deployed LocalBuzz Cloud Function requires a committed service-account
JSON file — if you ever find yourself about to add one, stop and re-read
`functions/src/config/firebaseAdmin.ts`'s doc comment first.

## Placeholder future secure commands

Not implemented yet — listed here so the shape is clear when the relevant
chunk lands. None of these should be run with a real secret value today:

```bash
# Gemini chunk:
firebase functions:secrets:set GEMINI_API_KEY

# Stripe chunk:
firebase functions:secrets:set STRIPE_SECRET_KEY
firebase functions:secrets:set STRIPE_WEBHOOK_SECRET

# RevenueCat webhook chunk:
firebase functions:secrets:set REVENUECAT_WEBHOOK_SECRET
```

## Never put a secret in

- Android string resources or any other tracked resource file
- `BuildConfig` fields (these end up embedded in the compiled APK, readable
  by anyone who decompiles it)
- Gradle source files (`build.gradle.kts`, `gradle.properties`)
- git, in any commit, on any branch
- `.env.example` or any other committed example file (placeholders only)
- Analytics events or Crashlytics logs (`core/firebase/AnalyticsLogger.kt` /
  `CrashReporter.kt` — callers are responsible for not passing sensitive
  values in; the wrappers themselves don't inspect content)
- The debug info screen (`feature/debug/DebugInfoScreen.kt`) — it shows
  configured/not-configured booleans and safe summaries only, never a raw
  key, token, or stack trace

## Local, non-secret dev files

These are gitignored but are **not** where real secrets go either — they're
just local developer convenience:

- `local.properties` — SDK path, `LOCALBUZZ_USE_FIREBASE_EMULATORS`,
  `DEBUG_START_DESTINATION`, `REVENUECAT_PUBLIC_SDK_KEY` (public key, see
  table above)
- `functions/.env.local` — local overrides of `functions/.env.example`'s
  non-secret values (environment name, log level, App Check enforcement
  flag for local runs)
- `functions/.secret.local` — reserved for a future local-only secret
  override during Functions development; nothing currently reads it, and it
  should never hold a production secret even then (use the emulator's own
  fake values for local testing instead)

## Before committing

```bash
git status        # nothing named google-services.json, *.jks, *.keystore,
                   # *serviceAccountKey*.json, .firebaserc
git diff --cached  # no API keys, no service-account JSON, no tokens
```
