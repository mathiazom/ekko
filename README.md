# ekko

*postkasse, postkasse, postkasse*

<img src="logo.svg" alt="ekko" width="100"/>

A personal, offline-first Android app for relistening to one podcast, with a small
self-hosted PocketBase server for the episode catalog, images and listening progress.

A learning project, built with Claude Code under the working agreement in `CLAUDE.md`.

- `android/` — the Android app (open this folder in Android Studio); `server/` — the
  PocketBase server; `scripts/` — box setup, hooks and the emulator bridge
- `docs/status.md` — where we are
- `docs/plan.md` — the slices
- `docs/product.md`, `docs/ux.md`, `docs/architecture.md`, `docs/server.md` — how the system
  works and why, by area
- `docs/design/` — prototype (without host photos) and logos
- `.claude/skills/` — the working rituals (`/slice-start`, `/diff`, `/slice-end`, …)

## Developing

Commands are collected in the `justfile`; `just` lists them. On a new computer:

1. `brew install just`
2. Put the feed addresses in `~/.config/ekko/dev.env` (`just server` says how).
3. Set `ekko.serverAddress=http://localhost:8090` in `android/local.properties`.
4. `git config core.hooksPath .githooks`
5. Optionally put a few photos (JPEG, PNG or WebP) in `~/.config/ekko/photos`.
6. `just reset-server`, then `just dev`.
