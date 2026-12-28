# Status

Where we are, so a new session can pick up straight away. Updated with `/status` and
`/slice-end`. Keep it short; replace, don't append.

- **Current slice:** marker stand-in and MVP release: code done, not released yet.
- **Done:** design and prototype; docs and working agreement. Slice 0: Android project,
  tooling, CI, emulator bridge. Slice 1: Media3 player in a `MediaSessionService`, a
  controller in the app, ±30 s on previous/next and in the notification. Slice 2: the Go
  server serves the catalog from both feeds and runs on the homelab; the app stores it in
  Room, refreshes through Retrofit. Slice 3: saved positions with expiry and rewind, listen
  events, listening sessions, a history line, and resumption from a media button. Slice 4:
  the three lanes and their control; the player holds the current and next episode. Slice 5:
  the sleep timer, running on into the next episode while it lasts. Marker stand-in: a dialog
  behind a long-press on Kronologisk sets the marker and seeds undated listens. Debug-only
  buttons seek near the end and set a 1-minute timer.
- **Next:** release, as in `plan.md`: redeploy the server (the catalog route is now
  `/api/catalog`), `scripts/release.sh minor`, then check on the phone. Use it for a while, then
  `/slice-start` for downloads or the episode list.
- **Not yet seen on a device:** position expiry; the sound of the fade and stop (the emulator
  bridge can't record); flicking the custom timer wheel; seeding again, and a detour from a
  seeded episode (both unit tested).
- **Loose ends:** instrumented-test skeleton; the media session accepts any controller (the
  `ExportedService` lint warning; `ControllerInfo.isTrusted()` would restrict it); rotation and
  lock screen checked by hand only; CI caching speed not measured; no JDK download resolver
  (add `foojay-resolver-convention` if a machine can't find JDK 25); the Papaya feed's secret
  token has been seen in a Claude session transcript, rotate it if that matters; the address
  field on the failed-to-load screen is a temporary stand-in for the first-launch flow
  (slice 10); a failed catalog refresh logs nothing; the emulator once timed out on
  `10.0.2.2` (cause unknown, `adb reverse` worked); the catalog endpoint is open until
  slice 7 (keep it LAN-only); playback errors are not shown (a broken episode just sits at
  0:00), which matters more now that episodes run on unattended.
