#!/usr/bin/env bash
# Runs on the developer's computer: starts an emulator unless one is running, and waits until it
# has booted. Picks the first AVD; set EKKO_AVD to choose another.
set -euo pipefail

root="$(cd "$(dirname "$0")/../.." && pwd)"

running_emulator() { adb devices | awk '/^emulator-/ { print $1; exit }'; }

find_emulator_binary() {
  command -v emulator && return
  local sdk="${ANDROID_HOME:-}"
  [ -n "$sdk" ] || sdk="$(sed -n 's/^sdk\.dir=//p' "$root/android/local.properties")"
  [ -x "$sdk/emulator/emulator" ] && echo "$sdk/emulator/emulator"
}

serial="$(running_emulator)"
if [ -z "$serial" ]; then
  emulator="$(find_emulator_binary)" || { echo "emulator not found; set ANDROID_HOME" >&2; exit 1; }
  avd="${EKKO_AVD:-$("$emulator" -list-avds | grep -v '^INFO' | head -n 1)}"
  [ -n "$avd" ] || { echo "no AVD; create one in Android Studio's Device Manager" >&2; exit 1; }
  log="${TMPDIR:-/tmp}/ekko-emulator.log"
  echo "starting $avd (log: $log)"
  set -m # its own process group, so a later Ctrl-C leaves the emulator running
  nohup "$emulator" -avd "$avd" >"$log" 2>&1 &
  pid=$!
  set +m
  while [ -z "$serial" ]; do
    kill -0 "$pid" 2>/dev/null || { echo "the emulator exited; see $log" >&2; exit 1; }
    sleep 1
    serial="$(running_emulator)"
  done
fi

until [ "$(adb -s "$serial" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; do
  sleep 1
done
echo "$serial is ready"
