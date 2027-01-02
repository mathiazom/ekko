# Architecture

The app follows Android's guide to app architecture. Only choices beyond that are recorded
here. Fill in as slices land.

## Platform

### minSdk 35 (tentative)
- **Why:** one user, on Android 17 (Galaxy S23+). A high minimum avoids compatibility code
  and keeps the code close to modern Android.
- **Revisit if:** the app needs to run on an older device.

## Data

### Room is the source of truth on the device
Episodes, listen events, positions and lane state live in Room. Network results are written
to Room; the UI only reads from Room.
The catalog refresh upserts by stable ID and never deletes: an episode the server stops listing
stays stored, because positions and listen events refer to it. A refresh is all-or-nothing.
- **Revisit if:** episodes removed from a feed keep turning up in the lanes.

### Stable episode ID
Every episode has an ID derived from its feed's own unique identifier, prefixed with the
era. Listen events and positions reference this ID, never the running number.
- **Why:** the number can shift if a feed removes or reorders episodes.
- **Revisit if:** a feed changes its identifiers.

## Episodes come from our server as JSON

The server reads both feeds, normalizes them and serves one JSON catalog. The app never
sees the original feeds. See `server.md#episode-catalog`.
- **Why:** normalization (dates, number, era, specials, clean descriptions) lives in one
  place; one networking stack and one auth for catalog, images and backups.
- **Rejected:** a merged RSS feed — moves format quirks into the app and has no place for
  derived fields. Parsing the original feeds in the app — puts feed URLs in a public repo.
- **Contract:** a synthetic example response lives in the repo
  (`server/testdata/catalog.example.json`); server tests produce it and app tests parse it.

### The server address is entered in the app
The address is stored in DataStore, never compiled in. Debug builds take a development
default from the uncommitted `local.properties` (`ekko.serverAddress`); release builds start
with none. It is asked for together with the login. The login token is kept in the same DataStore,
unencrypted: app-private storage is enough for it.
- **Why:** the repo and its releases are public, and an address in the APK can be read by
  anyone who downloads it.
- **Rejected:** a build-time secret in the release workflow — it still ends up inside the
  published APK.
- **Assumes:** the server is reached over HTTPS with a certificate the phone trusts, for example
  from the reverse proxy. Release builds refuse plain HTTP; debug builds allow it only to the
  emulator's host (`10.0.2.2`) and `localhost` (with `adb reverse`).
- **Revisit if:** typing an address on first launch is too much friction.

### First launch is derived from stored state
Signed in and a stored chronological lane decide between sign-in, history and the app
(`SetupRules`). With a lane stored the app opens also when signed out, and only offers to sign in.
- **Why:** a restored backup brings the lane with it and so skips the history step, and what is on
  the phone plays without the server.
- **Rejected:** a "setup done" flag — a second truth to keep in step with the data.

## Images come from the server
The server lists the photos. A refresh replaces the list in Room and fetches every file into
Coil's disk cache. The screen and the media session read them through the same `ImageLoader`.
- **Why:** the photos aren't ours to redistribute in a public repo, and the set can change
  without an app release. Fetched ahead, they are there offline, on the lock screen too.
- **Rejected:** Media3's default bitmap loader — it would not see Coil's cache, so the lock
  screen would need network.
- **Assumes:** a stored file name never gets new content (Coil keeps what it has), and the
  photos fit in its disk cache.
- **Revisit if:** photos go missing offline, for example after the system clears the cache.

## Playback

### Previous/next are ±30 s on the session's player
`SkipAsSeekPlayer`, a `ForwardingPlayer`, wraps the ExoPlayer that the `MediaSession` holds.
It turns previous/next into seek back/forward and reports them as always available. The
notification also shows skip-30 buttons, set as media button preferences.
- **Why:** headphones, the notification and the system are separate controllers of the
  session, and their commands only reach the session's player. With no item before or after,
  ExoPlayer reports no previous/next, and controllers then hide the buttons or ignore the keys;
  with one, "next" would leave the episode.
