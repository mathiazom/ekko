# Status

Where we are, so a new session can pick up straight away. Updated with `/status` and
`/slice-end`. Keep it short; replace, don't append.

- **Current slice:** none. Slice 13 (persistent player) is done, not released. Slice 12 is
  released (v0.11.0). Slices 7 and 8 are deployed.
- **Done:** design and prototype; docs and working agreement. Slice 0: Android project,
  tooling, CI, emulator bridge. Slice 1: Media3 player in a `MediaSessionService`, a
  controller in the app, ±30 s on previous/next and in the notification. Slice 2: the Go
  server serves the catalog from both feeds and runs on the homelab; the app stores it in
  Room, refreshes through Retrofit. Slice 3: saved positions with expiry and rewind, listen
  events, listening sessions, a history line, and resumption from a media button. Slice 4:
  the three lanes and their control; the player holds the current and next episode. Slice 5:
  the sleep timer, running on into the next episode while it lasts. Debug-only
  buttons seek near the end and set a 1-minute timer. Slice 6: each lane's coming episodes are
  downloaded on wifi and played from the cache, with a warning and a mobile-data override. Since
  then: the screen shows the rewind on resume, with undo. Slice 7: one user, pairing from the app, a
  login on the catalog and a `photos` collection. Slice 8: daily snapshot backups, restore when
  signing in to an empty app, and a hint with "Prøv nå" when backups stop succeeding. Slice 9:
  Navigation 3, the episode list, and the download center with extra episodes. Slice 10: sign-in and
  history dates at first launch, and our own screen transitions. Slice 11: the prototype's look on
  every screen, two panes in landscape, and photos as artwork, also on the lock screen. Slice 12: a
  backup sheet behind a cloud icon in the episode list and the overdue pill, an upload skipped only
  when the server confirms it has the data, and the token checked before backup and photos. Slice
  13: a player bar under the episode list and the download center.
- **Next:** release slice 13. No slice is planned after it (`plan.md`, *Later*). Upload photos on
  the homelab if not done.
- **Not yet seen on a device:** the player bar through a screen transition and the back gesture
  (screenshots can't show it), and its absence with nothing loaded (unit tested);
  downloads resuming after wifi returns while the app is closed
  (Android 12+ may refuse the start from `PlatformScheduler`; `WorkManagerScheduler` is the
  alternative); downloaded files being deleted; position expiry; the sound of the fade and stop (the
  emulator bridge can't record); flicking the custom timer wheel; a detour from a seeded episode
  (unit tested); signing in over real HTTPS; a restore skipping the history step, and the marker fix
  in `server.md` (restore is unit tested); the history dates surviving a killed process; a password
  manager offering to save the login; the rate limit behind the proxy; the launch refresh running
  beside the catalog fetch; backup and restore on the phone against the homelab; the daily run
  firing by itself; an extra being removed once heard (unit tested); photos from the homelab; the
  backup sheet opened from the overdue pill, "aldri", and a retry while offline (on the emulator the
  sheet was seen with a success, a retry, a failure and signed out); the artwork after a headphone
  button starts a killed app; the rewind notice, the download warning cards, the flash on the
  marker's row and "Les mer" in landscape.
- **Loose ends:** at a cold start the main screen can show "Henter episoder …" and 0:00 before
  Room and the player have answered, as `queue == null` also means not read yet; after a change of
  episode the old listen count and position can show for a moment under the new date;
  if something other than the screen or a headphone button creates the playback
  service while the app is closed, `DownloadSync` may be refused a service start and crash (not
  reproduced); instrumented-test skeleton; the media session accepts any controller (the
  `ExportedService` lint warning; `ControllerInfo.isTrusted()` would restrict it); rotation and lock
  screen checked by hand only; CI caching speed not measured; no JDK download resolver (add
  `foojay-resolver-convention` if a machine can't find JDK 25); the Papaya feed's secret token has
  been seen in a Claude session transcript, rotate it if that matters; the date picker follows the
  phone's language, while the rest of the app is Norwegian; a failed catalog refresh logs nothing;
  the emulator once timed out on `10.0.2.2` (cause unknown, `adb reverse` worked); playback errors
  are not shown (a broken episode just sits at 0:00), which matters more now that episodes run on
  unattended; a late 401 for an old token would also clear a login made in the meantime (narrow,
  left as is); `BackupWorker` logs nothing when it fails; after the history step at first launch,
  the first backup can wait up to a day (the run at sign-in finds nothing yet); two unused imports
  got through `spotlessApply`; a restore into an empty app brings back listens and positions for
  episodes the feeds have since dropped, and a lane pointing at one stays on "Henter episoder …"
  (seen with the sample catalog); wide photos lose their sides in the artwork frame;
  `BackupScheduleTest`'s "a run is running, and then over" has timed out once in a full run.
