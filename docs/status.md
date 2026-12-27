# Status

Where we are, so a new session can pick up straight away. Updated with `/status` and
`/slice-end`. Keep it short; replace, don't append.

- **Current slice:** 4, lanes. Design agreed: the lane's current and next episode form a
  two-item player playlist; history for testing comes from a debug-only seed. Round 1 (rules
  and data) is done; nothing on screen uses the lanes yet.
  Round 2 is playback, the lane control and the seed.
- **Done:** design and prototype; docs and working agreement. Slice 0: Android project,
  tooling, CI, emulator bridge. Slice 1: Media3 player in a `MediaSessionService`, a
  controller in the app, ±30 s on previous/next and in the notification. Slice 2: the Go
  server serves the catalogue from both feeds and runs on the homelab; the app stores it in
  Room, refreshes through Retrofit and shows the first episode. Slice 3: saved positions with
  expiry and rewind, listen events, listening sessions, a history line, and resumption from a
  media button.
- **Next:** slice 4, lanes. "Current" is still the first episode of the timeline
  (`observeCurrent`, which skips `compilation` episodes, as every query that picks an episode
  must). The screen and `ResumptionCallback` both take it from there, and a finished episode
  stays on screen.
- **Not yet seen on a device:** finishing an episode (and the history line after it), and
  position expiry, which needs lanes to be visible.
- **Loose ends:** instrumented-test skeleton; the media session accepts any controller (the
  `ExportedService` lint warning; `ControllerInfo.isTrusted()` would restrict it); rotation and
  lock screen checked by hand only; CI caching speed not measured; no JDK download resolver
  (add `foojay-resolver-convention` if a machine can't find JDK 25); the Papaya feed's secret
  token has been seen in a Claude session transcript, rotate it if that matters; the address
  field on the failed-to-load screen is a temporary stand-in for the first-launch flow
  (slice 10); a failed catalogue refresh logs nothing; the emulator once timed out on
  `10.0.2.2` (cause unknown, `adb reverse` worked); the catalogue endpoint is open until
  slice 7 (keep it LAN-only) and the app assumes HTTPS to the proxy, which is not set up yet.
