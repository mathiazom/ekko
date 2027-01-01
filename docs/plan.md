# Plan

Vertical slices; each one works end to end. Order is a suggestion. Each slice follows the
rhythm in `CLAUDE.md` (`/slice-start` → `/gaps` → developer fills gaps → `/review` →
`/diff` → `/slice-end`).

## 0. Foundations

Mostly Claude, explained as it goes.
- Brief the developer on what has changed in Android since ~2015: Compose and a single
  Activity; ViewModel with coroutines and `StateFlow`; Hilt; Media3; KSP; version catalogs.
- Project: Gradle (Kotlin DSL, version catalog), Compose, Hilt, package structure.
- Sandbox: Android SDK in the Foldyard box; separate build/cache directories; the proxy
  grants needed (ask the developer to add them on the host).
- Tooling: formatter and linters; Claude Code hook to format after edits; pre-push hook
  (format check, lint, unit tests, unsigned-commit check); GitHub Actions running the same;
  Renovate.
- Claude Code: permission so `git commit` always asks; sandbox git identity matching the
  developer's; check the ritual commands work in this Claude Code version.
- Emulator bridge experiment (see `architecture.md`), time-boxed.
- `docs/status.md` updated.

## 1. Playback core
Play one hard-coded URL in the background with notification and lock screen; previous/next
as ±30 s. Media3 player in a session service; the UI talks to it through a controller.
- **Developer writes:** player and session setup, controller connection, the ±30 mapping.
- **Learn:** why the player now survives rotation and backgrounding — the old pain.

## 2. Episode catalog
Server: a minimal PocketBase with the catalog endpoint (feeds in server config).
App: fetch, store in Room, show the current episode on the main screen.
- **Developer writes:** the JSON contract, Room entities/DAOs/queries, the repository,
  feed normalization rules on the server (with tests).
- **Learn:** Room with Flow; typed HTTP + serialization; contract tests.

## 3. Positions and listening
Positions per episode with two-week expiry; graded rewind; listen events; listening sessions.
- **Developer writes:** the rules (tests provided) and the persistence calls.

## 4. Lanes
Kronologisk marker, Uhørt, Avstikker with weighting and cooldown; lane control UI.
- **Developer writes:** lane rules and detour selection (tests provided).
- **Learn:** modeling state; testing randomness deterministically.

## 5. Sleep timer and auto-continue
- **Developer writes:** timer logic and its interaction with the player.
- **Learn:** where a timer must live to survive the UI going away.

## 6. Downloads
Ready-per-lane, wifi-only, urgency rules, with Media3's download support. In two rounds: first
downloads that play offline, then the warnings and the mobile-data override.
- **Developer writes:** scheduling, constraints, the urgency rule (tests provided).

## 7. Server: auth and images
Single user, sign-up closed, pairing with username and password; the catalog requires the login;
a photo collection.
- **Developer writes:** migrations and access rules, the login calls, session storage, the
  request interceptor (tests provided).
- **Learn:** PocketBase as a framework; token auth without server sessions.

## 8. Backup
The app uploads snapshots of its listening data and restores the newest into an empty install;
backup-problem hint. See `server.md#backup`.
- **Developer writes:** access rules and pruning, export and import, the backup worker, the hint
  rule and "back up now" (tests provided).
- **Learn:** WorkManager; consistent export and import with Room.

## 9. Episode list and download center
- Mostly Claude (UI); developer writes the queries.
- Extra episodes for trips (+5/+10/+20), which live in the download center.

## 10. First launch
Sign in, then choose where the marker starts and where the unheard begins.
- **Developer writes:** the step and date rules (tests provided), the step's state flow, saved
  state.
- **Learn:** state deciding what is shown; combining flows; `SavedStateHandle`.

## 11. Match the prototype
The UI so far is stock Material. Theme (warm dark, green accent), main screen layout, artwork,
progress bar, transport icons, moon button and sleep sheet.
- Claude writes it; artwork needs the images from slice 7.

## 12. Back up now
A backup you can ask for, for example before switching phones. One sheet, opened by a cloud
icon beside the download icon in the episode list and by the overdue pill, showing the last
success, the run state and the button.
- Nothing is uploaded when unchanged, but only once the server confirms that its newest
  snapshot is the one the phone uploaded. The daily run follows the same rule.
- No contact: keep retrying, and say so with roughly when ("Prøver igjen ca. 21:14 – kom
  tilbake og sjekk"). The button retries at once.
- A failure that won't be retried says so; never backed up shows "aldri".
- Signed out: "Logg inn" in place of the button.
- **Not included:** restoring on demand — it can overwrite newer data with older.
- **Developer writes:** the upload rule (tests provided), the two API calls, the run state
  from `WorkInfo`.
- **Learn:** reading WorkManager's state, including when the next attempt is; asking PocketBase
  for only the fields you need.

## 13. Persistent player
A slim player at the bottom of the episode list, the download center and later browsing screens,
so that pausing and seeing what's playing don't mean going back.
- Small photo, date, `#number · lane`, play/pause and a thin progress line. Tapping it goes to the
  main screen. It stays put while screens change above it.
- Not on the main screen, sign-in or the first-launch screens; hidden while nothing is loaded.
- Tapping an episode in the list still goes to the main screen.
- **Not included:** ±30 s, lane control or sleep timer in the bar; a player that drags up into the
  main screen.
- Starts with a design note: where the bar lives relative to `NavDisplay`, and which state it
  reads.
- Mostly Claude (UI); the developer reviews the structure. The prototype has no such bar: add it
  there or record it in `ux.md`.
- **Check:** the list's height in landscape; that the bar doesn't read as a bottom sheet
  (`ux.md`, *The playback panel has the page's background*).

## Later
Open questions in `product.md`; adaptive app icon; accessibility; startup performance.

- **Server backups:** none are scheduled (`server.md#no-scheduled-server-backups`).
- **Offline die:** a rerolled detour is not downloaded, so Avstikker can't be rolled offline.
  Approach: pick the next start in advance, store it and keep it downloaded.