- **Rejected:** handling it in the app's controller — it only sees the app's own commands.
- **Revisit if:** a Media3 release changes `ForwardingPlayer` or the button-preference APIs;
  both are `@UnstableApi`, so a Renovate bump would fail to compile.

### The player holds the current and the next episode
The service's `QueueSync` collects the active lane's queue from Room and makes the player's
playlist match it. The player pauses at the end of each item unless a minute sleep timer is
running, and moving to the next one moves the lane. The screen changes lanes by writing to Room, never
by giving the player an episode. To play a tapped episode, it waits for the player to have loaded it
(`PlayWhenLoaded`).
- **Why:** an episode ends and the next is queued with no UI alive, and the playlist already
  does the queueing.
- **Rejected:** one item, swapped when it ends — rebuilds the playlist by hand. Media3 custom
  session commands for lane changes — only needed if headphones or the notification switch lanes.
- **Revisit if:** something other than the screen needs to switch lanes.

### The sleep timer is shared in memory
`SleepTimer` is a singleton: the screen sets it, and `SleepTimerController` in the playback
service makes the player obey it. The timer is gone if the process is killed; the length of
one that stopped playback is stored with the saved position, for the rewind. `RewindNotice` is
shared the same way in the other direction: the service sets it and the screen reads it.
- **Why:** screen and service share a process, and the screen needs the state back.
- **Rejected:** Media3 custom session commands — the state would return through session extras.
  `ExoPlayer.createMessage` — tied to a media position, so seeks and transitions move it.
- **Revisit if:** something outside the app's process (a watch, a car) needs to set the timer.

### The playback service saves, not the UI
`PlaybackTracker` listens to the session's player and writes positions, listen events and
listening sessions. The screen only reads them.
- **Why:** headphones and the notification play with no activity or ViewModel alive.

### Resumption by media button only
After the app is killed, a headphone or Bluetooth button starts playback through
`MediaButtonReceiver` and `onPlaybackResumption`. There is no resume card in the notification
shade.
- **Why:** the card requires a `MediaLibraryService`, which is for apps that serve a browsable
  content library.
- **Revisit if:** the card is missed, or something else (a car, a watch) needs to browse episodes.

### The player bar is a scene decorator
`PlayerBarSceneDecoratorStrategy` puts the bar under the scenes of entries marked `withPlayerBar`,
as a shared element. It follows Navigation 3's recipe for navigation bars, without the movable
content and size cache.
- **Why:** those keep state inside a bar alive between scenes, and ours has none.
- **Rejected:** one bar over `NavDisplay` — covers the main screen during the back gesture, and
  every screen has to make room for it. A bar in each screen — slides away with it.
- **Revisit if:** the bar gets state of its own, or it flickers between screens.

## Downloads

### Media3 downloads, with its index as the source of truth
`DownloadSync` makes Media3's downloads match what the lanes want. Which episodes are
downloaded is read from Media3's own index and not copied into Room.
- **Why:** Media3 brings resume, constraints, a notification and playback from the same cache,
  and a copy of its index could drift from it.
- **Rejected:** WorkManager with our own downloader — all of that by hand. A user-initiated
  data transfer job — only escapes a 6-hour limit we don't reach.

### Extras are stored in Room as requests
A table holds which episodes were asked for and when, not whether they are downloaded. It is not
part of the backup.
- **Why:** Media3's index stays the one record of downloads, and downloads belong to this phone. The
  request has to outlive the process: `DownloadSync` removes every download that is not wanted,
  finished or not.

### The episode ID is the cache key
The download and the `MediaItem` both use it.
- **Why:** the default key is the address, and Papaya's carries a token that may change.
- **Assumes:** the audio file behind an episode never changes.

## Development environment

