#!/usr/bin/env bash
set -euo pipefail

MODE="${1:-debug}"

echo "=================================================="
echo " DTRA Quantum - Android Build Script (${MODE})"
echo "=================================================="

if [ ! -f .env ] && [ -f .env.example ]; then
  cp .env.example .env
fi

chmod +x gradlew
mkdir -p .build-outputs

if [ "$MODE" = "release" ]; then
  KEYSTORE_PATH="${KEYSTORE_PATH:-$PWD/my-upload-key.jks}"
  if [ ! -f "$KEYSTORE_PATH" ] || [ -z "${STORE_PASSWORD:-}" ] || [ -z "${KEY_PASSWORD:-}" ]; then
    echo "ERROR: Set KEYSTORE_PATH (default ./my-upload-key.jks, alias 'upload'), STORE_PASSWORD, and KEY_PASSWORD."
    exit 1
  fi
  export KEYSTORE_PATH
  VERSION_NAME=$(grep -oE 'versionName\s*=\s*"[^"]+"' app/build.gradle.kts | head -n1 | sed -E 's/.*"([^"]+)".*/\1/')
  ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease :app:bundleRelease --no-daemon
  cp app/build/outputs/apk/release/app-release.apk ".build-outputs/DTRA-Quantum-v${VERSION_NAME}-release.apk"
  cp app/build/outputs/bundle/release/app-release.aab ".build-outputs/DTRA-Quantum-v${VERSION_NAME}-release.aab"
  (cd .build-outputs && sha256sum "DTRA-Quantum-v${VERSION_NAME}-release.apk" "DTRA-Quantum-v${VERSION_NAME}-release.aab" > SHA256SUMS.txt)
  echo "RELEASE BUILD SUCCEEDED:"
  cat .build-outputs/SHA256SUMS.txt
else
  if [ ! -f debug.keystore ] && [ -f debug.keystore.base64 ]; then
    base64 -d debug.keystore.base64 > debug.keystore
  fi
  ./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon
  if [ -f app/build/outputs/apk/debug/app-debug.apk ]; then
    cp app/build/outputs/apk/debug/app-debug.apk .build-outputs/app-debug.apk
    echo "BUILD SUCCEEDED: .build-outputs/app-debug.apk"
  fi
fi
