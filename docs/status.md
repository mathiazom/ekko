# Status

Where we are, so a new session can pick up straight away. Updated with `/status` and
`/slice-end`. Keep it short; replace, don't append.

- **Current slice:** none — slice 0 (Foundations) is done. Next is slice 1, playback core.
- **Done:** design and prototype; docs and working agreement. Slice 0: Android project in
  `android/` builds, tests and lints green in the box, in Android Studio and in CI; one JDK
  (25) everywhere; launcher icon; Claude format hook; `git commit` asks; pre-push hook;
  Renovate; emulator bridge (build in the box, install, launch, screenshot, logcat,
  ui-tree on the host's emulator).
- **Next:** start slice 1 with `/slice-start 1` (Media3 player in a session service).
- **Loose ends:** no unit tests yet, so CI's test step has nothing to run; instrumented-test
  skeleton (the bridge makes it possible); CI caching speed not measured (needs a second
  push to `main`); no JDK download resolver (add `foojay-resolver-convention` if a machine
  can't find JDK 25).
