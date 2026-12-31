#!/usr/bin/env bash
# Builds the debug APK and installs it on the emulator: with adb on the developer's computer,
# through the emulator bridge in the box. If the installed app was signed by the other side's
# debug key, uninstall it first.
set -euo pipefail

cd "$(dirname "$0")/../.."

if [ "${IS_SANDBOX:-}" = 1 ]; then
  (cd android && ./gradlew assembleDebug)
  scripts/devbridge/ask.sh install android/.sandbox/build/app/outputs/apk/debug/app-debug.apk
else
  ANDROID_SERIAL="$(adb devices | awk '/^emulator-/ { print $1; exit }')"
  [ -n "$ANDROID_SERIAL" ] || { echo "No emulator running; try: just emulator" >&2; exit 1; }
  export ANDROID_SERIAL
  cd android && ./gradlew installDebug
fi
