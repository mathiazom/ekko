# Status

Where we are, so a new session can pick up straight away. Updated with `/status` and
`/slice-end`. Keep it short; replace, don't append.

- **Current slice:** 2, episode catalogue. The server (`server/`) is done, tested on both real
  feeds and running on the homelab; the RR feed was cleaned once at its source. The app side
  (Room, Retrofit, DataStore, repository) is written and reviewed.
- **Done:** design and prototype; docs and working agreement. Slice 0: Android project,
  tooling, CI, emulator bridge. Slice 1: Media3 player in a `MediaSessionService`, a
  controller in the app, ±30 s on previous/next and in the notification.
- **Next:** finish the gaps, then `/review`, `/diff`, `/slice-end`. The main screen shows the
  first episode of the timeline until positions and lanes exist (slices 3-4).
- **Loose ends:** instrumented-test skeleton; the media session accepts any controller (the
  `ExportedService` lint warning; `ControllerInfo.isTrusted()` would restrict it); rotation,
  media keys and lock screen checked by hand only; CI caching speed not measured; no JDK
  download resolver (add `foojay-resolver-convention` if a machine can't find JDK 25); the
  Papaya feed's secret token has been seen in a Claude session transcript, rotate it if that
  matters; the address field on the failed-to-load screen is a temporary stand-in for the
  first-launch flow (slice 10).
