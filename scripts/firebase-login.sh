#!/usr/bin/env bash
# Authenticates the Firebase CLI with your Google account.
#
# Does not handle or store any password/credential directly — `firebase
# login` opens a browser-based Google OAuth flow and the CLI manages its own
# token storage. This script only verifies the CLI is installed, runs the
# login, and reports which account ended up active.
#
# Usage: scripts/firebase-login.sh
set -euo pipefail

if ! command -v firebase >/dev/null 2>&1; then
  echo "firebase CLI not found on PATH." >&2
  echo "Install it with: npm install -g firebase-tools" >&2
  echo "(see FIREBASE_SETUP.md 'Firebase CLI')" >&2
  exit 1
fi

echo "== Firebase CLI =="
firebase --version

echo
echo "== Logging in =="
firebase login

echo
echo "== Active Firebase CLI account =="
firebase login:list
