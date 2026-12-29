# Status

Where we are, so a new session can pick up straight away. Updated with `/status` and
`/slice-end`. Keep it short; replace, don't append.

- **Current slice:** none; 7 (auth and images) is closed but not deployed. To deploy: delete any
  accounts in `users` on the homelab, install the new app, run `update.sh`, create the user and
  pair.
- **Done:** design and prototype; docs and working agreement. Slice 0: Android project,
  tooling, CI, emulator bridge. Slice 1: Media3 player in a `MediaSessionService`, a
  controller in the app, ±30 s on previous/next and in the notification. Slice 2: the Go
  server serves the catalog from both feeds and runs on the homelab; the app stores it in
  Room, refreshes through Retrofit. Slice 3: saved positions with expiry and rewind, listen
  events, listening sessions, a history line, and resumption from a media button. Slice 4:
  the three lanes and their control; the player holds the current and next episode. Slice 5:
  the sleep timer, running on into the next episode while it lasts. Marker stand-in: a dialog
  behind a long-press on Kronologisk sets the marker and seeds undated listens. Debug-only
  buttons seek near the end and set a 1-minute timer. Slice 6: each lane's coming episodes are
  downloaded on wifi and played from the cache, with a warning and a mobile-data override. Since
  then: the screen shows the rewind on resume, with undo. Slice 7: one user, pairing from the app, a
  login on the catalog and a `photos` collection.
- **Next:** deploy slice 7, then slice 8 (sync and server backups). The latest release tag is
  v0.5.0.
- **Not yet seen on a device:** downloads resuming after wifi returns while the app is closed
  (Android 12+ may refuse the start from `PlatformScheduler`; `WorkManagerScheduler` is the
  alternative);
  downloaded files being deleted; position expiry; the sound of the fade and stop (the emulator
  bridge can't record); flicking the custom timer wheel; seeding again, and a detour from a
  seeded episode (both unit tested); pairing over real HTTPS; uploading and fetching a photo; the
  rate limit behind the proxy; the launch refresh running beside the catalog fetch.
- **Loose ends:** if something other than the screen or a headphone button creates the playback
  service while the app is closed, `DownloadSync` may be refused a service start and crash (not
  reproduced); instrumented-test skeleton; the media session accepts any controller (the
  `ExportedService` lint warning; `ControllerInfo.isTrusted()` would restrict it); rotation and
  lock screen checked by hand only; CI caching speed not measured; no JDK download resolver
  (add `foojay-resolver-convention` if a machine can't find JDK 25); the Papaya feed's secret
  token has been seen in a Claude session transcript, rotate it if that matters; the pairing
  dialog is a temporary stand-in for the first-launch flow (slice 10); a failed catalog refresh
  logs nothing; the emulator once timed out on `10.0.2.2` (cause unknown, `adb reverse`
  worked); playback errors are not shown (a broken episode just sits at
  0:00), which matters more now that episodes run on unattended; a late 401 for an old token would
  also clear a login made in the meantime (narrow, left as is).
