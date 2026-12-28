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

## Marker stand-in and MVP release

Comes between slices 5 and 6. Makes a release build usable with real history, before the
first-launch flow (slice 10) exists.

**Behavior**
- Long-pressing `#number` on the main screen opens a dialog with two numbers: the marker (the
  episode Kronologisk is on) and the first unheard Papaya episode.
- History is seeded as in `product.md#seeded-history`: RR twice, Papaya before the first
  unheard once. The marker does not affect history.
- Seeded listens get fixed ages, one year and two years, so every seeded episode is past the
  detour cooldown and equally likely to start a detour.
- Running it again corrects a mistake: seeded events are replaced. Episodes with real
  listens are never seeded, and saved positions are left alone.
- Setting the marker does not change which lane is active. If Kronologisk is active, the
  player moves to the new episode.

**Design**
- A pure rule in `model/`: timeline, first unheard number and time in, listen events out.
- Seeded events have IDs derived from the episode and listen, which is how they are told
  apart from real ones. No schema change, and sync later sees no duplicates.
- One repository call replaces the seeded events and stores the marker in one transaction.
- The debug seed button and `SeedHistory.kt` are removed; this covers them.
- The dialog is temporary and not in the prototype. Slice 10 replaces it and keeps the rule.

**Who writes what**
- **Claude:** tests for the rule and the repository call, the dialog, strings.
- **Developer:** the rule, the DAO delete query and the transaction.

**Release**
1. Redeploy the server and tag a new app version together.
2. On the phone: the catalog loads, seed, check the marker, the unheard count and a detour.
3. Use it for a while before choosing between downloads and the episode list.

## 6. Downloads
Ready-per-lane, extras, wifi-only, urgency rules. First evaluate Media3's download support
against plain background work, and record the choice.
- **Developer writes:** scheduling, constraints, the urgency rule (tests provided).

## 7. Server: auth and sync collections
Single user, sign-up closed, pairing; collections for events, positions and state; images.

## 8. Sync
Push events, last-write-wins positions, version cursor, retries; sync-problem hint.
Design against `server.md#drift-that-sync-must-handle`.
- **Developer writes:** the sync worker and conflict rules (tests provided).

## 9. Episode list and download center
- Mostly Claude (UI); developer writes the queries.

## 10. First launch
Pairing flow, seeding history, choosing the marker's start.

## 11. Match the prototype
The UI so far is stock Material. Theme (warm dark, green accent), main screen layout, artwork,
progress bar, transport icons, moon button and sleep sheet.
- Claude writes it; artwork needs the images from slice 7.

## Later
Open questions in `product.md`; adaptive app icon; accessibility; startup performance.
