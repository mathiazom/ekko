# Server and sync

## Setup

PocketBase in Docker Compose on the developer's homelab, behind Nginx Proxy Manager.
Lives in `server/` in this repo.

### PocketBase
- **Why:** a single binary with SQLite, auth and an admin UI; small enough for one user and
  fast. Extendable with custom routes.
- **Rejected:** a hand-written backend — more to maintain for no gain at this scale.

### No secrets or addresses in the repo
Feed URLs, the server's public address and admin credentials live in server config and
local, uncommitted files.
- **Why:** the repo is public.

## Auth

Single user; sign-up closed; no third-party auth. The app pairs once (one-time login, then
token refresh).

## Episode catalogue

A custom endpoint fetches both feeds, normalises them and returns one JSON catalogue.
**Episodes are not stored on the server.** The response may be cached in memory briefly and
carries an ETag, so unchanged catalogues cost almost nothing. Requires the same auth as sync.
- **Why not store episodes:** a stored copy needs its own sync job and can drift from the
  feeds; with one user, computing on request is cheap.
- **Revisit if:** fetching the feeds becomes slow or unreliable.

## Sync (design, to be refined in slice 8)

- Listen events are appended; never edited.
- Positions: last write wins.
- Incremental pulls with a server version cursor.
- Runs as background work on the device, periodically and after changes.
