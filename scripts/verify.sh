#!/usr/bin/env bash
# Build, test, lint, install and launch the debug app.
# Any failing command aborts the script with a non-zero exit status.
set -euo pipefail

cd "$(dirname "$0")/.."

./gradlew --no-daemon :app:testDebugUnitTest :app:lintDebug :app:assembleDebug

adb wait-for-device
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -W -n app.mutadio/.MainActivity
