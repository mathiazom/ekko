# Server and backup

## Setup

PocketBase in Docker Compose on the developer's homelab, behind Nginx Proxy Manager.
Lives in `server/` in this repo.

### PocketBase
- **Why:** a single binary with SQLite, auth and an admin UI; small enough for one user and
  fast. Extendable with custom routes.
- **Rejected:** a hand-written backend — more to maintain for no gain at this scale.

### PocketBase as a Go framework
`server/` is our own Go program that embeds PocketBase and adds the catalog route.
- **Why:** the feed rules are the most intricate code on the server and need real unit tests;
  Go is PocketBase's documented way to extend it.
- **Rejected:** JavaScript hooks (`pb_hooks`) — no build step, but the rules would be awkward to
  test.

### Deployed with a quickstart script
`server/quickstart.sh <dir>` writes a `docker-compose.yml`, a `.env` and an `update.sh` for a
prebuilt image from ghcr.io. It asks for the feed addresses and the name of the reverse proxy's
Docker network, keeps existing values on re-runs and starts nothing. The container publishes no
ports. `update.sh` fetches the newest quickstart from `main`, runs it, then pulls the image and
restarts the container.
- **Why:** setting it up on the homelab should be copy, run, `docker compose up`, and updating
  should be one command. The feed addresses are the only private input, and `.env` is where
  they live.
- **Assumes:** a reverse proxy already shares a Docker network with it.

### The server image is published from main, not from tags
CI builds `ghcr.io/<owner>/ekko-server` on every push to `main` that touches `server/`, after
running the Go tests. It is tagged `latest` and `sha-<commit>`.
- **Why:** one user and one deployment, so a release step would only be one more thing to
  forget. `main` is already what the homelab runs, because `update.sh` fetches the quickstart
  from it.
- **Rejected:** tagging releases (`server-v*`) — numbered versions only help when several
  consumers need to pick one.
- **Assumes:** `main` stays green. Roll back by setting `EKKO_SERVER_IMAGE` in `.env` to an
  earlier `sha-…` tag.

### No secrets or addresses in the repo
Feed URLs, the server's public address and admin credentials live in server config and
local, uncommitted files.
- **Why:** the repo is public.

### Migrations only go forward
Server migrations pass `nil` as their down function, as the app's Room migrations have none. A
mistake is fixed with a new migration.
- **Why:** a down path would be code that nothing runs and no test covers.
- **Rejected:** writing them for `migrate down` — the command isn't registered.

## Auth

Single user; sign-up closed; no third-party auth. The app pairs once: it sends the username and
password, keeps only the token, and renews the token at every launch and backup. The user is
created in the dashboard, and only there can the account be changed or removed. Whether `/_/` is
reachable from outside is up to the reverse proxy; blocking it is worth it on a public hostname.
The access rules are spelled out in the tests (`server/internal/api`, `AuthRepositoryTest`).

### The token is checked before the record API is used
Backup and photos call `auth-refresh` first, and do nothing if that signed the app out.
- **Why:** PocketBase's record API treats a token it no longer takes as no token. A list then
  answers 200 with nothing, which would empty the stored photos, and a create answers 400. Only
  `auth-refresh` answers 401.
- **Rejected:** ignoring an empty list — the last photo could then never be removed, and the
  backup would still not notice.

### Username, not e-mail
`users` identifies by a `username` field; e-mail is optional and login alerts are off.
- **Why:** there is no mail server, so an address would do nothing. A forgotten password is reset
  in the dashboard.

### A token lasts 180 days (tentative)
- **Why:** the phone can be offline for weeks, and PocketBase's default is 5 days. An expired
  token can't be renewed; the password has to be typed again.
- **Revisit if:** a lost phone is a worry. Changing the password ends every token at once.

### Photos are readable by anyone who knows a file's address
Listing the `photos` collection needs the login; the files themselves are not `Protected`.
- **Why:** a protected file needs a short-lived token in its address, so the app could not cache
  it. The stored names have a random suffix.

## Episode catalog

