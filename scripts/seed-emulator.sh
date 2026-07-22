#!/usr/bin/env bash
# Seeds a minimal, clearly-labeled marker document into the *running*
# Firestore emulator via the Admin SDK (which always bypasses security
# rules — emulated or not). Does not fabricate realistic-looking public
# events or businesses: no Firestore data model exists yet (see
# PROJECT_STATE.md), and this script's only job is to prove the seed
# pipeline works, not to model production data ahead of schedule.
#
# Requires scripts/run-emulators.sh to already be running in another
# terminal.
#
# Usage: scripts/seed-emulator.sh
set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

if ! command -v node >/dev/null 2>&1; then
  echo "node not found on PATH." >&2
  exit 1
fi

FIRESTORE_HOST="localhost:8080"
if ! (exec 3<>"/dev/tcp/localhost/8080") 2>/dev/null; then
  echo "Firestore emulator does not appear to be running on $FIRESTORE_HOST." >&2
  echo "Start it first with: scripts/run-emulators.sh" >&2
  exit 1
fi
exec 3<&- 3>&- 2>/dev/null || true

export FIRESTORE_EMULATOR_HOST="$FIRESTORE_HOST"
export FIREBASE_AUTH_EMULATOR_HOST="localhost:9099"
export FIREBASE_STORAGE_EMULATOR_HOST="localhost:9199"
export GCLOUD_PROJECT="${GCLOUD_PROJECT:-demo-localbuzz}"

node "$PROJECT_ROOT/functions/scripts/seed-emulator-data.js"
