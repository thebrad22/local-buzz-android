#!/usr/bin/env bash
# Verifies the Firebase backend is ready to run/deploy: CLI + Node present,
# a project is selected, firebase.json and the rules/indexes files exist,
# Functions dependencies install, and Functions actually build.
#
# This intentionally does NOT run interactive `firebase init` — this repo's
# firebase.json, firestore.rules, firestore.indexes.json, storage.rules, and
# functions/ project already exist and `firebase init` would prompt to
# overwrite them. Safe to run repeatedly (every check is read-only or
# idempotent).
#
# Usage: scripts/firebase-init-project.sh
set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$PROJECT_ROOT"

ok()   { printf '  [OK]   %s\n' "$1"; }
warn() { printf '  [WARN] %s\n' "$1"; }
fail() { printf '  [FAIL] %s\n' "$1"; }

FAILED=0

echo "== Firebase CLI =="
if command -v firebase >/dev/null 2>&1; then
  ok "firebase CLI found: $(firebase --version)"
else
  fail "firebase CLI not found. Install with: npm install -g firebase-tools"
  FAILED=1
fi

echo
echo "== Node.js =="
if command -v node >/dev/null 2>&1; then
  ok "node found: $(node --version)"
else
  fail "node not found. Install Node.js 22 (see PROJECT_STATE.md for the pinned runtime)."
  FAILED=1
fi

echo
echo "== Firebase project selection =="
if [ -f "$PROJECT_ROOT/.firebaserc" ]; then
  PROJECT_ID="$(node -e "try { console.log(require('$PROJECT_ROOT/.firebaserc').projects.default || '') } catch (e) { console.log('') }" 2>/dev/null || true)"
  if [ -n "$PROJECT_ID" ]; then
    ok "project selected: $PROJECT_ID"
  else
    warn "no default project recorded in .firebaserc — run scripts/set-firebase-project.sh"
  fi
else
  warn "no .firebaserc yet — run scripts/set-firebase-project.sh <project-id>"
fi

echo
echo "== Required backend files =="
for f in firebase.json firestore.rules firestore.indexes.json storage.rules; do
  if [ -f "$PROJECT_ROOT/$f" ]; then
    ok "$f present"
  else
    fail "$f missing"
    FAILED=1
  fi
done

echo
echo "== Functions dependencies =="
if [ -f "$PROJECT_ROOT/functions/package.json" ]; then
  if command -v npm >/dev/null 2>&1; then
    (cd "$PROJECT_ROOT/functions" && npm install)
    ok "functions/node_modules installed"
  else
    fail "npm not found — cannot install Functions dependencies"
    FAILED=1
  fi
else
  fail "functions/package.json missing"
  FAILED=1
fi

echo
echo "== Functions build =="
if [ -f "$PROJECT_ROOT/functions/package.json" ] && command -v npm >/dev/null 2>&1; then
  (cd "$PROJECT_ROOT/functions" && npm run build)
  ok "functions build succeeded (functions/lib/)"
fi

echo
echo "=============================================="
if [ "$FAILED" -ne 0 ]; then
  echo "One or more checks failed — see [FAIL] lines above."
  exit 1
fi

echo "All automated checks passed. Remaining Firebase Console steps (manual,"
echo "cannot be scripted — see FIREBASE_SETUP.md for exact steps):"
echo "  1. Create/confirm the Firebase project in the console."
echo "  2. Register the Android app (package: com.localbuzz.app) and download"
echo "     google-services.json to app/google-services.json."
echo "  3. Create the Firestore database (production mode, chosen region)."
echo "  4. Enable Cloud Storage (Get Started)."
echo "  5. Enable the Authentication providers you plan to use (Email/Password, Google)."
echo "  6. Confirm/upgrade to the Blaze plan if you intend to deploy Functions."
echo
echo "Then run: scripts/run-emulators.sh (local dev) or scripts/deploy-backend.sh (deploy)."
