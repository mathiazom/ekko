#!/usr/bin/env bash
# Runs on the developer's computer: boots the emulator, then runs the server and the bridge in
# this terminal until Ctrl-C or until one of them exits.
set -euo pipefail

scripts="$(cd "$(dirname "$0")/.." && pwd)"

"$scripts/dev/emulator.sh"
# Keeps the bridge on the emulator when a phone is connected too.
ANDROID_SERIAL="$(adb devices | awk '/^emulator-/ { print $1; exit }')"
export ANDROID_SERIAL

prefix() {
  trap '' INT # keeps printing while the others shut down
  while IFS= read -r line; do printf '%-6s | %s\n' "$1" "$line"; done
}

pids=()
stop() { kill "${pids[@]}" 2>/dev/null || true; }
trap stop EXIT
trap 'exit 130' INT TERM

"$scripts/dev/server.sh" > >(prefix server) 2>&1 &
pids+=($!)
"$scripts/devbridge/host-bridge.sh" > >(prefix bridge) 2>&1 &
pids+=($!)

# macOS ships bash 3.2, which has no `wait -n`.
while kill -0 "${pids[0]}" 2>/dev/null && kill -0 "${pids[1]}" 2>/dev/null; do
  sleep 1
done
