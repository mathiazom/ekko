# Status

Where we are, so a new session can pick up straight away. Updated with `/status` and
`/slice-end`. Keep it short; replace, don't append.

- **Current slice:** none open. Slice 2 (episode catalogue) is finished; the next one has not
  been started.
- **Done:** design and prototype; docs and working agreement. Slice 0: Android project,
  tooling, CI, emulator bridge. Slice 1: Media3 player in a `MediaSessionService`, a
  controller in the app, ±30 s on previous/next and in the notification. Slice 2: the Go
  server serves the catalogue from both feeds and runs on the homelab; the app stores it in
  Room, refreshes through Retrofit and shows the first episode.
- **Next:** slice 3. The main screen shows the first episode of the timeline until positions
  and lanes exist (slices 3-4). Decide whether the app should read the catalogue's
  `compilation` flag (hide those episodes) before or inside slice 3.
- **Loose ends:** instrumented-test skeleton; the media session accepts any controller (the
  `ExportedService` lint warning; `ControllerInfo.isTrusted()` would restrict it); rotation,
  media keys and lock screen checked by hand only; CI caching speed not measured; no JDK
  download resolver (add `foojay-resolver-convention` if a machine can't find JDK 25); the
  Papaya feed's secret token has been seen in a Claude session transcript, rotate it if that
  matters; the address field on the failed-to-load screen is a temporary stand-in for the
  first-launch flow (slice 10); the catalogue endpoint is open until slice 7 (keep it LAN-only)
  and the app assumes HTTPS to the proxy, which is not set up yet.
