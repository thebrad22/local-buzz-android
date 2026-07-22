#!/usr/bin/env bash
# Builds the LocalBuzz debug APK: optional clean, unit tests, lint, assembleDebug.
#
# Usage: scripts/build-debug.sh [--clean]
set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$PROJECT_ROOT"

GRADLEW="./gradlew"
if [ ! -f "$GRADLEW" ]; then
  echo "gradlew not found at $PROJECT_ROOT — aborting." >&2
  exit 1
fi

if [ "${1:-}" = "--clean" ]; then
  echo "== Cleaning =="
  "$GRADLEW" clean
fi

echo "== Running unit tests =="
"$GRADLEW" test

echo "== Running lint =="
"$GRADLEW" lint

echo "== Assembling debug APK =="
"$GRADLEW" assembleDebug

APK_PATH="$PROJECT_ROOT/app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$APK_PATH" ]; then
  echo
  echo "Debug APK: $APK_PATH"
else
  echo
  echo "Build finished but the expected APK path was not found — check app/build/outputs/apk/debug/." >&2
fi
