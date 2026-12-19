#!/usr/bin/env bash
set -euo pipefail

echo "=================================================="
echo " DTRA Quantum - Android Build Script"
echo "=================================================="

if [ ! -f debug.keystore ] && [ -f debug.keystore.base64 ]; then
  base64 -d debug.keystore.base64 > debug.keystore
fi

if [ ! -f .env ] && [ -f .env.example ]; then
  cp .env.example .env
fi

chmod +x gradlew
./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon

mkdir -p .build-outputs
if [ -f app/build/outputs/apk/debug/app-debug.apk ]; then
  cp app/build/outputs/apk/debug/app-debug.apk .build-outputs/app-debug.apk
  echo "BUILD SUCCEEDED: .build-outputs/app-debug.apk"
fi
