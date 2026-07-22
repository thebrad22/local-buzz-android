#!/usr/bin/env bash
# Selects (or switches) the Firebase project this repo's local Firebase CLI
# state points at. Project selection is local (`.firebaserc`, gitignored —
# see FIREBASE_SETUP.md "Firebase project selection"), never committed with
# a real project ID.
#
# Usage:
#   scripts/set-firebase-project.sh <project-id>
#   scripts/set-firebase-project.sh          # prompts interactively
set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$PROJECT_ROOT"

if ! command -v firebase >/dev/null 2>&1; then
  echo "firebase CLI not found on PATH. Install it with: npm install -g firebase-tools" >&2
  exit 1
fi

PROJECT_ID="${1:-}"
if [ -z "$PROJECT_ID" ]; then
  read -r -p "Firebase project ID: " PROJECT_ID
fi

if [ -z "$PROJECT_ID" ]; then
  echo "No project ID entered — aborting." >&2
  exit 1
fi

# Basic Firebase/GCP project-ID format check: lowercase letters, digits,
# hyphens, 6-30 chars, must start with a letter. This is a sanity check, not
# full validation — the Firebase CLI itself is the source of truth.
if ! [[ "$PROJECT_ID" =~ ^[a-z][a-z0-9-]{5,29}$ ]]; then
  echo "'$PROJECT_ID' doesn't look like a valid Firebase project ID" >&2
  echo "(expected: lowercase letters/digits/hyphens, 6-30 chars, starting with a letter)." >&2
  exit 1
fi

if [ -f "$PROJECT_ROOT/.firebaserc" ]; then
  CURRENT="$(node -e "try { console.log(require('$PROJECT_ROOT/.firebaserc').projects.default || '') } catch (e) { console.log('') }" 2>/dev/null || true)"
  if [ -n "$CURRENT" ] && [ "$CURRENT" != "$PROJECT_ID" ]; then
    echo "A different project is already selected locally: '$CURRENT'."
    read -r -p "Replace it with '$PROJECT_ID'? [y/N] " CONFIRM
    case "$CONFIRM" in
      y|Y) ;;
      *) echo "Leaving existing selection ('$CURRENT') unchanged."; exit 0 ;;
    esac
  fi
fi

firebase use "$PROJECT_ID"

echo
echo "Selected Firebase project: $PROJECT_ID"
echo "(recorded in .firebaserc — this file is gitignored; see FIREBASE_SETUP.md)"
