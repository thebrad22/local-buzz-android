#!/usr/bin/env bash
# Deploys Firestore rules, Firestore indexes, Storage rules, and Functions
# to the currently-selected Firebase project.
#
# Requires explicit confirmation before touching a real project — pass
# --yes (or -y) to skip the interactive prompt for non-interactive/CI use.
# Never deploys silently: the target project ID is always printed first,
# and the script fails clearly if no project is selected.
#
# Usage: scripts/deploy-backend.sh [--yes]
set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$PROJECT_ROOT"

NON_INTERACTIVE=0
for arg in "$@"; do
  case "$arg" in
    --yes|-y) NON_INTERACTIVE=1 ;;
  esac
done

if ! command -v firebase >/dev/null 2>&1; then
  echo "firebase CLI not found. Install with: npm install -g firebase-tools" >&2
  exit 1
fi

PROJECT_ID="$(firebase use 2>/dev/null | grep -oE '\(([a-z0-9-]+)\)' | tr -d '()' || true)"
if [ -z "$PROJECT_ID" ] && [ -f "$PROJECT_ROOT/.firebaserc" ]; then
  PROJECT_ID="$(node -e "try { console.log(require('$PROJECT_ROOT/.firebaserc').projects.default || '') } catch (e) { console.log('') }" 2>/dev/null || true)"
fi

if [ -z "$PROJECT_ID" ]; then
  echo "No Firebase project selected — refusing to deploy." >&2
  echo "Run scripts/set-firebase-project.sh <project-id> first." >&2
  exit 1
fi

echo "=============================================="
echo "Target Firebase project: $PROJECT_ID"
echo "=============================================="

if [ "$NON_INTERACTIVE" -ne 1 ]; then
  read -r -p "Deploy Firestore rules/indexes, Storage rules, and Functions to '$PROJECT_ID'? [y/N] " CONFIRM
  case "$CONFIRM" in
    y|Y) ;;
    *) echo "Aborted — no changes deployed."; exit 1 ;;
  esac
fi

echo
echo "== Functions: lint =="
(cd "$PROJECT_ROOT/functions" && npm run lint)

echo
echo "== Functions: unit tests =="
(cd "$PROJECT_ROOT/functions" && npm test)

echo
echo "== Functions: build =="
(cd "$PROJECT_ROOT/functions" && npm run build)

if [ -f "$PROJECT_ROOT/functions/package.json" ] && grep -q '"test:rules"' "$PROJECT_ROOT/functions/package.json"; then
  echo
  echo "== Security rules tests (Firestore + Storage emulators) =="
  (cd "$PROJECT_ROOT/functions" && npm run test:rules)
fi

echo
echo "== Deploying: Firestore rules, Firestore indexes, Storage rules, Functions =="
firebase deploy \
  --project "$PROJECT_ID" \
  --only firestore:rules,firestore:indexes,storage,functions

echo
echo "Deploy complete for project: $PROJECT_ID"
