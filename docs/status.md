# Status

Where we are, so a new session can pick up straight away. Updated with `/status` and
`/slice-end`. Keep it short; replace, don't append.

- **Current slice:** none — slice 1 (Playback core) is done. Next is slice 2, episode
  catalogue.
- **Done:** design and prototype; docs and working agreement. Slice 0: Android project,
  tooling, CI, emulator bridge. Slice 1: Media3 player in a `MediaSessionService`, a
  controller in the app, a minimal throwaway UI playing a public sample, ±30 s on previous/
  next and in the notification; unit tests (Robolectric) run in the box.
- **Next:** start slice 2 with `/slice-start 2` (PocketBase catalogue, Room). The sample
  episode in `SampleEpisode.kt` and the throwaway `MainScreen` are replaced there.
- **Loose ends:** instrumented-test skeleton; the media session accepts any controller (the
  `ExportedService` lint warning; `ControllerInfo.isTrusted()` would restrict it); release
  build with R8 not tried with Media3; rotation, media keys and lock screen checked by hand
  only; CI caching speed not measured; no JDK download resolver (add
  `foojay-resolver-convention` if a machine can't find JDK 25).
