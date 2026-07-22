#!/usr/bin/env bash
# LocalBuzz environment doctor.
#
# Checks the local toolchain needed to build the Android app and reports
# what's missing. Missing Firebase/RevenueCat setup is reported as a future
# setup item, not a failure of the native Android foundation — see
# PROJECT_STATE.md for what this chunk does and does not include.
set -uo pipefail

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ok()   { printf '  [OK]   %s\n' "$1"; }
warn() { printf '  [WARN] %s\n' "$1"; }
fail() { printf '  [MISS] %s\n' "$1"; }

echo "LocalBuzz doctor — checking your environment"
echo "=============================================="

echo
echo "-- Java --"
if command -v java >/dev/null 2>&1; then
  JAVA_VER="$(java -version 2>&1 | head -n 1)"
  ok "java found: $JAVA_VER"
  if java -version 2>&1 | grep -qE '"(17|18|19|2[0-9])'; then
    ok "Java version looks >= 17 (required by AGP 8.13 / Kotlin 2.1)"
  else
    warn "Could not confirm Java 17+. AGP 8.13 requires JDK 17. Set JAVA_HOME to a JDK 17+ install."
  fi
else
  fail "java not found on PATH. Install a JDK 17+ (e.g. Eclipse Temurin) and set JAVA_HOME."
fi

echo
echo "-- Android SDK --"
SDK_DIR="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK_DIR" ] && [ -f "$PROJECT_ROOT/local.properties" ]; then
  SDK_DIR="$(grep '^sdk.dir=' "$PROJECT_ROOT/local.properties" 2>/dev/null | cut -d'=' -f2-)"
fi
if [ -n "$SDK_DIR" ] && [ -d "$SDK_DIR" ]; then
  ok "Android SDK found at: $SDK_DIR"
  [ -d "$SDK_DIR/platforms/android-36" ] && ok "platform android-36 installed" || warn "platform android-36 not found — run sdkmanager \"platforms;android-36\""
  [ -d "$SDK_DIR/build-tools/36.0.0" ] && ok "build-tools 36.0.0 installed" || warn "build-tools 36.0.0 not found — run sdkmanager \"build-tools;36.0.0\""
  [ -d "$SDK_DIR/platform-tools" ] && ok "platform-tools installed" || warn "platform-tools not found — run sdkmanager \"platform-tools\""
else
  fail "Android SDK not found. Set ANDROID_HOME/ANDROID_SDK_ROOT, or add sdk.dir to local.properties."
fi

echo
echo "-- Gradle wrapper --"
if [ -f "$PROJECT_ROOT/gradlew" ]; then
  ok "gradlew present"
else
  fail "gradlew missing — this should have been generated with the project."
fi

echo
echo "-- Firebase configuration (future setup item, not required for this chunk) --"
if [ -f "$PROJECT_ROOT/app/google-services.json" ]; then
  ok "app/google-services.json present — Firebase plugins will be applied automatically."
else
  warn "app/google-services.json not present. The app still compiles and runs; Firebase"
  warn "features stay inert until a real Firebase project is connected in a later chunk."
fi

echo
echo "-- Local uncommitted configuration --"
if [ -f "$PROJECT_ROOT/local.properties" ]; then
  ok "local.properties present"
else
  warn "local.properties not present yet — copy local.properties.example and fill in sdk.dir."
fi

echo
echo "-- Firebase CLI (future setup item) --"
if command -v firebase >/dev/null 2>&1; then
  ok "firebase CLI found: $(firebase --version 2>/dev/null || echo unknown)"
else
  warn "firebase CLI not installed. Needed starting with the Firebase project setup chunk, not this one."
fi

echo
echo "-- Node.js (future setup item, for Cloud Functions) --"
if command -v node >/dev/null 2>&1; then
  ok "node found: $(node --version)"
else
  warn "node not installed. Needed starting with the Cloud Functions chunk, not this one."
fi

echo
echo "Doctor check complete."