### Separate build directories for the sandbox
Gradle in the Foldyard sandbox keeps everything it would write inside the repo under
`android/.sandbox/` (build output, project cache, Kotlin session files), selected by `IS_SANDBOX=1`,
which Foldyard sets only in the box. The Gradle user home is outside the mount, so it is
separate already. Android Studio on the host uses the defaults.
- **Why:** both work on the same mounted folder with different paths and JDKs.
- **Where:** `android/build.gradle.kts` (build output); `scripts/box/install-android-toolchain.sh`
  (project cache, Kotlin dir, JVM proxy, written to the box's `~/.gradle/gradle.properties`).

### The Android SDK runs under x86_64 emulation in the sandbox
Google ships `aapt2` and the other build-tools for x86_64 Linux only; the box is arm64. The
box already runs x86_64 binaries through qemu, and the install script adds the amd64 libc
they need. Builds in the box are slower than on the host.
- **Why:** no arm64 build-tools exist; the alternative is building only on the host.
- **Revisit if:** box builds are too slow to be useful (then the host builds and the box
  only edits and runs unit tests), or Google ships arm64 Linux build-tools.

### The emulator bridge
A host script watches `.devbridge/` (gitignored). Claude writes a request file (install the
APK, press a key, screenshot, filtered logcat, ...); the script does it with `adb` on the host
and writes the result back. It also keeps the local server's port forwarded to the emulator
(`adb reverse`), which a restarted emulator loses, so the app uses `localhost`: `10.0.2.2`, which
needs no forward, has failed to reach the server on the development machine (cause unknown).
- **Why:** the sandbox can't reach host services, and adb can't use the sandbox's proxy.
  Files cross the boundary without opening the network.
- **How:** `scripts/devbridge/host-bridge.sh` runs on the host and understands a fixed set of
  verbs; `scripts/devbridge/ask.sh` is the sandbox side. The verbs are install (an APK from
  inside the repo), uninstall, launch, screenshot, logcat, ui-tree, `key` (a fixed list of
  names), `rotate`, `shade`, `tap` (digits, inside the screen), `scroll` (up or down), `text` (a short list of characters that
  mean nothing to the device's shell) and `media-state` (read-only
  `dumpsys media_session`). The sandbox is the untrusted side, so arguments are validated
  and never reach a shell.
- **Assumes:** adb targets an emulator. The script refuses to start otherwise, because taps
  and key presses must never reach a real phone. With a phone also connected, start the
  bridge with `ANDROID_SERIAL` set to the emulator.
- **Revisit if:** it needs frequent repair (fallback: install from Android Studio and share
  logs or screenshots), or the verbs keep growing: interaction that is worth repeating
  belongs in instrumented tests (UI Automator, run through one `instrument` verb).
- Android Studio and the sandbox sign debug builds with different keys, so switching
  between them needs the `uninstall` verb first.

### Database tests run under Robolectric
`EpisodeDaoTest` and the repository test build Room in memory with `AndroidSQLiteDriver` in a
Robolectric test, next to the other unit tests.
- **Why:** it works in the box with what is already set up, and `./gradlew testDebugUnitTest`
  stays the single command for all tests.
- **Rejected:** `BundledSQLiteDriver` in plain JVM tests, which Android's Room guide prefers
  (not tried) — Robolectric needed no new setup; an instrumented test can't run from the box.
- **Revisit if:** Robolectric's SQLite becomes a source of surprises; then move these tests to
  the instrumented-test skeleton (a loose end in `status.md`).

### Player tests run a real ExoPlayer on a clock the test moves
`TestPlayer` builds it with `media3-test-utils`: fake media, and a `FakeClock` that does not
advance by itself.
- **Why:** the player behaves like the real one, and the wall clock, the player and the coroutine
  dispatcher can be moved together.
- **Rejected:** an auto-advancing clock with `TestPlayerRunHelper.play().untilPosition()`, Media3's
  usual style — a player that is still playing drifts between test steps. A hand-written
  `SimpleBasePlayer` — it only did what we believed ExoPlayer does.

### Robolectric tests get the sandbox's proxy settings
`app/build.gradle.kts` forwards Gradle's `http(s).proxy*` system properties to the test JVM.
- **Why:** Robolectric downloads Android jars when tests run, and the forked test JVM doesn't
  inherit Gradle's proxy settings. Media3's `Player.Commands` needs real Android classes,
  so plain JVM tests can't cover it.
- **Revisit if:** the box gets Robolectric's offline mode with pre-fetched jars.

## Tooling

### Developer commands are `just` recipes
The `justfile` lists what a developer runs; anything longer than a line or two is a script in
`scripts/`. The pre-push hook and CI run the checks through the same recipes.
- **Why:** one place to look, and one definition of the checks.
- **Rejected:** Make — made for building files, clumsy for listing and arguments. mise — also
  manages tool versions, which we don't need. A CLI of our own — code to maintain.
- **Assumes:** what the Mac runs from the repo (`justfile`, `scripts/`, the hook) can be edited
  in the box, so changes there are read before they are run.

- Formatting and linting run automatically: after Claude's edits, in a pre-push hook, and in
  CI. Setup-and-forget; style never appears in reviews.
  - ktlint runs with the `android_studio` code style (100 columns, matches Android Studio's
    own formatter), set in `.editorconfig`, not the default `ktlint_official`.
    Composable functions are exempt from the camelCase naming rule there.
- Dependencies are kept current with **Renovate** (app libraries, Gradle wrapper, the
  server's Go module and Docker base images).
  - **Why:** the developer uses Dependabot elsewhere and wants to learn the differences.
- Commits from the sandbox are unsigned; a pre-push hook on the host finds unsigned commits
  and stops with the command to re-sign them.
  - **Revisit if:** the stop gets annoying — the hook can re-sign automatically.

### Releases are built by GitHub Actions from a version tag
Pushing a tag like `v0.1.0` runs `.github/workflows/release.yml`: it builds a signed APK
and attaches it to a GitHub Release. The version name is the tag without `v`; the version
code is the workflow run number, so it always increases.
- **Why:** the phone only updates the app in place if the signing key never changes, so the
  key lives in GitHub secrets, not on a dev machine or in the sandbox.
- **Assumes:** the app holds nothing private. Releases on a public repo are downloadable by
  anyone.
- **Revisit if:** the app embeds the server address or other private config (it is entered in
  the app instead, see *The server address is entered in the app*) — then publish workflow
  artifacts instead.
- **One-time setup, on the host:** create the key with `keytool -genkeypair -v -keystore
  ekko-release.jks -alias ekko -keyalg RSA -keysize 4096 -validity 10000`, then add the
  repository secrets `EKKO_KEYSTORE_BASE64` (`base64 -i ekko-release.jks`),
  `EKKO_KEYSTORE_PASSWORD`, `EKKO_KEY_ALIAS` and `EKKO_KEY_PASSWORD`. Back the keystore up:
  losing it means uninstalling the app before a new key can be used.

### One JDK everywhere: 25, pinned by Gradle's daemon JVM criteria
`android/gradle/gradle-daemon-jvm.properties` (written by `./gradlew updateDaemonJvm
--jvm-version=25`) makes Gradle run on JDK 25 in the box, in Android Studio and on the
command line; CI installs the same version.
- **Why:** Studio's bundled JetBrains Runtime is 25, Gradle 9.9.4 supports up to 26, and 25
  is an LTS release. A pinned version stops Studio and the command line disagreeing.
- **Assumes:** AGP and Kotlin keep working on 25 (a clean build passes today).
- **Revisit if:** a machine can't find a JDK 25 — no download resolver is configured, so it
  must be installed locally; adding the `foojay-resolver-convention` plugin would fix that
  at the cost of two more allowed hosts.

### Kotlin is pinned to what Hilt's processor can read
Hilt 2.61 reads Kotlin metadata only up to 2.4, so Kotlin stays on the newest 2.4.x
until a Hilt release supports 2.5.
- **Why:** with Kotlin 2.5.0 `hiltJavaCompileDebug` fails with a metadata-version error.
- **Revisit if:** Hilt releases support for Kotlin 2.5 (Renovate will propose it).
