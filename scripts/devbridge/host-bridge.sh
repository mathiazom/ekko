#!/usr/bin/env bash
# Runs on the developer's computer (not in the Foldyard box). Watches .devbridge/requests/
# and runs a fixed set of adb actions for the sandbox. Also keeps the server port
# forwarded. See
# docs/architecture.md#the-emulator-bridge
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
server_port=8090
mkdir -p "$bridge/requests" "$bridge/results"

command -v adb >/dev/null || { echo "adb not found on PATH" >&2; exit 1; }

# Input commands (taps, keys) must never reach a real phone: only an emulator is a valid target.
serial="$(adb get-serialno 2>&1)"
[[ "$serial" == emulator-* ]] || {
  echo "adb target is '$serial', not an emulator. Start one, or set ANDROID_SERIAL to it." >&2
  exit 1
}

# The forward is lost when the emulator restarts, so it is checked on every round. The serial is
# checked again too, so that it is never set up on a real phone.
forward_server_port() {
  [[ "$(adb get-serialno 2>/dev/null)" == emulator-* ]] || return 0
  adb reverse --list 2>/dev/null | grep -q "tcp:$server_port " && return 0
  adb reverse "tcp:$server_port" "tcp:$server_port" >/dev/null 2>&1 &&
    echo "devbridge: forwarded port $server_port to this computer"
}

run_request() {
  local verb="$1" arg="$2" out="$3" code rotation sub re x y size w h limit from to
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
    key)
      # The name picks a fixed key code; the argument itself is never passed on.
      case "$arg" in
        media-play-pause) code=KEYCODE_MEDIA_PLAY_PAUSE ;;
        media-next) code=KEYCODE_MEDIA_NEXT ;;
        media-previous) code=KEYCODE_MEDIA_PREVIOUS ;;
        home) code=KEYCODE_HOME ;;
        back) code=KEYCODE_BACK ;;
        wake) code=KEYCODE_WAKEUP ;;
        sleep) code=KEYCODE_SLEEP ;;
        *) echo "unknown key: $arg" >"$out/out.txt"; return 2 ;;
      esac
      adb shell input keyevent "$code" >"$out/out.txt" 2>&1
      ;;
    rotate)
      # Turns auto-rotate off and pins the orientation, so the result is repeatable.
      case "$arg" in
        portrait) rotation=0 ;;
        landscape) rotation=1 ;;
        *) echo "unknown orientation: $arg" >"$out/out.txt"; return 2 ;;
      esac
      adb shell settings put system accelerometer_rotation 0 >"$out/out.txt" 2>&1 \
        && adb shell settings put system user_rotation "$rotation" >>"$out/out.txt" 2>&1
      ;;
    shade)
      case "$arg" in
        open) sub=expand-notifications ;;
        close) sub=collapse ;;
        *) echo "unknown shade action: $arg" >"$out/out.txt"; return 2 ;;
      esac
      adb shell cmd statusbar "$sub" >"$out/out.txt" 2>&1
      ;;
    tap)
      # "<x> <y>" in pixels, digits only and inside the screen (either orientation).
      re='^([0-9]{1,4}) ([0-9]{1,4})$'
      [[ "$arg" =~ $re ]] || { echo "bad coordinates, want: <x> <y>" >"$out/out.txt"; return 2; }
      x=$((10#${BASH_REMATCH[1]}))
      y=$((10#${BASH_REMATCH[2]}))
      size="$(adb shell wm size 2>/dev/null | tr -d '\r' | grep -o '[0-9]*x[0-9]*' | tail -1)"
      [ -n "$size" ] || { echo "could not read the screen size" >"$out/out.txt"; return 2; }
      w="${size%x*}"
      h="${size#*x}"
      limit=$((w > h ? w : h))
      if [ "$x" -ge "$limit" ] || [ "$y" -ge "$limit" ]; then
        echo "outside the screen ($size)" >"$out/out.txt"
        return 2
      fi
      adb shell input tap "$x" "$y" >"$out/out.txt" 2>&1
      ;;
    scroll)
      # A slow swipe over a fixed part of the screen, so that it scrolls without flinging far.
      # Right of the middle, where the list is when there are two panes.
      case "$arg" in
        up | down) ;;
        *) echo "unknown direction: $arg" >"$out/out.txt"; return 2 ;;
      esac
      # The size as the screen is turned now; `wm size` does not follow rotation.
      size="$(adb shell dumpsys window displays 2>/dev/null | grep -o 'cur=[0-9]*x[0-9]*' | head -1)"
      size="${size#cur=}"
      [ -n "$size" ] || { echo "could not read the screen size" >"$out/out.txt"; return 2; }
      w="${size%x*}"
      h="${size#*x}"
      x=$((w * 3 / 4))
      from=$((h * 7 / 10))
      to=$((h * 3 / 10))
      # Moving down the page is dragging the finger up.
      [ "$arg" = up ] && { y=$from; from=$to; to=$y; }
      adb shell input swipe "$x" "$from" "$x" "$to" 500 >"$out/out.txt" 2>&1
      ;;
    text)
      # Types into the focused field. `adb shell` runs its arguments through a shell on the
      # device, so only characters that mean nothing to a shell are let through. Spaces are
      # sent as %s, which is how `input text` spells them. The bridge prints every request,
      # so this is for test values only.
      re='^[A-Za-z0-9._:/@ -]{1,100}$'
      [[ "$arg" =~ $re && "$arg" != -* ]] || { echo "bad text" >"$out/out.txt"; return 2; }
      adb shell input text "${arg// /%s}" >"$out/out.txt" 2>&1
      ;;
    media-state)
      # Read-only: the platform's view of every media session (state, position, actions).
      adb shell dumpsys media_session >"$out/out.txt" 2>&1
      ;;
    *)
      echo "unknown verb: $verb" >"$out/out.txt"
      return 2
      ;;
  esac
}

echo "devbridge: watching $bridge/requests (ctrl-c to stop)"
while true; do
  forward_server_port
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