A custom endpoint (`GET /api/catalog`) fetches both feeds, normalizes them and returns one
JSON catalog. **Episodes are not stored on the server.** The response is cached in memory
for ten minutes (and the old one is served if the feeds fail) and carries an ETag, so
unchanged catalogs cost almost nothing. It needs the user's login, because it contains the
feeds' audio URLs and Papaya's carry a secret token.
- **Why not store episodes:** a stored copy needs its own sync job and can drift from the
  feeds; with one user, computing on request is cheap.
- **Revisit if:** fetching the feeds becomes slow or unreliable.

### The server reads clean feeds; Papaya still needs rules
The RR feed is ours, hosted separately, and was cleaned once: one title format, a `<guid>` per
item (the audio file name), no duplicates. The server therefore rejects a feed item without a
`<guid>` rather than guessing an identity. Papaya is a live feed we do not control, so the
server still reads its titles: the air date comes from the title, the publication day (in Oslo
time) is the fallback and wins when the title date is more than 14 days away (typos), and
specials get their short extra from the title. The tests list the real-world cases.
- **Why:** reading the feeds as published gave wrong dates and titles that are only a date and a
  show name. Fixing RR at the source removed the RR-only rules from the code.
- **Revisit if:** Papaya starts publishing clean titles, or RR changes again.

### Compilation episodes are flagged, not dropped
The weekly recaps, Papaya's "best of" and RR's "det beste fra", are marked
`compilation: true` in the catalog, and have no `extra`. The app stores them, but every query that
picks an episode to play skips them. An episode is a compilation if its title says either phrase,
or if it has no date in the title and was published on a Friday (the regular episodes come out
Monday to Wednesday).
- **Why:** if you have heard the originals, the recap adds nothing. A flag keeps the episode
  for positions and listen events and lets the rule change without losing data.
- **Rejected:** dropping them on the server — irreversible, and the running number would skip.
- **Assumes:** the schedule above holds; the undated Friday titles are free text with no
  episode type to key on.
- **Revisit if:** a Friday bonus episode is wrongly hidden.

## Backup

### The app uploads snapshots; nothing is synced
The app uploads its listens, positions, lanes and listening sessions as one JSON snapshot, daily, at
sign-in or when asked to. It skips the upload only if nothing has changed and the server's newest
record is still the one this phone uploaded, so a success means the server has the data. The server
stores the snapshot in the `snapshots` collection, without looking inside, and keeps the newest 30.
An app with no listening data restores the newest one as part of signing in. The user can add and
read snapshots; only the dashboard can change or remove them.
- **Why:** there is one phone, so the server only has to give the data back if that phone is lost
  or reinstalled. Restoring during sign-in, not in the background, means an app that is signed in
  has checked for a backup, so an empty one is never backed up in the real one's place.
- **Rejected:** record-level sync — an outbox, tombstones, conflict rules and a cursor, all to
  keep a second device up to date that doesn't exist. Android Auto Backup — goes to Google Drive
  on the system's schedule.
- **Assumes:** one phone writes.
- **Revisit if:** a second device is wanted.

### The daily run and the button share one unique work
The periodic work only asks for a run, keeping one that is not over; the button and sign-in replace
it. So one `WorkInfo` says whether a backup is running, waiting, to be retried or given up on.
- **Why:** a periodic work that fails goes back to waiting for its next period, and one that is
  retrying goes on after the button has succeeded.
- **Rejected:** watching both and storing the last failure ourselves — a second truth beside
  WorkManager's.

### Fixing a wrong marker
The app asks for the marker only at first launch, so it is changed through a backup:

1. Back up from the episode list, then clear the app's data on the phone. The downloads are lost.
2. In the dashboard, edit the newest record in `snapshots`: in `data`, remove the entry in `lanes`
   whose `lane` is `CHRONOLOGICAL`.
3. Sign in on the phone. The rest is restored, and the history step shows. Its dates replace the
   seeded history; listens ekko recorded itself are kept.

### No scheduled server backups
The phone's data and the server's snapshots are the two copies.
- **Why:** they are on separate machines, and everything else on the server can be recreated.
- **Revisit if:** the server holds something that exists nowhere else.
