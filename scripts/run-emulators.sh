#!/usr/bin/env bash
# Builds Functions and starts the Firebase Emulator Suite for local
# development. Imports previously exported emulator data if present, and
# exports it again on exit so Firestore/Auth/Storage state survives between
# runs (see .firebase-emulator-data/, gitignored).
#
# Usage: scripts/run-emulators.sh
set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$PROJECT_ROOT"

if ! command -v firebase >/dev/null 2>&1; then
  echo "firebase CLI not found. Install with: npm install -g firebase-tools" >&2
  exit 1
fi

if [ ! -d "$PROJECT_ROOT/functions/node_modules" ]; then
  if ! command -v npm >/dev/null 2>&1; then
    echo "npm not found — cannot install Functions dependencies." >&2
    exit 1
  fi
  echo "== Installing Functions dependencies =="
  (cd "$PROJECT_ROOT/functions" && npm install)
fi

echo "== Building Functions =="
(cd "$PROJECT_ROOT/functions" && npm run build)

DATA_DIR="$PROJECT_ROOT/.firebase-emulator-data"
IMPORT_FLAG=()
if [ -d "$DATA_DIR" ]; then
  echo "== Importing previous emulator data from $DATA_DIR =="
  IMPORT_FLAG=(--import="$DATA_DIR")
else
  echo "== No previous emulator data found — starting empty (first run is normal) =="
fi

echo
echo "=============================================="
echo "Emulator UI:            http://localhost:4000"
echo "Authentication emulator: localhost:9099"
echo "Firestore emulator:      localhost:8080"
echo "Functions emulator:      localhost:5001"
echo "Storage emulator:        localhost:9199"
echo "Pub/Sub emulator:        localhost:8085"
echo
echo "From the Android Emulator, reach these on host 10.0.2.2 (NOT localhost):"
echo "  10.0.2.2:9099  10.0.2.2:8080  10.0.2.2:5001  10.0.2.2:9199"
echo "For a physical device, use your computer's LAN IP or a secure tunnel"
echo "instead (see FIREBASE_SETUP.md) — never hard-code a personal LAN IP here."
echo "=============================================="
echo

firebase emulators:start "${IMPORT_FLAG[@]}" --export-on-exit="$DATA_DIR"
