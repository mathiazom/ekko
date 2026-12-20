# Status

Where we are, so a new session can pick up straight away. Updated with `/status` and
`/slice-end`. Keep it short; replace, don't append.

- **Current slice:** 0 — Foundations, nearly done.
- **Done:** design and prototype; docs and working agreement. Slice 0: Android project in
  `android/` builds, tests and lints green in the box and in Android Studio; one JDK (25)
  everywhere; launcher icon; Claude format hook; `git commit` asks; pre-push hook; CI and
  Renovate files; emulator bridge verified end to end (build in the box, install, launch,
  screenshot, logcat, ui-tree on the host's emulator).
- **Next:** commit and push to see CI run; then `/slice-end` for slice 0 (tour, three
  questions, prune docs, learning log and library notes). Slice 1 is playback.
- **Loose ends:** instrumented-test skeleton (the bridge now makes it possible); no JDK
  download resolver (add `foojay-resolver-convention` if a machine can't find JDK 25).
