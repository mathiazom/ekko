#!/usr/bin/env bash
# Runs in the Foldyard box. Asks the host bridge to do something with the emulator and
# waits for the answer.
#
#   scripts/devbridge/ask.sh install android/.sandbox/build/app/outputs/apk/debug/app-debug.apk
#   scripts/devbridge/ask.sh uninstall       # when the signing key differs from the installed build
#   scripts/devbridge/ask.sh launch
#   scripts/devbridge/ask.sh screenshot      # prints the PNG path
#   scripts/devbridge/ask.sh logcat [lines]
#   scripts/devbridge/ask.sh ui-tree
#   scripts/devbridge/ask.sh key <media-play-pause|media-next|media-previous|home|back|wake|sleep>
#   scripts/devbridge/ask.sh rotate <portrait|landscape>
#   scripts/devbridge/ask.sh shade <open|close>
#   scripts/devbridge/ask.sh tap <x> <y>     # pixels; find them in the ui-tree bounds
#   scripts/devbridge/ask.sh scroll <up|down>   # part of a screen; down shows what is further down
#   scripts/devbridge/ask.sh text <string>     # into the focused field; letters, digits, ._:/@- and space
#   scripts/devbridge/ask.sh media-state     # the platform's view of media sessions
set -eu

verb="${1:?usage: ask.sh <verb> [argument]; see the header for the verbs}"
arg="${*:2}"
bridge="$(cd "$(dirname "$0")/../.." && pwd)/.devbridge"
id="$(date +%s)-$$"
timeout="${DEVBRIDGE_TIMEOUT:-90}"

mkdir -p "$bridge/requests" "$bridge/results"
printf '%s\n%s\n' "$verb" "$arg" >"$bridge/requests/$id.tmp"
mv "$bridge/requests/$id.tmp" "$bridge/requests/$id.req" # appears complete, or not at all

for _ in $(seq "$timeout"); do
  if [ -f "$bridge/results/$id/status" ]; then
    status="$(cat "$bridge/results/$id/status")"
    if [ -f "$bridge/results/$id/screen.png" ]; then
      echo "$bridge/results/$id/screen.png"
    else
      cat "$bridge/results/$id/out.txt"
    fi
    exit "$status"
  fi
  sleep 1
done
rm -f "$bridge/requests/$id.req"
echo "no answer from the host bridge in ${timeout}s - is scripts/devbridge/host-bridge.sh running?" >&2
exit 3
