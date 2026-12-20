#!/usr/bin/env bash
# Runs on the developer's computer (not in the Foldyard box). Watches .devbridge/requests/
# and runs a fixed set of adb actions for the sandbox. See
# docs/architecture.md#the-emulator-bridge-experiment
#
#   scripts/devbridge/host-bridge.sh        # leave running in a terminal
#
# Request file .devbridge/requests/<id>.req: line 1 is the verb, line 2 an optional argument.
# Result directory .devbridge/results/<id>/: `out.txt` (or `screen.png`), then `status`
# holding the exit code. `status` is written last, so its existence means "finished".
#
# The sandbox is the untrusted side: only the verbs below exist, arguments are validated,
# and nothing from a request is ever passed to a shell.
set -u

root="$(cd "$(dirname "$0")/../.." && pwd)"
bridge="$root/.devbridge"
package=no.oterbust.ekko
mkdir -p "$bridge/requests" "$bridge/results"

command -v adb >/dev/null || { echo "adb not found on PATH" >&2; exit 1; }

run_request() {
  local verb="$1" arg="$2" out="$3"
  case "$verb" in
    install)
      # Only an APK inside this repo, by a plain relative path.
      case "$arg" in
        *..* | /* | "") echo "bad path" >"$out/out.txt"; return 2 ;;
      esac
      [[ "$arg" =~ ^[A-Za-z0-9_./-]+\.apk$ ]] || { echo "bad path" >"$out/out.txt"; return 2; }
      [ -f "$root/$arg" ] || { echo "no such file: $arg" >"$out/out.txt"; return 2; }
      adb install -r "$root/$arg" >"$out/out.txt" 2>&1
      ;;
    launch)
      adb shell monkey -p "$package" -c android.intent.category.LAUNCHER 1 >"$out/out.txt" 2>&1
      ;;
    uninstall)
      # Needed when the installed build was signed by another debug key (Android Studio's
      # vs the sandbox's). Removes the app and its data from the device.
      adb uninstall "$package" >"$out/out.txt" 2>&1
      ;;
    screenshot)
      adb exec-out screencap -p >"$out/screen.png" 2>"$out/out.txt"
      ;;
    logcat)
      # Last N lines of the app's own log (N defaults to 200, capped at 2000).
      local lines="${arg:-200}"
      [[ "$lines" =~ ^[0-9]+$ ]] || { echo "bad line count" >"$out/out.txt"; return 2; }
      [ "$lines" -gt 2000 ] && lines=2000
      local pid
      pid="$(adb shell pidof "$package" 2>/dev/null | tr -d '\r')"
      if [ -n "$pid" ]; then
        adb logcat -d -t "$lines" --pid="$pid" >"$out/out.txt" 2>&1
      else
        {
          echo "(app not running; showing warnings and errors from the whole device)"
          adb logcat -d -t "$lines" '*:W'
        } >"$out/out.txt" 2>&1
      fi
      ;;
    ui-tree)
      adb shell uiautomator dump /sdcard/ekko-ui.xml >/dev/null 2>"$out/out.txt" \
        && adb exec-out cat /sdcard/ekko-ui.xml >"$out/out.txt" 2>&1
      ;;
    *)
      echo "unknown verb: $verb" >"$out/out.txt"
      return 2
      ;;
  esac
}

echo "devbridge: watching $bridge/requests (ctrl-c to stop)"
while true; do
  for req in "$bridge"/requests/*.req; do
    [ -e "$req" ] || continue
    id="$(basename "$req" .req)"
    if ! [[ "$id" =~ ^[A-Za-z0-9_-]+$ ]]; then
      rm -f "$req"
      continue
    fi
    verb="$(sed -n 1p "$req" | tr -d '\r')"
    arg="$(sed -n 2p "$req" | tr -d '\r')"
    rm -f "$req"
    out="$bridge/results/$id"
    mkdir -p "$out"
    echo "devbridge: $id $verb $arg"
    run_request "$verb" "$arg" "$out"
    echo $? >"$out/status"
  done
  sleep 1
done
