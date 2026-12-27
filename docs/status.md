# Status

Where we are, so a new session can pick up straight away. Updated with `/status` and
`/slice-end`. Keep it short; replace, don't append.

- **Current slice:** 4, lanes. Round 1 (rules and data) is committed. Round 2 (playback, lane
  control, debug seed) is committed. The slice is not wrapped up.
- **Done:** design and prototype; docs and working agreement. Slice 0: Android project,
  tooling, CI, emulator bridge. Slice 1: Media3 player in a `MediaSessionService`, a
  controller in the app, ±30 s on previous/next and in the notification. Slice 2: the Go
  server serves the catalog from both feeds and runs on the homelab; the app stores it in
  Room, refreshes through Retrofit and shows the first episode. Slice 3: saved positions with
  expiry and rewind, listen events, listening sessions, a history line, and resumption from a
  media button.
- **Next:** `/slice-end`. Seen on the emulator: seeding, switching lanes
  paused and playing, the next episode queued paused with the screen off, resumption by media
  button, and the newest episode ending with nothing after it.
- **Not yet seen on a device:** position expiry, and a new episode arriving after the last one
  ended.
- **Follow-up:** replace `ScriptedPlayer` in the `QueueSync` and
  tracker tests with a real ExoPlayer from `media3-test-utils` (`TestExoPlayerBuilder`,
  `FakeClock`, `FakeMediaSource`, `TestPlayerRunHelper`), as its own commit.
- **Loose ends:** instrumented-test skeleton; the media session accepts any controller (the
  `ExportedService` lint warning; `ControllerInfo.isTrusted()` would restrict it); rotation and
  lock screen checked by hand only; CI caching speed not measured; no JDK download resolver
  (add `foojay-resolver-convention` if a machine can't find JDK 25); the Papaya feed's secret
  token has been seen in a Claude session transcript, rotate it if that matters; the address
  field on the failed-to-load screen is a temporary stand-in for the first-launch flow
  (slice 10); a failed catalog refresh logs nothing; the emulator once timed out on
  `10.0.2.2` (cause unknown, `adb reverse` worked); the catalog endpoint is open until
  slice 7 (keep it LAN-only) and the app assumes HTTPS to the proxy, which is not set up yet; if the
  sleep timer lets playback run on into the next episode (slice 5),
  `PlaybackTracker` has to count the finished one as heard, which it only does on a pause or at
  the end of the playlist.
